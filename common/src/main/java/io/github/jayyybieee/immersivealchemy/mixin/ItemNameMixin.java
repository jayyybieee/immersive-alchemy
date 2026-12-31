package io.github.jayyybieee.immersivealchemy.mixin;

import io.github.jayyybieee.immersivealchemy.PotionContents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Item.class)
abstract class ItemNameMixin {
    @Inject(method = "getName(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/network/chat/Component;",
            at = @At("HEAD"), cancellable = true)
    private void immersiveAlchemy$brewedName(ItemStack stack, CallbackInfoReturnable<Component> result) {
        if (stack.getItem() instanceof PotionItem) {
            Component name = PotionContents.brewedName(stack);
            if (name != null) result.setReturnValue(name);
        }
    }
}
