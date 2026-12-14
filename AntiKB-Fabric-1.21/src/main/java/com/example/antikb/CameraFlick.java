package com.example.antikb;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;

/** Applies a one-frame 120-degree camera turn after local-player knockback. */
public final class CameraFlick {
    private static final float TURN_DEGREES = 120.0F;
    private static ClientPlayerEntity targetPlayer;
    private static boolean restorePending;
    private static boolean appliedThisFrame;

    private CameraFlick() {}

    public static void trigger(ClientPlayerEntity player) {
        if (player == null) return;

        targetPlayer = player;
        restorePending = true;
        appliedThisFrame = false;
    }

    public static boolean shouldApply(Entity focusedEntity) {
        return restorePending && !appliedThisFrame && focusedEntity == targetPlayer;
    }

    public static float getTurnedYaw(float originalCameraYaw) {
        return originalCameraYaw + TURN_DEGREES;
    }

    public static void markApplied() {
        appliedThisFrame = true;
    }

    /** Clear the one-frame camera request after the frame has been rendered. */
    public static void restoreAfterRender(MinecraftClient client) {
        restorePending = false;
        appliedThisFrame = false;
        targetPlayer = null;
    }
}
