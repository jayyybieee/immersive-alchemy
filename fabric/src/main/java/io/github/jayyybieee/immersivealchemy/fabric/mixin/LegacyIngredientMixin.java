package io.github.jayyybieee.immersivealchemy.fabric.mixin;

import io.github.jayyybieee.immersivealchemy.AlchemyDefinitions;
import io.github.jayyybieee.immersivealchemy.ImmersiveAlchemy;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(MappedRegistry.class)
abstract class LegacyIngredientMixin<T> {
    @Shadow public abstract ResourceKey<? extends Registry<T>> key();
    @Shadow public abstract Optional<Holder.Reference<T>> getHolder(ResourceLocation id);

    @Inject(method = "getHolder(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;", at = @At("RETURN"), cancellable = true)
    private void immersiveAlchemy$legacyItem(ResourceLocation id, CallbackInfoReturnable<Optional<Holder.Reference<T>>> cir) {
        immersiveAlchemy$resolveLegacyItem(id, cir);
    }

    @Inject(method = "getHolder(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;", at = @At("RETURN"), cancellable = true)
    private void immersiveAlchemy$legacyItemKey(ResourceKey<T> id, CallbackInfoReturnable<Optional<Holder.Reference<T>>> cir) {
        immersiveAlchemy$resolveLegacyItem(id.location(), cir);
    }

    @Unique
    private void immersiveAlchemy$resolveLegacyItem(ResourceLocation id, CallbackInfoReturnable<Optional<Holder.Reference<T>>> cir) {
        if (cir.getReturnValue().isPresent() || !key().equals(Registries.ITEM)
                || !id.getNamespace().equals(ImmersiveAlchemy.MOD_ID)) return;
        ResourceLocation replacement = AlchemyDefinitions.legacyItemId(id);
        if (replacement != null) cir.setReturnValue(getHolder(replacement));
    }
}
