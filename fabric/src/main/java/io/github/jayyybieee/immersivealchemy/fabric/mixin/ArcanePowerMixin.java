package io.github.jayyybieee.immersivealchemy.fabric.mixin;

import io.github.jayyybieee.immersivealchemy.AlchemyPotions;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
abstract class ArcanePowerMixin {
    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float immersiveAlchemy$amplifyMagic(float amount, DamageSource source) {
        LivingEntity target = (LivingEntity) (Object) this;
        return target.level().isClientSide ? amount : AlchemyPotions.amplifyMagic(source, amount);
    }
}
