package io.github.jayyybieee.immersivealchemy.fabric.mixin;

import io.github.jayyybieee.immersivealchemy.client.StirringFocus;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class FabricGuiMixin {
    @Inject(method = {"renderItemHotbar", "renderCrosshair", "renderExperienceBar", "renderExperienceLevel", "renderSelectedItemName"},
            at = @At("HEAD"), cancellable = true)
    private void immersiveAlchemy$hideFocusedHud(CallbackInfo ci) {
        if (StirringFocus.current() != null) ci.cancel();
    }
}
