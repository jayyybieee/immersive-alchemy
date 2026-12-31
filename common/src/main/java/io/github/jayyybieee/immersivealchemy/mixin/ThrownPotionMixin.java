package io.github.jayyybieee.immersivealchemy.mixin;

import io.github.jayyybieee.immersivealchemy.ChaosEffect;
import io.github.jayyybieee.immersivealchemy.PotionProcessing;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(ThrownPotion.class)
abstract class ThrownPotionMixin {
    @Redirect(method = "applySplash", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/effect/MobEffect;applyInstantenousEffect(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"))
    private void immersiveAlchemy$applyChaos(MobEffect effect, Entity source, Entity owner, LivingEntity target,
                                            int amplifier, double intensity, List<MobEffectInstance> effects, Entity hit) {
        if (effect instanceof ChaosEffect chaos) {
            chaos.applyFromPotion(target, amplifier, effects);
        } else {
            effect.applyInstantenousEffect(source, owner, target, amplifier, intensity);
        }
    }

    // The cloud already quarters base potion durations. This call only adds custom effects.
    @Redirect(method = "makeAreaOfEffectCloud", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/AreaEffectCloud;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)V"))
    private void immersiveAlchemy$scaleCustomEffects(AreaEffectCloud cloud, MobEffectInstance effect) {
        cloud.addEffect(effect.getEffect().isInstantenous() ? effect : PotionProcessing.copyEffect(effect,
                effect.mapDuration(duration -> Math.max(1, duration / 4)), effect.getAmplifier()));
    }
}
