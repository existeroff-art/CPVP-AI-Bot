package com.example.antikb.mixin;

import com.example.antikb.CameraFlick;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    // MinecraftClient.render has one boolean parameter in Minecraft 1.21.
    @Inject(method = "render", at = @At("TAIL"))
    private void antikb$restoreCameraAfterFrame(boolean tick, CallbackInfo ci) {
        CameraFlick.restoreAfterRender((MinecraftClient) (Object) this);
    }
}
