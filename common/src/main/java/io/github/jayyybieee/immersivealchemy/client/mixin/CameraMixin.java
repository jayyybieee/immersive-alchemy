package io.github.jayyybieee.immersivealchemy.client.mixin;

import io.github.jayyybieee.immersivealchemy.client.StirringFocus;
import io.github.jayyybieee.styxlib.api.StationCamera;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"))
    private void immersiveAlchemy$focus(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partialTick, CallbackInfo ci) {
        StirringFocus focus = StirringFocus.cameraFocus();
        if (focus == null) return;

        Camera camera = (Camera)(Object)this;
        Vec3 original = camera.getPosition();
        Vec3 target = Vec3.atCenterOf(focus.pos()).add(0, 0.36, 0);
        Vec3 candidate = target.add(focus.cameraSide().scale(1.58)).add(0, 1.78, 0);

        // Frame the same cardinal face for the entire interaction, even when the player opened it diagonally.
        Vec3 probe = Vec3.atCenterOf(focus.pos()).add(0, 0.55, 0);
        Vec3 position = StationCamera.avoidObstruction(level, entity, probe, candidate, 0.12);
        focus.frameDistance(position.distanceTo(target));
        StationCamera initial = new StationCamera(original, camera.getYRot(), camera.getXRot());
        StationCamera focused = initial.blend(StationCamera.lookingAt(position, target), focus.cameraBlend());
        setPosition(focused.position());
        setRotation(focused.yaw(), focused.pitch());
    }
}
