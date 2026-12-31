package io.github.jayyybieee.immersivealchemy.mixin;

import io.github.jayyybieee.immersivealchemy.ChaosEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.alchemy.Potion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

@Mixin(AreaEffectCloud.class)
abstract class AreaEffectCloudMixin {
    @Shadow private Potion potion;
    @Shadow private List<MobEffectInstance> effects;

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/effect/MobEffect;applyInstantenousEffect(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"))
    private void immersiveAlchemy$applyChaos(MobEffect effect, Entity source, Entity owner, LivingEntity target,
                                            int amplifier, double intensity) {
        if (effect instanceof ChaosEffect chaos) {
            var explicit = new ArrayList<>(potion.getEffects());
            explicit.addAll(effects);
            chaos.applyFromPotion(target, amplifier, explicit);
        } else {
            effect.applyInstantenousEffect(source, owner, target, amplifier, intensity);
        }
    }
}
