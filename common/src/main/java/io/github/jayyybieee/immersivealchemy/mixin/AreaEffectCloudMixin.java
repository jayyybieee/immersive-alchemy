package io.github.jayyybieee.immersivealchemy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.jayyybieee.immersivealchemy.ChaosEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.alchemy.PotionContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AreaEffectCloud.class)
abstract class AreaEffectCloudMixin {
    @Shadow private PotionContents potionContents;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/effect/MobEffect;applyInstantenousEffect(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"))
    private void immersiveAlchemy$applyChaos(MobEffect effect, Entity source, Entity owner, LivingEntity target,
                                            int amplifier, double intensity, Operation<Void> original) {
        if (effect instanceof ChaosEffect chaos) {
            chaos.applyFromPotion(target, amplifier, potionContents.getAllEffects());
        } else {
            original.call(effect, source, owner, target, amplifier, intensity);
        }
    }
}
