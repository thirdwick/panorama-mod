# Last Horizon

Last Horizon is a client-side mod that captures six views of the world you leave and uses them as the title-screen panorama. Separate builds are provided for Fabric 1.20.1, Fabric 1.21.11, Fabric 26.3, Fabric 26.4, and Forge 1.8.9.
All of these except 1.8.9 and the newest version are unsupported.

## Capture a panorama

1. Join the world and stop at the location you want to remember.
2. Choose **Disconnect**, **Save and Quit**, or the equivalent leave-world button from the pause menu.
3. Last Horizon briefly delays the action while it renders six directions, then continues the normal disconnect. On Fabric 26.3 and 26.4 the captured cube faces replace the title screen's cubemap; the other targets use their version-specific panorama rendering.

Capture overrides only the render camera; it does not change the player's yaw, pitch, or position. Forge 1.8.9 uses a temporary, unspawned camera entity so chunk visibility follows each panorama face, holds the current display frame while captures render, and renders the title cubemap without vanilla's panorama blur at the display's vertical resolution (minimum 1024 pixels). The Forge title panorama rotates at three times vanilla speed with a wider 140-degree view. The HUD, local player, and hand are excluded from captured frames, and the previous camera perspective is restored before disconnecting. Captures are saved under `config/last-horizon/faces/`; the generated equirectangular image is `config/last-horizon/panorama.png`.

Fabric 26.3 and 26.4 also use a temporary camera rotation without changing player rotations and keep the frozen pause-menu frame upright while the six views render. They wait five rendered frames at each direction for chunk visibility to settle, render one normal-camera frame behind the freeze before disconnecting, horizontally mirror all six faces to match Minecraft's cubemap sampling, and align the title renderer to the capture camera's forward and up axes. Their capture size defaults to the display height (minimum 1024 pixels), bounded by the GPU's cubemap texture limit; a selected size resamples the square crop from the game's render target.

### Settings

On Forge 1.8.9 and Fabric 26.3/26.4, open **Last Horizon Settings** from Minecraft's Options screen or pause menu to adjust blur, panorama speed, field of view, and capture resolution with sliders. Hover any setting for a description. The screen also controls texture filtering, menu gradients, capture-on-disconnect, and whether the HUD/player/hand are hidden while frames are captured. Changes are saved in `config/last-horizon/settings.properties`; **Reset to defaults** restores the original settings. The **Cycle panorama blur** keybind starts unbound. Assign it in Controls to
cycle through blur radii 0, 2, 4, and 8.

### Shaders and limitations

The mod captures the rendered game framebuffer, so shader effects are included when the shader loader has applied them to that framebuffer. Compatibility depends on the shader loader's render pipeline; shader effects are not run again on the title screen.

Capture runs when you choose the leave-world action from the pause menu. A forced disconnect (such as a kick), crash, or closing the game directly does not run that action and therefore cannot trigger a fresh capture. Fabric 1.20.1/1.21.11 display the equirectangular image as a static 2D background; Forge 1.8.9 and Fabric 26.3/26.4 feed the captured faces to the vanilla rotating cubemap.

## Compatibility

- Fabric 1.20.1 — Java 17 or newer.
- Fabric 1.21.11 — Java 21 or newer.
- Fabric 26.3 — Java 25 or newer.
- Fabric 26.4 — Java 25 or newer.
- Forge 1.8.9 — Java 8. OptiFine is optional; Last Horizon does not compile against or require it.

Each Minecraft target has its own jar. Do not install more than one Last Horizon jar in the same game instance.

## Build

Build the shared core and Fabric jars from the project root with the required Java toolchains available:

```text
.\gradlew.bat :core:test :fabric:build :fabric12111:build :fabric263:build :fabric264:build
```

Fabric 26.3 and 26.4 require Java 25. The jars are written to each module's `build/libs/` directory.

Build the Forge jar separately with Java 8 from `forge189/`:

```text
.\gradlew.bat build
```

The Forge jar is written to `forge189/build/libs/`.
