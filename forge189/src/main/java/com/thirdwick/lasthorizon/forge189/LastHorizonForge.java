package com.thirdwick.lasthorizon.forge189;

import com.thirdwick.lasthorizon.core.CubeFaces;
import com.thirdwick.lasthorizon.core.PanoramaProcessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

@Mod(modid = LastHorizonForge.MOD_ID, name = "Last Horizon", version = "0.1.2", clientSideOnly = true, acceptableRemoteVersions = "*")
public final class LastHorizonForge {
    static final String MOD_ID = "last_horizon";
    static final int SETTINGS_BUTTON_ID = 0x4C48;
    private static final int[] BLUR_OPTIONS = { 0, 2, 4, 8 };
    private static final int[] CAPTURE_RESOLUTION_OPTIONS = { 0, 512, 768, 1024, 1280, 1440, 1600, 1920, 2048, 2160,
            2560, 2880, 3840 };
    private static final int CAPTURE_SETTLE_FRAMES = 5;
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

    private final File configDirectory = new File(Minecraft.getMinecraft().mcDataDir, "config/last-horizon");
    private final KeyBinding blurKey = new KeyBinding("key.last_horizon.cycle_blur", Keyboard.KEY_NONE,
            "category.last_horizon");
    private volatile int blurRadius;
    private float rotationSpeed = 0.3F;
    private int fieldOfView = 140;
    private int captureResolution;
    private boolean crispTextures = true;
    private boolean menuGradients = true;
    private boolean hideHud = true;
    private boolean hideLocalPlayer = true;
    private boolean hideHand = true;
    private boolean captureOnDisconnect = true;
    private String settingsError;
    private long loadedVersion = -1;
    private long blurNoticeUntil;
    private boolean captureActive;
    private int captureFace;
    private int captureFramesRemaining;
    private boolean savedHudHidden;
    private int savedPerspective;
    private int faceSize;
    private Entity savedRenderViewEntity;
    private EntityArmorStand captureCamera;
    private GuiIngameMenu pendingDisconnectScreen;
    private GuiButton pendingDisconnectButton;
    private boolean disconnectReady;

    @Mod.EventHandler
    public void initialize(FMLInitializationEvent event) {
        ClientRegistry.registerKeyBinding(blurKey);
        loadSettings();
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance().bus().register(this);
    }

    private int nextBlurOption(int current) {
        for (int option : BLUR_OPTIONS) {
            if (option > current) {
                return option;
            }
        }
        return BLUR_OPTIONS[0];
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft client = Minecraft.getMinecraft();
        while (blurKey.isPressed()) {
            cycleBlur(client);
        }
        if (captureActive && (client.thePlayer == null || client.theWorld == null
                || client.currentScreen != pendingDisconnectScreen)) {
            cancelAutomaticCapture(client);
        }
        if (disconnectReady) {
            continueDisconnect(client);
        }
        if (client.theWorld == null && IMAGE_VERSION.get() != loadedVersion) {
            loadPanoramaTextures();
        }
    }

