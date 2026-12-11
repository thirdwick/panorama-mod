package com.thirdwick.lasthorizon.fabric264;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thirdwick.lasthorizon.core.CubeFaces;
import com.thirdwick.lasthorizon.core.PanoramaProcessor;
import com.thirdwick.lasthorizon.fabric264.mixin.ScreenAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

public final class LastHorizonClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Last Horizon");
    private static final int UNBOUND_BLUR_SCANCODE = 0;
    private static final int CAPTURE_SETTLE_FRAMES = 5;
    private static final int[] BLUR_OPTIONS = { 0, 2, 4, 8 };
    private static final int[] CAPTURE_RESOLUTION_OPTIONS = { 0, 512, 768, 1024, 1280, 1440, 1600, 1920, 2048, 2160,
            2560, 2880, 3840 };
    private static final String[] FACE_NAMES = { "positiveX", "negativeX", "positiveY", "negativeY", "positiveZ",
            "negativeZ" };
    private static final float[] FACE_YAWS = { 270.0F, 90.0F, 0.0F, 0.0F, 0.0F, 180.0F };
    private static final float[] FACE_PITCHES = { 0.0F, 0.0F, -90.0F, 90.0F, 0.0F, 0.0F };
    private static final Identifier CUBEMAP_TEXTURE = Identifier
            .withDefaultNamespace("textures/gui/title/background/panorama");
    private static final ExecutorService IMAGE_WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Last Horizon image worker");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicLong IMAGE_VERSION = new AtomicLong();

    private static KeyMapping blurKey;
    private static Path configDirectory;
    private static long loadedVersion = -1;
    private static boolean customPanoramaLoaded;
    private static volatile int blurRadius;
    private static LastHorizonFrozenFrame frozenFrameTexture;
    private static float rotationSpeed = 0.3F;
    private static int fieldOfView = 140;
    private static int captureResolution;
    private static boolean crispTextures = true;
    private static boolean menuGradients = true;
    private static boolean hideHud = true;
    private static boolean hideLocalPlayer = true;
    private static boolean hideHand = true;
    private static boolean captureOnDisconnect = true;
    private static boolean captureActive;
    private static boolean captureStarting;
    private static boolean capturePending;
    private static int captureFace;
    private static int captureFramesRemaining;
    private static int cameraRestoreFramesRemaining;
    private static final float captureFov = 90.0F;
    private static CameraType savedCameraType;
    private static Component pendingDisconnectReason;
    private static boolean disconnectRequested;
    private static boolean disconnectReady;
    private static boolean disconnectBypass;

    @Override
    public void onInitializeClient() {
        Minecraft client = Minecraft.getInstance();
        configDirectory = client.gameDirectory.toPath().resolve("config").resolve("last-horizon");
        KeyMapping.Category category = KeyMapping.Category
                .register(Identifier.fromNamespaceAndPath("last_horizon", "general"));
        blurKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.last_horizon.cycle_blur",
                com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD, UNBOUND_BLUR_SCANCODE, category));

        loadSettings();
        ClientTickEvents.END_CLIENT_TICK.register(LastHorizonClient::onClientTick);
    }

    private static void onClientTick(Minecraft client) {
        while (blurKey.consumeClick()) {
            cycleBlur(client);
        }
        if ((captureActive || captureStarting)
                && (client.player == null || client.level == null || !(client.gui.screen() instanceof PauseScreen))) {
            cancelAutomaticCapture(client);
        }
        if (disconnectReady) {
            if (cameraRestoreFramesRemaining > 0) {
                cameraRestoreFramesRemaining--;
            } else {
                continueDisconnect(client);
            }
        }
        if (client.level == null && IMAGE_VERSION.get() != loadedVersion) {
            loadPanoramaTextures(client);
        }
    }

    public static void addSettingsButton(Screen screen) {
        if (!(screen instanceof PauseScreen) && !(screen instanceof OptionsScreen)) {
            return;
        }
        Component label = Component.translatable("gui.last_horizon.settings");
        for (var child : screen.children()) {
            if (child instanceof Button && ((Button) child).getMessage().equals(label)) {
                return;
            }
        }
        int buttonWidth = Math.min(120, screen.width - 10);
        int buttonHeight = Math.min(20, screen.height - 10);
        if (buttonWidth <= 0 || buttonHeight <= 0) {
            return;
        }
        int[] position = findSettingsButtonPosition(screen, buttonWidth, buttonHeight);
        if (position == null) {
            return;
        }
        Button button = Button
                .builder(label, pressed -> Minecraft.getInstance().gui.setScreen(new LastHorizonConfigScreen(screen)))
                .bounds(position[0], position[1], buttonWidth, buttonHeight)
                .tooltip(Tooltip.create(Component.translatable("gui.last_horizon.tooltip.settings"))).build();
        ((ScreenAccessor) screen).lastHorizon$addRenderableWidget(button);
    }

    private static int[] findSettingsButtonPosition(Screen screen, int buttonWidth, int buttonHeight) {
        int minX = 5;
        int minY = 5;
        int maxX = screen.width - buttonWidth - 5;
        int maxY = screen.height - buttonHeight - 5;
        if (maxX < minX || maxY < minY) {
            return null;
        }
        for (int y = maxY;; y = Math.max(minY, y - 2)) {
            for (int x = minX;; x = Math.min(maxX, x + 4)) {
                if (!overlapsWidget(screen, x, y, buttonWidth, buttonHeight)) {
                    return new int[] { x, y };
                }
                if (x == maxX) {
                    break;
                }
            }
            if (y == minY) {
                break;
            }
        }
        return null;
    }

    private static boolean overlapsWidget(Screen screen, int x, int y, int buttonWidth, int buttonHeight) {
        for (var child : screen.children()) {
            if (!(child instanceof AbstractWidget)) {
                continue;
            }
            AbstractWidget widget = (AbstractWidget) child;
            if (!widget.isVisible()) {
                continue;
            }
            if (x < widget.getRight() + 2 && x + buttonWidth + 2 > widget.getX() && y < widget.getBottom() + 2
                    && y + buttonHeight + 2 > widget.getY()) {
                return true;
            }
        }
        return false;
    }

    public static boolean interceptDisconnect(Component reason) {
        Minecraft client = Minecraft.getInstance();
        if (disconnectBypass) {
            disconnectBypass = false;
            return false;
        }
        if (!(client.gui.screen() instanceof PauseScreen) || client.player == null || client.level == null
                || !captureOnDisconnect) {
            return false;
        }
        if (captureActive || captureStarting || disconnectReady) {
            return true;
        }
        pendingDisconnectReason = reason;
        disconnectRequested = true;
        cameraRestoreFramesRemaining = 0;
        savedCameraType = client.options.getCameraType();
        captureStarting = true;
        try {
            Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> client.execute(() -> {
                if (!captureStarting || !disconnectRequested) {
                    image.close();
                    return;
                }
                try {
                    releaseFrozenFrame();
                    frozenFrameTexture = new LastHorizonFrozenFrame(image);
                    beginAutomaticCapture(client);
                } catch (RuntimeException exception) {
                    if (frozenFrameTexture == null && !image.isClosed()) {
                        image.close();
                    }
                    failCapture(client, exception);
                }
            }));
        } catch (RuntimeException exception) {
            failCapture(client, exception);
        }
        return true;
    }

    private static void beginAutomaticCapture(Minecraft client) {
        captureStarting = false;
        captureActive = true;
        capturePending = false;
        captureFace = 0;
        captureFramesRemaining = CAPTURE_SETTLE_FRAMES;
        cameraRestoreFramesRemaining = 0;
        client.options.setCameraType(CameraType.FIRST_PERSON);
    }

    public static void captureRenderedFace() {
        Minecraft client = Minecraft.getInstance();
        if (!captureActive || capturePending || client.player == null || client.level == null) {
            return;
        }
        if (captureFramesRemaining > 0) {
            captureFramesRemaining--;
            return;
        }

        capturePending = true;
        int faceIndex = captureFace;
        int targetResolution = getCaptureResolution(client);
        try {
            Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
                BufferedImage face;
                try {
                    face = cropToSquare(image, targetResolution);
                } catch (RuntimeException exception) {
                    client.execute(() -> failCapture(client, exception));
                    return;
                } finally {
                    image.close();
                }
                queueFaceSave(client, faceIndex, face);
            });
        } catch (RuntimeException exception) {
            failCapture(client, exception);
        }
    }

    private static void queueFaceSave(Minecraft client, int faceIndex, BufferedImage face) {
        int radius = blurRadius;
        IMAGE_WORKER.execute(() -> {
            try {
                Path facesDirectory = configDirectory.resolve("faces");
                Files.createDirectories(facesDirectory);
                Path facePath = facesDirectory.resolve(FACE_NAMES[faceIndex] + ".png");
                if (!javax.imageio.ImageIO.write(face, "png", facePath.toFile())) {
                    throw new IOException("No PNG image writer is available");
                }
                boolean finalFace = faceIndex == FACE_NAMES.length - 1;
                if (finalFace) {
                    createPanorama(radius);
                    IMAGE_VERSION.incrementAndGet();
                }
                client.execute(() -> {
                    if (!captureActive) {
                        return;
                    }
                    capturePending = false;
                    captureFace = faceIndex + 1;
                    if (finalFace) {
                        finishAutomaticCapture(client);
                    } else {
                        captureFramesRemaining = CAPTURE_SETTLE_FRAMES;
                    }
                });
            } catch (IOException | RuntimeException exception) {
                client.execute(() -> failCapture(client, exception));
            }
        });
    }

    private static void failCapture(Minecraft client, Exception exception) {
        LOGGER.error("Could not capture or save the panorama", exception);
        if (client.player != null) {
            client.player.sendSystemMessage(
                    Component.literal("Last Horizon could not capture the panorama: " + exception.getMessage()));
        }
        finishAutomaticCapture(client);
    }

    private static void continueDisconnect(Minecraft client) {
        disconnectReady = false;
        cameraRestoreFramesRemaining = 0;
        releaseFrozenFrame();
        Component reason = pendingDisconnectReason;
        pendingDisconnectReason = null;
        disconnectRequested = false;
        if (client.level == null) {
            return;
        }
        disconnectBypass = true;
        try {
            client.disconnectFromWorld(reason == null ? ClientLevel.DEFAULT_QUIT_MESSAGE : reason);
        } finally {
            disconnectBypass = false;
        }
    }

    private static void finishAutomaticCapture(Minecraft client) {
        if (!captureActive && !captureStarting) {
            return;
        }
        boolean wasCapturing = captureActive;
        captureStarting = false;
        captureActive = false;
        capturePending = false;
        captureFramesRemaining = 0;
        cameraRestoreFramesRemaining = disconnectRequested && wasCapturing ? 1 : 0;
        if (savedCameraType != null) {
            client.options.setCameraType(savedCameraType);
        }
        disconnectReady = disconnectRequested;
        if (!disconnectReady) {
            releaseFrozenFrame();
        }
    }

    private static void cancelAutomaticCapture(Minecraft client) {
        if (!captureActive && !captureStarting) {
            return;
        }
        boolean wasCapturing = captureActive;
        captureStarting = false;
        captureActive = false;
        capturePending = false;
        captureFramesRemaining = 0;
        cameraRestoreFramesRemaining = disconnectRequested && wasCapturing ? 1 : 0;
        if (wasCapturing && savedCameraType != null) {
            client.options.setCameraType(savedCameraType);
        }
        disconnectReady = disconnectRequested;
        if (!disconnectRequested) {
            pendingDisconnectReason = null;
            releaseFrozenFrame();
        }
    }

    private static void releaseFrozenFrame() {
        if (frozenFrameTexture != null) {
            frozenFrameTexture.close();
            frozenFrameTexture = null;
        }
    }

    public static boolean isCapturing() {
        return captureActive;
    }

    public static boolean shouldFreezeDisplayedFrame() {
        return captureActive || disconnectReady;
    }

    public static GpuTextureView getFrozenFrameTextureView() {
        return frozenFrameTexture == null ? null : frozenFrameTexture.getTextureView();
    }

    public static float getCaptureYaw() {
        return FACE_YAWS[captureFace];
    }

    public static float getCapturePitch() {
        return FACE_PITCHES[captureFace];
    }

    public static float getCaptureFov() {
        return captureFov;
    }

    public static float getRotationSpeed() {
        return rotationSpeed;
    }

    public static boolean isCustomPanoramaLoaded() {
        return customPanoramaLoaded;
    }

    public static int getFieldOfView() {
        return fieldOfView;
    }

    public static boolean hasMenuGradients() {
        return menuGradients;
    }

    public static boolean isCrispTextures() {
        return crispTextures;
    }

    public static boolean shouldHideHand() {
        return captureActive && hideHand;
    }

    public static boolean shouldHideHud() {
        return captureActive && hideHud;
    }

    public static boolean shouldHideLocalPlayer() {
        return captureActive && hideLocalPlayer;
    }

    private static int getCaptureResolution(Minecraft client) {
        int resolution = captureResolution == 0 ? Math.max(1024, client.getWindow().getHeight()) : captureResolution;
        return Math.min(resolution, getMaximumCaptureResolution());
    }

    private static int getMaximumCaptureResolution() {
        var device = RenderSystem.tryGetDevice();
        if (device == null) {
            return 2048;
        }
        return Math.max(512, Math.min(4096, device.getDeviceInfo().limits().maxTextureSize() / FACE_NAMES.length));
    }

    private static BufferedImage cropToSquare(NativeImage image, int targetResolution) {
        int size = Math.min(image.getWidth(), image.getHeight());
        int left = (image.getWidth() - size) / 2;
        int top = (image.getHeight() - size) / 2;
        BufferedImage crop = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                crop.setRGB(x, y, image.getPixel(left + x, top + y));
            }
        }
        BufferedImage result = new BufferedImage(targetResolution, targetResolution, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(crop, 0, 0, targetResolution, targetResolution, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private static void createPanorama(int radius) throws IOException {
        Path facesDirectory = configDirectory.resolve("faces");
        Path[] facePaths = new Path[FACE_NAMES.length];
        for (int i = 0; i < FACE_NAMES.length; i++) {
            facePaths[i] = facesDirectory.resolve(FACE_NAMES[i] + ".png");
            if (!Files.isRegularFile(facePaths[i])) {
                throw new IOException("Missing panorama face: " + facePaths[i]);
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
        int faceSize = faces[0].getWidth();
        BufferedImage panorama = PanoramaProcessor.toEquirectangular(cubeFaces, faceSize * 2, faceSize);
        if (radius > 0) {
            panorama = PanoramaProcessor.blur(panorama, radius);
        }
        if (!javax.imageio.ImageIO.write(panorama, "png", configDirectory.resolve("panorama.png").toFile())) {
            throw new IOException("No PNG image writer is available");
        }
    }

    private static void cycleBlur(Minecraft client) {
        blurRadius = nextBlurOption(blurRadius);
        int radius = blurRadius;
        saveSettings(client);
        refreshPanoramaTexture(client);
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("Last Horizon blur radius: " + radius));
        }
    }

    private static void loadSettings() {
        setDefaultSettings();
        Path settingsPath = configDirectory.resolve("settings.properties");
        if (!Files.isRegularFile(settingsPath)) {
            return;
        }
        Properties settings = new Properties();
        try (InputStream input = Files.newInputStream(settingsPath)) {
            settings.load(input);
            blurRadius = Integer.parseInt(settings.getProperty("blurRadius", "0"));
            if (blurRadius < 0 || blurRadius > 64) {
                throw new IllegalArgumentException("blurRadius must be between 0 and 64");
            }
            rotationSpeed = parseFloatRange(settings.getProperty("rotationSpeed", "0.3"), 0.05F, 1.0F, 0.05F,
                    "rotationSpeed");
            fieldOfView = parseIntRange(settings.getProperty("fieldOfView", "140"), 90, 170, 5, "fieldOfView");
            captureResolution = parseIntOption(settings.getProperty("captureResolution", "0"),
                    CAPTURE_RESOLUTION_OPTIONS, "captureResolution");
            crispTextures = parseBoolean(settings, "crispTextures", true);
            menuGradients = parseBoolean(settings, "menuGradients", true);
            hideHud = parseBoolean(settings, "hideHud", true);
            hideLocalPlayer = parseBoolean(settings, "hideLocalPlayer", true);
            hideHand = parseBoolean(settings, "hideHand", true);
            captureOnDisconnect = parseBoolean(settings, "captureOnDisconnect", true);
        } catch (IOException | IllegalArgumentException exception) {
            setDefaultSettings();
            LOGGER.error("Could not load Last Horizon settings", exception);
        }
    }

    static double getSliderValue(int id) {
        switch (id) {
        case 0:
            return Math.min(blurRadius, 16) / 16.0;
        case 1:
            return (rotationSpeed - 0.05F) / 0.95F;
        case 2:
            return (fieldOfView - 90) / 80.0;
        case 3:
            for (int i = 0; i < CAPTURE_RESOLUTION_OPTIONS.length; i++) {
                if (CAPTURE_RESOLUTION_OPTIONS[i] == captureResolution) {
                    return i / (double) (CAPTURE_RESOLUTION_OPTIONS.length - 1);
                }
            }
            return 0.0;
        default:
            return 0.0;
        }
    }

    static Component getSliderMessage(int id) {
        switch (id) {
        case 0:
            return blurRadius == 0 ? Component.translatable("gui.last_horizon.off")
                    : Component.translatable("gui.last_horizon.pixels", blurRadius);
        case 1:
            return Component.translatable("gui.last_horizon.multiplier",
                    String.format(Locale.ROOT, "%.2f", rotationSpeed));
        case 2:
            return Component.translatable("gui.last_horizon.degrees", fieldOfView);
        case 3:
            return captureResolution == 0
                    ? Component.translatable("gui.last_horizon.auto", getCaptureResolution(Minecraft.getInstance()))
                    : Component.translatable("gui.last_horizon.pixels",
                            Math.min(captureResolution, getMaximumCaptureResolution()));
        default:
            return Component.empty();
        }
    }

    static void setSliderValue(int id, double value) {
        double normalized = Math.max(0.0, Math.min(1.0, value));
        switch (id) {
        case 0:
            blurRadius = (int) Math.round(normalized * 16.0);
            break;
        case 1:
            rotationSpeed = 0.05F + Math.round(normalized * 19.0) * 0.05F;
            break;
        case 2:
            fieldOfView = 90 + (int) Math.round(normalized * 16.0) * 5;
            break;
        case 3:
            int index = (int) Math.round(normalized * (CAPTURE_RESOLUTION_OPTIONS.length - 1));
            captureResolution = CAPTURE_RESOLUTION_OPTIONS[index];
            break;
        default:
            return;
        }
    }

    static boolean getBooleanOption(int id) {
        switch (id) {
        case 0:
            return menuGradients;
        case 1:
            return crispTextures;
        case 2:
            return hideHud;
        case 3:
            return hideLocalPlayer;
        case 4:
            return hideHand;
        case 5:
            return captureOnDisconnect;
        default:
            return false;
        }
    }

    static void toggleBooleanOption(int id) {
        switch (id) {
        case 0:
            menuGradients = !menuGradients;
            break;
        case 1:
            crispTextures = !crispTextures;
            break;
        case 2:
            hideHud = !hideHud;
            break;
        case 3:
            hideLocalPlayer = !hideLocalPlayer;
            break;
        case 4:
            hideHand = !hideHand;
            break;
        case 5:
            captureOnDisconnect = !captureOnDisconnect;
            break;
        default:
            return;
        }
        saveSettings(Minecraft.getInstance());
        if (id == 1) {
            refreshPanoramaTexture(Minecraft.getInstance());
        }
    }

    static void saveSliderChanges(int id) {
        Minecraft client = Minecraft.getInstance();
        saveSettings(client);
        if (id == 0) {
            refreshPanoramaTexture(client);
        }
    }

    static void resetSettings() {
        setDefaultSettings();
        Minecraft client = Minecraft.getInstance();
        saveSettings(client);
        refreshPanoramaTexture(client);
    }

    private static int nextBlurOption(int current) {
        for (int option : BLUR_OPTIONS) {
            if (option > current) {
                return option;
            }
        }
        return BLUR_OPTIONS[0];
    }

    private static void refreshPanoramaTexture(Minecraft client) {
        IMAGE_VERSION.incrementAndGet();
        Path facesDirectory = configDirectory.resolve("faces");
        for (String faceName : FACE_NAMES) {
            if (!Files.isRegularFile(facesDirectory.resolve(faceName + ".png"))) {
                return;
            }
        }
        int radius = blurRadius;
        IMAGE_WORKER.execute(() -> {
            try {
                createPanorama(radius);
            } catch (IOException | RuntimeException exception) {
                LOGGER.error("Could not rebuild the saved panorama image", exception);
                client.execute(() -> {
                    if (client.player != null) {
                        client.player.sendSystemMessage(Component
                                .literal("Last Horizon could not update the panorama: " + exception.getMessage()));
                    }
                });
            }
        });
    }

    private static void saveSettings(Minecraft client) {
        try {
            Files.createDirectories(configDirectory);
            Properties settings = new Properties();
            settings.setProperty("blurRadius", Integer.toString(blurRadius));
            settings.setProperty("rotationSpeed", Float.toString(rotationSpeed));
            settings.setProperty("fieldOfView", Integer.toString(fieldOfView));
            settings.setProperty("captureResolution", Integer.toString(captureResolution));
            settings.setProperty("crispTextures", Boolean.toString(crispTextures));
            settings.setProperty("menuGradients", Boolean.toString(menuGradients));
            settings.setProperty("hideHud", Boolean.toString(hideHud));
            settings.setProperty("hideLocalPlayer", Boolean.toString(hideLocalPlayer));
            settings.setProperty("hideHand", Boolean.toString(hideHand));
            settings.setProperty("captureOnDisconnect", Boolean.toString(captureOnDisconnect));
            try (OutputStream output = Files.newOutputStream(configDirectory.resolve("settings.properties"))) {
                settings.store(output, "Last Horizon settings");
            }
        } catch (IOException exception) {
            LOGGER.error("Could not save Last Horizon settings", exception);
            if (client.player != null) {
                client.player.sendSystemMessage(
                        Component.literal("Last Horizon could not save settings: " + exception.getMessage()));
            }
        }
    }

    private static void setDefaultSettings() {
        blurRadius = 0;
        rotationSpeed = 0.3F;
        fieldOfView = 140;
        captureResolution = 0;
        crispTextures = true;
        menuGradients = true;
        hideHud = true;
        hideLocalPlayer = true;
        hideHand = true;
        captureOnDisconnect = true;
    }

    private static float parseFloatRange(String value, float minimum, float maximum, float step, String name) {
        float parsed = Float.parseFloat(value);
        if (!Float.isFinite(parsed) || parsed < minimum || parsed > maximum
                || Math.abs((parsed - minimum) / step - Math.round((parsed - minimum) / step)) > 0.001F) {
            throw new IllegalArgumentException("Unsupported " + name + ": " + value);
        }
        return parsed;
    }

    private static int parseIntRange(String value, int minimum, int maximum, int step, String name) {
        int parsed = Integer.parseInt(value);
        if (parsed < minimum || parsed > maximum || (parsed - minimum) % step != 0) {
            throw new IllegalArgumentException("Unsupported " + name + ": " + value);
        }
        return parsed;
    }

    private static int parseIntOption(String value, int[] options, String name) {
        int parsed = Integer.parseInt(value);
        for (int option : options) {
            if (option == parsed) {
                return parsed;
            }
        }
        throw new IllegalArgumentException("Unsupported " + name + ": " + value);
    }

    private static boolean parseBoolean(Properties settings, String key, boolean defaultValue) {
        String value = settings.getProperty(key);
        if (value == null) {
            return defaultValue;
        }
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException("Unsupported " + key + ": " + value);
    }

    private static void loadPanoramaTextures(Minecraft client) {
        long version = IMAGE_VERSION.get();
        NativeImage atlas = null;
        try {
            atlas = loadCubeMapAtlas();
            if (atlas == null) {
                customPanoramaLoaded = false;
                loadedVersion = version;
                return;
            }
            TextureManager textureManager = client.getTextureManager();
            textureManager.release(CUBEMAP_TEXTURE);
            textureManager.registerProvider(CUBEMAP_TEXTURE, new LastHorizonCubeMapTexture());
            textureManager.getTexture(CUBEMAP_TEXTURE);
            atlas.close();
            atlas = null;
            customPanoramaLoaded = true;
            loadedVersion = version;
        } catch (IOException | RuntimeException exception) {
            customPanoramaLoaded = false;
            loadedVersion = version;
            LOGGER.error("Could not load the saved title panorama", exception);
        } finally {
            if (atlas != null) {
                atlas.close();
            }
        }
    }

    public static NativeImage loadCubeMapAtlas() throws IOException {
        if (configDirectory == null) {
            return null;
        }
        Path facesDirectory = configDirectory.resolve("faces");
        BufferedImage[] faces = new BufferedImage[FACE_NAMES.length];
        for (int i = 0; i < FACE_NAMES.length; i++) {
            Path facePath = facesDirectory.resolve(FACE_NAMES[i] + ".png");
            if (!Files.isRegularFile(facePath)) {
                return null;
            }
            faces[i] = javax.imageio.ImageIO.read(facePath.toFile());
            if (faces[i] == null) {
                throw new IOException("Invalid panorama face image: " + facePath);
            }
            if (blurRadius > 0) {
                faces[i] = PanoramaProcessor.blur(faces[i], blurRadius);
            }
        }
        int width = faces[0].getWidth();
        int height = faces[0].getHeight();
        NativeImage atlas = new NativeImage(width, height * faces.length, false);
        try {
            for (int faceIndex = 0; faceIndex < faces.length; faceIndex++) {
                BufferedImage face = faces[faceIndex];
                if (face.getWidth() != width || face.getHeight() != height) {
                    throw new IOException("Panorama faces must have matching dimensions");
                }
                int layerOffset = faceIndex * height;
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        atlas.setPixel(x, layerOffset + y, face.getRGB(width - 1 - x, y));
                    }
                }
            }
            return atlas;
        } catch (IOException | RuntimeException exception) {
            atlas.close();
            throw exception;
        }
    }
}
