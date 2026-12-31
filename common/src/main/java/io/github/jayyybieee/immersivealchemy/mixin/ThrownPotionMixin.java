package io.github.jayyybieee.immersivealchemy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.jayyybieee.immersivealchemy.ChaosEffect;
import io.github.jayyybieee.immersivealchemy.PotionProcessing;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.alchemy.PotionContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ThrownPotion.class)
abstract class ThrownPotionMixin {
    @WrapOperation(method = "applySplash", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/effect/MobEffect;applyInstantenousEffect(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"))
    private void immersiveAlchemy$applyChaos(MobEffect effect, Entity source, Entity owner, LivingEntity target,
                                            int amplifier, double intensity, Operation<Void> original,
                                            Iterable<MobEffectInstance> effects) {
        if (effect instanceof ChaosEffect chaos) {
            chaos.applyFromPotion(target, amplifier, effects);
        } else {
            original.call(effect, source, owner, target, amplifier, intensity);
        }
    }

    // Vanilla already quarters base potion durations, but applies custom effects at full duration.
    @ModifyVariable(method = "makeAreaOfEffectCloud", at = @At("HEAD"), argsOnly = true)
    private PotionContents immersiveAlchemy$scaleCustomEffects(PotionContents contents) {
        var effects = contents.customEffects().stream().map(effect -> {
            if (effect.getEffect().value().isInstantenous()) return effect;
            return PotionProcessing.copyEffect(effect, effect.mapDuration(duration -> Math.max(1, duration / 4)),
                    effect.getAmplifier());
        }).toList();
        return new PotionContents(contents.potion(), contents.customColor(), effects);
    }
}
