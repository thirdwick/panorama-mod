package com.thirdwick.lasthorizon.fabric;

import com.thirdwick.lasthorizon.core.CubeFaces;
import com.thirdwick.lasthorizon.core.PanoramaProcessor;
import com.thirdwick.lasthorizon.fabric.mixin.GameMenuScreenDisconnectInvoker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Tessellator;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.awt.image.BufferedImage;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

public final class LastHorizonClient implements ClientModInitializer {
    private static final Identifier PANORAMA_TEXTURE = new Identifier("last_horizon", "panorama");
    private static final String[] FACE_NAMES = { "positiveX", "negativeX", "positiveY", "negativeY", "positiveZ",
            "negativeZ" };
    private static final float[] FACE_YAWS = { 270.0F, 90.0F, 0.0F, 0.0F, 0.0F, 180.0F };
    private static final float[] FACE_PITCHES = { 0.0F, 0.0F, -90.0F, 90.0F, 0.0F, 0.0F };
    private static final ExecutorService IMAGE_WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Last Horizon image worker");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicLong IMAGE_VERSION = new AtomicLong();
    private static KeyBinding blurKey;
    private static Path configDirectory;
    private static volatile boolean panoramaReady;
    private static long loadedVersion = -1;
    private static int blurRadius = 0;
    private static int panoramaWidth;
    private static int panoramaHeight;
    private static boolean captureActive;
    private static int captureFace;
    private static boolean savedHudHidden;
    private static Perspective savedPerspective;
    private static GameMenuScreen pendingDisconnectScreen;
    private static boolean disconnectReady;
    private static boolean disconnectBypass;

