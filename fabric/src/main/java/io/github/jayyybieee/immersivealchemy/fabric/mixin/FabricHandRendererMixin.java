package io.github.jayyybieee.immersivealchemy.fabric.mixin;

import io.github.jayyybieee.immersivealchemy.client.StirringFocus;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class FabricHandRendererMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void immersiveAlchemy$hideHands(CallbackInfo ci) {
        if (StirringFocus.current() != null) ci.cancel();
    }
}
