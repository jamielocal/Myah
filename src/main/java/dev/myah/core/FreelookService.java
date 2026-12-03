package dev.myah.core;

import dev.myah.config.MyahConfig;
import dev.myah.ui.clickgui.input.InputBinding;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MouseHelper;
import net.minecraftforge.client.event.EntityViewRenderEvent;

/** Lets the local camera look around without changing the direction retained by the player. */
public final class FreelookService {
    private final MyahConfig config;
    private boolean active;
    private int previousThirdPersonView;
    private float cameraYaw;
    private float cameraPitch;
    private MouseHelper originalMouseHelper;
    private final MouseHelper cameraMouseHelper = new MouseHelper() {
        @Override public void mouseXYChange() {
            originalMouseHelper.mouseXYChange();
            float sensitivity = Minecraft.getMinecraft().gameSettings.mouseSensitivity * .6F + .2F;
            float amount = sensitivity * sensitivity * sensitivity * 1.2F;
            cameraYaw += originalMouseHelper.deltaX * amount;
            float pitch = originalMouseHelper.deltaY * amount;
            cameraPitch = clampPitch(cameraPitch + (Minecraft.getMinecraft().gameSettings.invertMouse ? pitch : -pitch));
            deltaX = 0;
            deltaY = 0;
        }

        @Override public void grabMouseCursor() { originalMouseHelper.grabMouseCursor(); }
        @Override public void ungrabMouseCursor() { originalMouseHelper.ungrabMouseCursor(); }
    };

    public FreelookService(MyahConfig config) {
        this.config = config;
    }

    public void tick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayer player = minecraft.thePlayer;
        boolean wanted = config.utilities.freelook && minecraft.theWorld != null && player != null
            && minecraft.currentScreen == null && InputBinding.isDown(config.utilities.freelookKey);
        if (!wanted) {
            reset();
            return;
        }
        if (!active) {
            active = true;
            previousThirdPersonView = minecraft.gameSettings.thirdPersonView;
            cameraYaw = player.rotationYaw;
            cameraPitch = player.rotationPitch;
            originalMouseHelper = minecraft.mouseHelper;
            minecraft.mouseHelper = cameraMouseHelper;
            minecraft.gameSettings.thirdPersonView = 1;
            return;
        }
        minecraft.gameSettings.thirdPersonView = 1;
    }

    public void applyCamera(EntityViewRenderEvent.CameraSetup event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayer player = minecraft.thePlayer;
        if (!active || player == null) return;
        event.yaw = cameraYaw;
        event.pitch = cameraPitch;
    }

    public void reset() {
        if (!active) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.mouseHelper == cameraMouseHelper && originalMouseHelper != null) minecraft.mouseHelper = originalMouseHelper;
        originalMouseHelper = null;
        minecraft.gameSettings.thirdPersonView = previousThirdPersonView;
        active = false;
    }

    static float clampPitch(float value) {
        return Math.max(-90F, Math.min(90F, value));
    }

}