    @SubscribeEvent
    public void onDisconnectAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.isCanceled() || !captureOnDisconnect || !(event.gui instanceof GuiIngameMenu)
                || event.button.id != 1) {
            return;
        }
        Minecraft client = Minecraft.getMinecraft();
        if (client.theWorld == null || client.thePlayer == null) {
            return;
        }
        event.setCanceled(true);
        if (!captureActive && !disconnectReady) {
            pendingDisconnectScreen = (GuiIngameMenu) event.gui;
            pendingDisconnectButton = event.button;
            beginAutomaticCapture(client);
        }
    }

    @SubscribeEvent
    public void onSettingsButtonInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.buttonList == null || (!(event.gui instanceof GuiOptions) && !(event.gui instanceof GuiIngameMenu))) {
            return;
        }
        for (GuiButton button : event.buttonList) {
            if (button instanceof LastHorizonSettingsButton) {
                return;
            }
        }
        int buttonWidth = Math.min(120, event.gui.width - 10);
        int buttonHeight = Math.min(20, event.gui.height - 10);
        if (buttonWidth <= 0 || buttonHeight <= 0) {
            return;
        }
        int[] position = findSettingsButtonPosition(event.gui, event.buttonList, buttonWidth, buttonHeight);
        if (position == null) {
            return;
        }
        Integer buttonId = findAvailableButtonId(event.buttonList);
        if (buttonId == null) {
            return;
        }
        event.buttonList.add(new LastHorizonSettingsButton(buttonId, position[0], position[1], buttonWidth,
                buttonHeight, I18n.format("gui.last_horizon.settings")));
    }

    @SubscribeEvent
    public void onSettingsButtonAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (!(event.button instanceof LastHorizonSettingsButton)
                || (!(event.gui instanceof GuiOptions) && !(event.gui instanceof GuiIngameMenu))) {
            return;
        }
        event.setCanceled(true);
        Minecraft.getMinecraft().displayGuiScreen(new GuiLastHorizonConfig(event.gui, this));
    }

    private int[] findSettingsButtonPosition(GuiScreen screen, List<GuiButton> buttons, int buttonWidth,
            int buttonHeight) {
        int minX = 5;
        int minY = 5;
        int maxX = screen.width - buttonWidth - 5;
        int maxY = screen.height - buttonHeight - 5;
        if (maxX < minX || maxY < minY) {
            return null;
        }
        for (int y = maxY;; y = Math.max(minY, y - 2)) {
            for (int x = minX;; x = Math.min(maxX, x + 4)) {
                if (!overlapsButton(buttons, x, y, buttonWidth, buttonHeight)) {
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

    private boolean overlapsButton(List<GuiButton> buttons, int x, int y, int buttonWidth, int buttonHeight) {
        for (GuiButton button : buttons) {
            if (button == null || !button.visible) {
                continue;
            }
            if (x < button.xPosition + button.width + 2 && x + buttonWidth + 2 > button.xPosition
                    && y < button.yPosition + button.height + 2 && y + buttonHeight + 2 > button.yPosition) {
                return true;
            }
        }
        return false;
    }

    private Integer findAvailableButtonId(List<GuiButton> buttons) {
        int candidate = SETTINGS_BUTTON_ID;
        for (int attempt = 0; attempt <= buttons.size(); attempt++) {
            boolean inUse = false;
            for (GuiButton button : buttons) {
                if (button != null && button.id == candidate) {
                    inUse = true;
                    break;
                }
            }
            if (!inUse) {
                return candidate;
            }
            candidate++;
        }
        return null;
    }

    private static final class LastHorizonSettingsButton extends GuiButton {
        private LastHorizonSettingsButton(int buttonId, int x, int y, int width, int height, String label) {
            super(buttonId, x, y, width, height, label);
        }
    }

    @SubscribeEvent
    public void onScreenDrawPre(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (event.gui instanceof GuiIngameMenu && captureActive) {
            captureRenderedFace(Minecraft.getMinecraft());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onScreenDrawPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        long now = System.currentTimeMillis();
        if (event.gui instanceof GuiMainMenu && now < blurNoticeUntil) {
            Minecraft client = Minecraft.getMinecraft();
            String value = blurRadius == 0 ? I18n.format("text.last_horizon.blur_off")
                    : I18n.format("text.last_horizon.blur_radius", blurRadius);
            String text = I18n.format("text.last_horizon.blur_status", value);
            client.fontRendererObj.drawStringWithShadow(text,
                    (event.gui.width - client.fontRendererObj.getStringWidth(text)) / 2, event.gui.height - 14,
                    0xFFFFFF);
        }
    }

    @SubscribeEvent
    public void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        if (captureActive) {
            event.yaw = FACE_YAWS[captureFace];
            event.pitch = FACE_PITCHES[captureFace];
        }
    }

    @SubscribeEvent
    public void onFovModifier(EntityViewRenderEvent.FOVModifier event) {
        if (captureActive) {
            event.setFOV(90.0F);
        }
    }

    @SubscribeEvent
    public void onRenderHand(RenderHandEvent event) {
        if (captureActive && hideHand) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onRenderGameOverlay(RenderGameOverlayEvent.Pre event) {
        if (captureActive && hideHud) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (captureActive && hideLocalPlayer && event.entityPlayer == Minecraft.getMinecraft().thePlayer) {
            event.setCanceled(true);
        }
    }

    private void beginAutomaticCapture(Minecraft client) {
        if (captureActive || client.theWorld == null || client.thePlayer == null) {
            return;
        }
        savedRenderViewEntity = client.getRenderViewEntity();
        if (savedRenderViewEntity == null) {
            savedRenderViewEntity = client.thePlayer;
        }
        captureCamera = new EntityArmorStand(client.theWorld);
        faceSize = CaptureDisplayState.getCaptureResolution();
        double cameraY = savedRenderViewEntity.posY + savedRenderViewEntity.getEyeHeight()
                - captureCamera.getEyeHeight();
        captureCamera.setLocationAndAngles(savedRenderViewEntity.posX, cameraY, savedRenderViewEntity.posZ, 0.0F, 0.0F);
        captureCamera.lastTickPosX = captureCamera.posX;
        captureCamera.lastTickPosY = captureCamera.posY;
        captureCamera.lastTickPosZ = captureCamera.posZ;
        captureCamera.prevPosX = captureCamera.posX;
        captureCamera.prevPosY = captureCamera.posY;
        captureCamera.prevPosZ = captureCamera.posZ;
        captureFace = 0;
        setCaptureCameraRotation();
        savedHudHidden = client.gameSettings.hideGUI;
        savedPerspective = client.gameSettings.thirdPersonView;
        client.gameSettings.hideGUI = true;
        client.gameSettings.thirdPersonView = 0;
        client.setRenderViewEntity(captureCamera);
        captureActive = true;
        CaptureDisplayState.setFrozen(true);
    }

    private void setCaptureCameraRotation() {
        if (captureCamera == null || captureFace >= FACE_YAWS.length) {
            return;
        }
        float yaw = FACE_YAWS[captureFace];
        float pitch = FACE_PITCHES[captureFace];
        captureCamera.rotationYaw = yaw;
        captureCamera.prevRotationYaw = yaw;
        captureCamera.rotationPitch = pitch;
        captureCamera.prevRotationPitch = pitch;
        captureCamera.rotationYawHead = yaw;
        captureCamera.prevRotationYawHead = yaw;
        captureFramesRemaining = CAPTURE_SETTLE_FRAMES;
    }

    private void captureRenderedFace(Minecraft client) {
        if (!captureActive || client.theWorld == null || client.thePlayer == null) {
            return;
        }
        if (captureFramesRemaining > 0) {
            captureFramesRemaining--;
            return;
        }
        BufferedImage face;
        try {
            if (!OpenGlHelper.isFramebufferEnabled()) {
                throw new IllegalStateException("the framebuffer is unavailable");
            }
            face = captureFramebuffer(client);
        } catch (RuntimeException exception) {
            client.thePlayer.addChatMessage(
                    new ChatComponentText("Last Horizon could not capture the panorama: " + exception.getMessage()));
            finishAutomaticCapture(client);
            return;
        }
        String faceName = FACE_NAMES[captureFace];
        boolean finalFace = captureFace == FACE_NAMES.length - 1;
        queueFaceSave(client, faceName, face, finalFace);
        captureFace++;
        if (captureFace >= FACE_NAMES.length) {
            finishAutomaticCapture(client);
        } else {
            setCaptureCameraRotation();
        }
    }

    private void queueFaceSave(Minecraft client, String faceName, BufferedImage face, boolean finalFace) {
        IMAGE_WORKER.execute(() -> {
            try {
                File facesDirectory = new File(configDirectory, "faces");
                if (!facesDirectory.mkdirs() && !facesDirectory.isDirectory()) {
                    throw new IOException("Cannot create " + facesDirectory);
                }
                if (!javax.imageio.ImageIO.write(face, "png", new File(facesDirectory, faceName + ".png"))) {
                    throw new IOException("No PNG image writer is available");
                }
                if (finalFace) {
                    createPanorama();
                    IMAGE_VERSION.incrementAndGet();
                }
            } catch (IOException | IllegalArgumentException exception) {
                client.addScheduledTask(() -> client.ingameGUI.getChatGUI().printChatMessage(new ChatComponentText(
                        "Last Horizon could not save the automatic panorama: " + exception.getMessage())));
            }
        });
    }

    private void continueDisconnect(Minecraft client) {
        disconnectReady = false;
        GuiIngameMenu screen = pendingDisconnectScreen;
        GuiButton button = pendingDisconnectButton;
        pendingDisconnectScreen = null;
        pendingDisconnectButton = null;
        if (screen == null || button == null || client.currentScreen != screen || client.theWorld == null) {
            CaptureDisplayState.setFrozen(false);
            return;
        }
        try {
            Method actionPerformed = ReflectionHelper.findMethod(GuiIngameMenu.class, screen,
                    new String[] { "actionPerformed", "func_146284_a" }, GuiButton.class);
            actionPerformed.setAccessible(true);
            actionPerformed.invoke(screen, button);
            CaptureDisplayState.setFrozen(false);
        } catch (ReflectiveOperationException | SecurityException
                | ReflectionHelper.UnableToFindMethodException exception) {
            Throwable cause = exception instanceof InvocationTargetException ? exception.getCause() : exception;
            client.ingameGUI.getChatGUI()
                    .printChatMessage(new ChatComponentText(
                            "Last Horizon could not resume the normal disconnect; returning to the title screen: "
                                    + String.valueOf(cause.getMessage())));
            if (client.theWorld != null) {
                client.theWorld.sendQuittingDisconnectingPacket();
                client.loadWorld(null);
            }
            client.displayGuiScreen(new GuiMainMenu());
            CaptureDisplayState.setFrozen(false);
        }
    }

    private void finishAutomaticCapture(Minecraft client) {
        if (!captureActive) {
            return;
        }
        captureActive = false;
        captureFramesRemaining = 0;
        restoreCaptureCamera(client);
        client.gameSettings.hideGUI = savedHudHidden;
        client.gameSettings.thirdPersonView = savedPerspective;
        disconnectReady = pendingDisconnectScreen != null && pendingDisconnectButton != null;
    }

    private void cancelAutomaticCapture(Minecraft client) {
        if (!captureActive) {
            return;
        }
        captureActive = false;
        captureFramesRemaining = 0;
        CaptureDisplayState.setFrozen(false);
        disconnectReady = false;
        pendingDisconnectScreen = null;
        pendingDisconnectButton = null;
        restoreCaptureCamera(client);
        client.gameSettings.hideGUI = savedHudHidden;
        client.gameSettings.thirdPersonView = savedPerspective;
    }

    private void restoreCaptureCamera(Minecraft client) {
        Entity viewEntity = savedRenderViewEntity;
        if (client.theWorld == null) {
            client.setRenderViewEntity(null);
        } else {
            if (viewEntity == null || viewEntity.worldObj != client.theWorld) {
                viewEntity = client.thePlayer;
            }
            client.setRenderViewEntity(viewEntity);
        }
        savedRenderViewEntity = null;
        captureCamera = null;
    }

    private BufferedImage captureFramebuffer(Minecraft client) {
        int width = client.displayWidth;
        int height = client.displayHeight;
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        client.getFramebuffer().bindFramebuffer(false);
        try {
            GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        } finally {
            client.getFramebuffer().unbindFramebuffer();
        }

        int size = Math.min(width, height);
        int left = (width - size) / 2;
        int top = (height - size) / 2;
        BufferedImage crop = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int source = ((height - 1 - (top + y)) * width + left + x) * 4;
                int red = pixels.get(source) & 255;
                int green = pixels.get(source + 1) & 255;
                int blue = pixels.get(source + 2) & 255;
                int alpha = pixels.get(source + 3) & 255;
                crop.setRGB(x, y, alpha << 24 | red << 16 | green << 8 | blue);
            }
        }
        BufferedImage result = new BufferedImage(faceSize, faceSize, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(crop, 0, 0, faceSize, faceSize, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private void createPanorama() throws IOException {
        File directory = new File(configDirectory, "faces");
        File[] paths = { new File(directory, "positiveX.png"), new File(directory, "negativeX.png"),
                new File(directory, "positiveY.png"), new File(directory, "negativeY.png"),
                new File(directory, "positiveZ.png"), new File(directory, "negativeZ.png") };
        for (File path : paths) {
            if (!path.isFile()) {
                return;
            }
        }
        BufferedImage[] faces = new BufferedImage[paths.length];
        for (int i = 0; i < paths.length; i++) {
            faces[i] = javax.imageio.ImageIO.read(paths[i]);
            if (faces[i] == null) {
                throw new IOException("Invalid panorama face image: " + paths[i]);
            }
        }
        CubeFaces cubeFaces = new CubeFaces(faces[0], faces[1], faces[2], faces[3], faces[4], faces[5]);
        int faceSize = faces[0].getWidth();
        BufferedImage panorama = PanoramaProcessor.toEquirectangular(cubeFaces, faceSize * 2, faceSize);
        if (blurRadius > 0) {
            panorama = PanoramaProcessor.blur(panorama, blurRadius);
        }
        if (!javax.imageio.ImageIO.write(panorama, "png", new File(configDirectory, "panorama.png"))) {
            throw new IOException("No PNG image writer is available");
        }
    }

    String getBlurLabel() {
        return blurRadius == 0 ? I18n.format("gui.last_horizon.off")
                : I18n.format("gui.last_horizon.pixels", blurRadius);
    }

    String getRotationSpeedLabel() {
        return I18n.format("gui.last_horizon.multiplier", String.format(Locale.ROOT, "%.2f", rotationSpeed));
    }

    String getFieldOfViewLabel() {
        return I18n.format("gui.last_horizon.degrees", fieldOfView);
    }

    String getCaptureResolutionLabel() {
        return captureResolution == 0 ? I18n.format("gui.last_horizon.auto", CaptureDisplayState.getCaptureResolution())
                : I18n.format("gui.last_horizon.pixels", captureResolution);
    }

    float getSliderValue(int id) {
        switch (id) {
        case 0:
            return blurRadius / 16.0F;
        case 1:
            return (rotationSpeed - 0.05F) / 0.95F;
        case 2:
            return (fieldOfView - 90) / 80.0F;
        case 3:
            for (int i = 0; i < CAPTURE_RESOLUTION_OPTIONS.length; i++) {
                if (CAPTURE_RESOLUTION_OPTIONS[i] == captureResolution) {
                    return i / (float) (CAPTURE_RESOLUTION_OPTIONS.length - 1);
                }
            }
            return 0.0F;
        default:
            return 0.0F;
        }
    }

    boolean isCrispTextures() {
        return crispTextures;
    }

    boolean hasMenuGradients() {
        return menuGradients;
    }

    boolean hidesHud() {
        return hideHud;
    }

    boolean hidesLocalPlayer() {
        return hideLocalPlayer;
    }

    boolean hidesHand() {
        return hideHand;
    }

    boolean capturesOnDisconnect() {
        return captureOnDisconnect;
    }

    String getSettingsError() {
        return settingsError;
    }

    void cycleBlur(Minecraft client) {
        blurRadius = nextBlurOption(blurRadius);
        blurNoticeUntil = System.currentTimeMillis() + 2500L;
        saveSettings(client);
        queuePanoramaRebuild(client, "update blur");
        if (client.thePlayer != null) {
            client.thePlayer.addChatMessage(new ChatComponentText("Last Horizon blur radius: " + blurRadius));
        }
    }

    void setSliderValue(int id, float value) {
        switch (id) {
        case 0:
            blurRadius = Math.max(0, Math.min(16, Math.round(value * 16.0F)));
            break;
        case 1:
            rotationSpeed = 0.05F + Math.round(value * 19.0F) * 0.05F;
            break;
        case 2:
            fieldOfView = 90 + Math.round(value * 16.0F) * 5;
            break;
        case 3:
            int index = Math.round(value * (CAPTURE_RESOLUTION_OPTIONS.length - 1));
            captureResolution = CAPTURE_RESOLUTION_OPTIONS[index];
            break;
        default:
            return;
        }
        applyPanoramaOptions();
    }

    void saveSliderChanges(int id) {
        Minecraft client = Minecraft.getMinecraft();
        saveSettings(client);
        if (id == 0) {
            queuePanoramaRebuild(client, "update blur");
        }
    }

    void toggleCrispTextures() {
        crispTextures = !crispTextures;
        saveSettings(Minecraft.getMinecraft());
        IMAGE_VERSION.incrementAndGet();
    }

    void toggleMenuGradients() {
        menuGradients = !menuGradients;
        saveSettings(Minecraft.getMinecraft());
    }

    void toggleHideHud() {
        hideHud = !hideHud;
        saveSettings(Minecraft.getMinecraft());
    }

    void toggleHideLocalPlayer() {
        hideLocalPlayer = !hideLocalPlayer;
        saveSettings(Minecraft.getMinecraft());
    }

    void toggleHideHand() {
        hideHand = !hideHand;
        saveSettings(Minecraft.getMinecraft());
    }

    void toggleCaptureOnDisconnect() {
        captureOnDisconnect = !captureOnDisconnect;
        saveSettings(Minecraft.getMinecraft());
    }

    void resetSettings() {
        Minecraft client = Minecraft.getMinecraft();
        int oldBlurRadius = blurRadius;
        boolean oldCrispTextures = crispTextures;
        setDefaultSettings();
        saveSettings(client);
        if (blurRadius != oldBlurRadius) {
            queuePanoramaRebuild(client, "reset panorama blur");
        }
        if (crispTextures != oldCrispTextures) {
            IMAGE_VERSION.incrementAndGet();
        }
    }

    private void queuePanoramaRebuild(Minecraft client, String action) {
        IMAGE_WORKER.execute(() -> {
            try {
                createPanorama();
                IMAGE_VERSION.incrementAndGet();
            } catch (IOException | IllegalArgumentException exception) {
                client.addScheduledTask(() -> client.ingameGUI.getChatGUI().printChatMessage(
                        new ChatComponentText("Last Horizon could not " + action + ": " + exception.getMessage())));
            }
        });
    }

    private void saveSettings(Minecraft client) {
        CaptureDisplayState.setPanoramaOptions(rotationSpeed, fieldOfView, captureResolution, crispTextures,
                menuGradients);
        try {
            if (!configDirectory.mkdirs() && !configDirectory.isDirectory()) {
                throw new IOException("Cannot create " + configDirectory);
            }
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
            try (OutputStream output = new FileOutputStream(new File(configDirectory, "settings.properties"))) {
                settings.store(output, "Last Horizon settings");
            }
            settingsError = null;
        } catch (IOException exception) {
            settingsError = I18n.format("gui.last_horizon.save_error", exception.getMessage());
            if (client.thePlayer != null) {
                client.thePlayer.addChatMessage(new ChatComponentText(settingsError));
            } else {
                client.ingameGUI.getChatGUI().printChatMessage(new ChatComponentText(settingsError));
            }
        }
    }

    private void loadSettings() {
        setDefaultSettings();
        File file = new File(configDirectory, "settings.properties");
        if (!file.isFile()) {
            applyPanoramaOptions();
            return;
        }
        Properties settings = new Properties();
        try (FileInputStream input = new FileInputStream(file)) {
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
            settingsError = I18n.format("gui.last_horizon.load_error", exception.getMessage());
            Minecraft.getMinecraft().ingameGUI.getChatGUI().printChatMessage(new ChatComponentText(settingsError));
        }
        applyPanoramaOptions();
    }

    private void setDefaultSettings() {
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

    private void applyPanoramaOptions() {
        CaptureDisplayState.setPanoramaOptions(rotationSpeed, fieldOfView, captureResolution, crispTextures,
                menuGradients);
    }

    private float parseFloatRange(String value, float minimum, float maximum, float step, String name) {
        float parsed = Float.parseFloat(value);
        if (parsed < minimum || parsed > maximum
                || Math.abs((parsed - minimum) / step - Math.round((parsed - minimum) / step)) > 0.001F) {
            throw new IllegalArgumentException("Unsupported " + name + ": " + value);
        }
        return parsed;
    }

    private int parseIntRange(String value, int minimum, int maximum, int step, String name) {
        int parsed = Integer.parseInt(value);
        if (parsed < minimum || parsed > maximum || (parsed - minimum) % step != 0) {
            throw new IllegalArgumentException("Unsupported " + name + ": " + value);
        }
        return parsed;
    }

    private int parseIntOption(String value, int[] options, String name) {
        int parsed = Integer.parseInt(value);
        for (int option : options) {
            if (option == parsed) {
                return parsed;
            }
        }
        throw new IllegalArgumentException("Unsupported " + name + ": " + value);
    }

    private boolean parseBoolean(Properties settings, String name, boolean defaultValue) {
        String value = settings.getProperty(name);
        if (value == null) {
            return defaultValue;
        }
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException(name + " must be true or false");
    }

    private void loadPanoramaTextures() {
        long version = IMAGE_VERSION.get();
        File facesDirectory = new File(configDirectory, "faces");
        String[] panoramaFaceNames = { "positiveZ", "negativeX", "negativeZ", "positiveX", "positiveY", "negativeY" };
        File[] paths = new File[panoramaFaceNames.length];
        BufferedImage[] faces = new BufferedImage[panoramaFaceNames.length];
        for (int i = 0; i < paths.length; i++) {
            paths[i] = new File(facesDirectory, panoramaFaceNames[i] + ".png");
            if (!paths[i].isFile()) {
                loadedVersion = version;
                return;
            }
        }
        try {
            for (int i = 0; i < faces.length; i++) {
                faces[i] = javax.imageio.ImageIO.read(paths[i]);
                if (faces[i] == null) {
                    throw new IOException("Invalid panorama face image: " + paths[i]);
                }
                if (blurRadius > 0) {
                    faces[i] = PanoramaProcessor.blur(faces[i], blurRadius);
                }
            }
            for (int i = 0; i < faces.length; i++) {
                ResourceLocation textureId = new ResourceLocation(
                        "textures/gui/title/background/panorama_" + i + ".png");
                DynamicTexture texture = new DynamicTexture(faces[i]);
                if (!Minecraft.getMinecraft().getTextureManager().loadTexture(textureId, texture)) {
                    throw new IOException("Could not register panorama face " + i);
                }
                Minecraft.getMinecraft().getTextureManager().bindTexture(textureId);
                int filter = CaptureDisplayState.getTextureFilter();
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
            }
            loadedVersion = version;
        } catch (IOException | RuntimeException exception) {
            Minecraft.getMinecraft().ingameGUI.getChatGUI().printChatMessage(new ChatComponentText(
                    "Last Horizon could not load its title panorama faces: " + exception.getMessage()));
            loadedVersion = version;
        }
    }
}
