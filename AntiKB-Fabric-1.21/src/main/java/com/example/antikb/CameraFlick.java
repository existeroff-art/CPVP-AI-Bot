package com.example.antikb;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/** Brief 120-degree camera snap, restored at the end of the next render pass. */
public final class CameraFlick {
    private static boolean restorePending;
    private static float originalYaw;

    private CameraFlick() {}

    public static void trigger(ClientPlayerEntity player) {
        if (player == null) return;

        if (!restorePending) {
            originalYaw = player.getYaw();
        }
        player.setYaw(originalYaw + 120.0F);
        restorePending = true;
    }

    public static void restoreAfterRender(MinecraftClient client) {
        if (!restorePending) return;

        if (client.player != null) {
            client.player.setYaw(originalYaw);
        }
        restorePending = false;
    }
}
