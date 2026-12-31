package io.github.jayyybieee.immersivealchemy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.jayyybieee.immersivealchemy.ChaosEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Consumer;

@Mixin(PotionItem.class)
abstract class PotionItemMixin {
    @WrapOperation(method = "finishUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/alchemy/PotionContents;forEachEffect(Ljava/util/function/Consumer;)V"))
    private void immersiveAlchemy$applyChaos(PotionContents contents, Consumer<MobEffectInstance> apply,
                                            Operation<Void> original, ItemStack stack, Level level, LivingEntity target) {
        original.call(contents, (Consumer<MobEffectInstance>) effect -> {
            if (effect.getEffect().value() instanceof ChaosEffect chaos) {
                chaos.applyFromPotion(target, effect.getAmplifier(), contents.getAllEffects());
            } else {
                apply.accept(effect);
            }
        });
    }
}
