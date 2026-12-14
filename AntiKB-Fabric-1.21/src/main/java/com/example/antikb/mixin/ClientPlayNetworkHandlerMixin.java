package com.example.antikb.mixin;

import com.example.antikb.CameraFlick;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Shadow @Final private MinecraftClient client;

    /** React immediately after vanilla applies a server velocity update. */
    @Inject(method = "onEntityVelocityUpdate", at = @At("TAIL"))
    private void antikb$reverseLocalPlayerVelocity(
            EntityVelocityUpdateS2CPacket packet, CallbackInfo ci) {
        if (client.player == null || packet.getId() != client.player.getId()) {
            return;
        }

        // Packet components are fixed-point values scaled by 8000.
        double x = packet.getVelocityX() / 8000.0;
        double y = packet.getVelocityY() / 8000.0;
        double z = packet.getVelocityZ() / 8000.0;

        if (x * x + z * z < 1.0E-8) {
            return;
        }

        client.player.setVelocity(-x, y, -z);
        client.player.velocityModified = true;
        CameraFlick.trigger(client.player);
    }
}
