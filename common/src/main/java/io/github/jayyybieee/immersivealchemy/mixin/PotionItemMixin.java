package io.github.jayyybieee.immersivealchemy.mixin;

import io.github.jayyybieee.immersivealchemy.ChaosEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PotionItem.class)
abstract class PotionItemMixin {
    @Redirect(method = "finishUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/effect/MobEffect;applyInstantenousEffect(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"))
    private void immersiveAlchemy$applyChaos(MobEffect effect, Entity source, Entity owner, LivingEntity target,
                                            int amplifier, double intensity, ItemStack stack, Level level, LivingEntity user) {
        if (effect instanceof ChaosEffect chaos) {
            chaos.applyFromPotion(target, amplifier, PotionUtils.getMobEffects(stack));
        } else {
            effect.applyInstantenousEffect(source, owner, target, amplifier, intensity);
        }
    }
}
