package com.thirdwick.lasthorizon.forge189;

import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.Display;

public final class CaptureDisplayState {
    private static volatile boolean frozen;
    private static volatile float rotationSpeed = 0.3F;
    private static volatile float fieldOfView = 140.0F;
    private static volatile int captureResolution;
    private static volatile boolean crispTextures = true;
    private static volatile boolean menuGradients = true;
    private static int cachedDisplayHeight = -1;
    private static int cachedResolution;

    private CaptureDisplayState() {
    }

    public static void setFrozen(boolean value) {
        frozen = value;
    }

    public static int getPanoramaResolution() {
        int displayHeight = Minecraft.getMinecraft().displayHeight;
        if (displayHeight != cachedDisplayHeight) {
            int maxTextureSize = GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE);
            cachedResolution = Math.min(Math.max(1024, displayHeight), maxTextureSize);
            cachedDisplayHeight = displayHeight;
        }
        return cachedResolution;
    }

    public static int getCaptureResolution() {
        int resolution = captureResolution == 0 ? Math.max(1024, Minecraft.getMinecraft().displayHeight)
                : captureResolution;
        return Math.min(resolution, GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE));
    }

    public static float getRotationSpeed() {
        return rotationSpeed;
    }

    public static float getFieldOfView() {
        return fieldOfView;
    }

    public static int getTextureFilter() {
        return crispTextures ? GL11.GL_NEAREST : GL11.GL_LINEAR;
    }

    public static int getMenuGradientColor(int color) {
        return menuGradients ? color : color & 0x00FFFFFF;
    }

    public static void setPanoramaOptions(float speed, float fov, int resolution, boolean crisp, boolean gradients) {
        rotationSpeed = speed;
        fieldOfView = fov;
        captureResolution = resolution;
        crispTextures = crisp;
        menuGradients = gradients;
        cachedDisplayHeight = -1;
    }

    public static void updateDisplay() {
        if (frozen) {
            Display.processMessages();
        } else {
            Display.update();
        }
    }
}
