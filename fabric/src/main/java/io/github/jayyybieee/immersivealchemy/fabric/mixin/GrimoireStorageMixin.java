package io.github.jayyybieee.immersivealchemy.fabric.mixin;

import io.github.jayyybieee.immersivealchemy.GrimoireStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class GrimoireStorageMixin implements GrimoireStorage {
    @Unique private CompoundTag immersiveAlchemy$data = new CompoundTag();

    @Override
    public CompoundTag immersiveAlchemy$playerData() {
        return immersiveAlchemy$data;
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void immersiveAlchemy$readGrimoire(CompoundTag tag, CallbackInfo ci) {
        immersiveAlchemy$data = tag.getCompound("NeoForgeData").copy();
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void immersiveAlchemy$saveGrimoire(CompoundTag tag, CallbackInfo ci) {
        // Preserve the journal's existing save format when moving a world between loaders.
        if (!immersiveAlchemy$data.isEmpty()) tag.put("NeoForgeData", immersiveAlchemy$data.copy());
    }
}
