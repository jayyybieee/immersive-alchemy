package io.github.jayyybieee.immersivealchemy.fabric.mixin;

import io.github.jayyybieee.immersivealchemy.client.StirringFocus;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class FabricGameRendererMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void immersiveAlchemy$focusFov(CallbackInfoReturnable<Double> cir) {
        StirringFocus focus = StirringFocus.cameraFocus();
        if (focus != null) cir.setReturnValue(focus.focusFov(cir.getReturnValueD()));
    }

}
