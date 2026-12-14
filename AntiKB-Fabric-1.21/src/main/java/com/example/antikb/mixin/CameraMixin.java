package com.example.antikb.mixin;

import com.example.antikb.CameraFlick;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Changes the rendered camera itself, without changing the player's saved look direction. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void antikb$applyHitCameraTurn(
            BlockView area,
            Entity focusedEntity,
            boolean thirdPerson,
            boolean inverseView,
            float tickDelta,
            CallbackInfo ci
    ) {
        if (!thirdPerson && CameraFlick.shouldApply(focusedEntity)) {
            Camera camera = (Camera) (Object) this;
            setRotation(CameraFlick.getTurnedYaw(camera.getYaw()), camera.getPitch());
            CameraFlick.markApplied();
        }
    }
}