    @Override
    public void onInitializeClient() {
        MinecraftClient client = MinecraftClient.getInstance();
        configDirectory = client.runDirectory.toPath().resolve("config").resolve("last-horizon");
        blurKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.last_horizon.cycle_blur", net.minecraft.client.util.InputUtil.Type.KEYSYM,
                        org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN, "category.last_horizon"));

        loadSettings();
        ClientTickEvents.END_CLIENT_TICK.register(LastHorizonClient::onClientTick);
    }

    private static void onClientTick(MinecraftClient client) {
        while (blurKey.wasPressed()) {
            cycleBlur(client);
        }
        if (captureActive
                && (client.player == null || client.world == null || client.currentScreen != pendingDisconnectScreen)) {
            cancelAutomaticCapture(client);
        }
        if (disconnectReady) {
            continueDisconnect(client);
        }
        if (client.world == null && IMAGE_VERSION.get() != loadedVersion) {
            loadPanoramaTexture(client);
        }
    }

    public static boolean interceptDisconnect(GameMenuScreen screen) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (disconnectBypass) {
            disconnectBypass = false;
            return false;
        }
        if (screen != client.currentScreen || client.player == null || client.world == null) {
            return false;
        }
        if (captureActive || disconnectReady) {
            return true;
        }
        pendingDisconnectScreen = screen;
        beginAutomaticCapture(client);
        return true;
    }

    private static void beginAutomaticCapture(MinecraftClient client) {
        captureActive = true;
        captureFace = 0;
        savedHudHidden = client.options.hudHidden;
        savedPerspective = client.options.getPerspective();
        client.options.hudHidden = true;
        client.options.setPerspective(Perspective.FIRST_PERSON);
    }

    public static void captureRenderedFace() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!captureActive || client.player == null || client.world == null) {
            return;
        }
        try {
            NativeImage screenshot = ScreenshotRecorder.takeScreenshot(client.getFramebuffer());
            BufferedImage face;
            try {
                face = cropToSquare(screenshot);
            } finally {
                screenshot.close();
            }
            queueFaceSave(client, face);
        } catch (RuntimeException exception) {
            client.inGameHud.getChatHud()
                    .addMessage(Text.literal("Last Horizon could not capture the panorama: " + exception.getMessage()));
            finishAutomaticCapture(client);
            return;
        }
        captureFace++;
        if (captureFace >= FACE_NAMES.length) {
            finishAutomaticCapture(client);
        }
    }

    private static void queueFaceSave(MinecraftClient client, BufferedImage face) {
        final String faceName = FACE_NAMES[captureFace];
        final boolean finalFace = captureFace == FACE_NAMES.length - 1;
        IMAGE_WORKER.execute(() -> {
            try {
                Files.createDirectories(configDirectory.resolve("faces"));
                if (!javax.imageio.ImageIO.write(face, "png",
                        configDirectory.resolve("faces").resolve(faceName + ".png").toFile())) {
                    throw new IOException("No PNG image writer is available");
                }
                if (finalFace) {
                    createPanorama();
                    IMAGE_VERSION.incrementAndGet();
                }
            } catch (IOException | IllegalArgumentException exception) {
                client.execute(() -> client.inGameHud.getChatHud().addMessage(
                        Text.literal("Last Horizon could not save the automatic panorama: " + exception.getMessage())));
            }
        });
    }

    private static void continueDisconnect(MinecraftClient client) {
        disconnectReady = false;
        GameMenuScreen screen = pendingDisconnectScreen;
        pendingDisconnectScreen = null;
        if (screen == null || client.currentScreen != screen) {
            return;
        }
        disconnectBypass = true;
        try {
            ((GameMenuScreenDisconnectInvoker) screen).lastHorizon$disconnect();
        } finally {
            disconnectBypass = false;
        }
    }

    private static void finishAutomaticCapture(MinecraftClient client) {
        if (!captureActive) {
            return;
        }
        captureActive = false;
        client.options.hudHidden = savedHudHidden;
        client.options.setPerspective(savedPerspective);
        disconnectReady = pendingDisconnectScreen != null;
    }

    private static void cancelAutomaticCapture(MinecraftClient client) {
        if (!captureActive) {
            return;
        }
        captureActive = false;
        disconnectReady = false;
        pendingDisconnectScreen = null;
        client.options.hudHidden = savedHudHidden;
        client.options.setPerspective(savedPerspective);
    }

    public static boolean isCapturing() {
        return captureActive;
    }

    public static float getCaptureYaw() {
        return FACE_YAWS[captureFace];
    }

    public static float getCapturePitch() {
        return FACE_PITCHES[captureFace];
    }

    private static BufferedImage cropToSquare(NativeImage image) {
        int size = Math.min(image.getWidth(), image.getHeight());
        int left = (image.getWidth() - size) / 2;
        int top = (image.getHeight() - size) / 2;
        BufferedImage crop = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int sourceX = left + x;
                int sourceY = top + y;
                crop.setRGB(x, y,
                        (image.getOpacity(sourceX, sourceY) & 255) << 24 | (image.getRed(sourceX, sourceY) & 255) << 16
                                | (image.getGreen(sourceX, sourceY) & 255) << 8
                                | image.getBlue(sourceX, sourceY) & 255);
            }
        }
        BufferedImage result = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(crop, 0, 0, 512, 512, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private static void createPanorama() throws IOException {
        Path facesDirectory = configDirectory.resolve("faces");
        Path[] facePaths = { facesDirectory.resolve("positiveX.png"), facesDirectory.resolve("negativeX.png"),
                facesDirectory.resolve("positiveY.png"), facesDirectory.resolve("negativeY.png"),
                facesDirectory.resolve("positiveZ.png"), facesDirectory.resolve("negativeZ.png") };
        for (Path facePath : facePaths) {
            if (!Files.isRegularFile(facePath)) {
                return;
            }
        }

        BufferedImage[] faces = new BufferedImage[facePaths.length];
        for (int i = 0; i < faces.length; i++) {
            faces[i] = javax.imageio.ImageIO.read(facePaths[i].toFile());
            if (faces[i] == null) {
                throw new IOException("Invalid panorama face image: " + facePaths[i]);
            }
        }
        CubeFaces cubeFaces = new CubeFaces(faces[0], faces[1], faces[2], faces[3], faces[4], faces[5]);
        int width = Math.min(2048, faces[0].getWidth() * 4);
        int height = width / 2;
        BufferedImage panorama = PanoramaProcessor.toEquirectangular(cubeFaces, width, height);
        if (blurRadius > 0) {
            panorama = PanoramaProcessor.blur(panorama, blurRadius);
        }
        if (!javax.imageio.ImageIO.write(panorama, "png", configDirectory.resolve("panorama.png").toFile())) {
            throw new IOException("No PNG image writer is available");
        }
    }

    private static void cycleBlur(MinecraftClient client) {
        blurRadius = blurRadius == 0 ? 2 : blurRadius == 2 ? 4 : blurRadius == 4 ? 8 : 0;
        try {
            Files.createDirectories(configDirectory);
            java.util.Properties settings = new java.util.Properties();
            settings.setProperty("blurRadius", Integer.toString(blurRadius));
            try (java.io.OutputStream output = Files.newOutputStream(configDirectory.resolve("settings.properties"))) {
                settings.store(output, "Last Horizon settings");
            }
            IMAGE_WORKER.execute(() -> {
                try {
                    createPanorama();
                    IMAGE_VERSION.incrementAndGet();
                } catch (IOException | IllegalArgumentException exception) {
                    client.execute(() -> client.inGameHud.getChatHud()
                            .addMessage(Text.literal("Last Horizon could not update blur: " + exception.getMessage())));
                }
            });
            if (client.player != null) {
                client.player.sendMessage(Text.literal("Last Horizon blur radius: " + blurRadius), true);
            }
        } catch (IOException exception) {
            client.inGameHud.getChatHud()
                    .addMessage(Text.literal("Last Horizon could not save settings: " + exception.getMessage()));
        }
    }

    private static void loadPanoramaTexture(MinecraftClient client) {
        Path panoramaPath = configDirectory.resolve("panorama.png");
        if (!Files.isRegularFile(panoramaPath)) {
            loadedVersion = IMAGE_VERSION.get();
            return;
        }
        try (InputStream input = Files.newInputStream(panoramaPath)) {
            NativeImage image = NativeImage.read(input);
            client.getTextureManager().registerTexture(PANORAMA_TEXTURE, new NativeImageBackedTexture(image));
            panoramaWidth = image.getWidth();
            panoramaHeight = image.getHeight();
            panoramaReady = true;
            loadedVersion = IMAGE_VERSION.get();
        } catch (IOException exception) {
            client.inGameHud.getChatHud().addMessage(
                    Text.literal("Last Horizon could not load its title panorama: " + exception.getMessage()));
        }
    }

    private static void loadSettings() {
        Path settingsPath = configDirectory.resolve("settings.properties");
        java.util.Properties settings = new java.util.Properties();
        if (Files.isRegularFile(settingsPath)) {
            try (InputStream input = Files.newInputStream(settingsPath)) {
                settings.load(input);
                blurRadius = Integer.parseInt(settings.getProperty("blurRadius", "0"));
                if (blurRadius < 0 || blurRadius > 64) {
                    throw new IllegalArgumentException("blurRadius must be between 0 and 64");
                }
            } catch (IOException | IllegalArgumentException exception) {
                blurRadius = 0;
                MinecraftClient.getInstance()
                        .execute(() -> MinecraftClient.getInstance().inGameHud.getChatHud().addMessage(
                                Text.literal("Last Horizon settings could not be loaded: " + exception.getMessage())));
            }
        }
    }

    public static boolean renderTitleBackground() {
        if (!panoramaReady) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        DrawContext context = new DrawContext(client,
                VertexConsumerProvider.immediate(Tessellator.getInstance().getBuffer()));
        int screenWidth = client.getWindow().getScaledWidth();
        int screenHeight = client.getWindow().getScaledHeight();
        int sourceX = 0;
        int sourceY = 0;
        int sourceWidth = panoramaWidth;
        int sourceHeight = panoramaHeight;
        float screenAspect = (float) screenWidth / screenHeight;
        float panoramaAspect = (float) panoramaWidth / panoramaHeight;
        if (panoramaAspect > screenAspect) {
            sourceWidth = Math.round(panoramaHeight * screenAspect);
            sourceX = (panoramaWidth - sourceWidth) / 2;
        } else {
            sourceHeight = Math.round(panoramaWidth / screenAspect);
            sourceY = (panoramaHeight - sourceHeight) / 2;
        }
        context.drawTexture(PANORAMA_TEXTURE, 0, 0, screenWidth, screenHeight, sourceX, sourceY, sourceWidth,
                sourceHeight, panoramaWidth, panoramaHeight);
        context.draw();
        return true;
    }
}
