package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** An inert, single-effect extract for potion purification. */
public final class EssenceExtract extends Item {
    EssenceExtract() { super(new Properties().stacksTo(16)); }

    public static ItemStack create(ResourceLocation effect) {
        ItemStack stack = new ItemStack(ImmersiveAlchemy.EXTRACT.get());
        CompoundTag data = new CompoundTag();
        data.putString("Essence", effect.toString());
        PotionContents.setAlchemyData(stack, data);
        return stack;
    }

    public static ResourceLocation effect(ItemStack stack) {
        if (!stack.is(ImmersiveAlchemy.EXTRACT.get())) return null;
        String id = PotionContents.alchemyData(stack).getString("Essence");
        return id.isEmpty() ? null : ResourceLocation.tryParse(id);
    }

    public static Component name(ResourceLocation effect) {
        return BuiltInRegistries.MOB_EFFECT.getOptional(effect)
                .map(net.minecraft.world.effect.MobEffect::getDisplayName).orElse(Component.literal(effect.toString()));
    }

    @Override public Component getName(ItemStack stack) {
        ResourceLocation effect = effect(stack);
        return effect == null ? super.getName(stack) : Component.translatable("item.immersive_alchemy.essence_extract.named", name(effect));
    }
}
