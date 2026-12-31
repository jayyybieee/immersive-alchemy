package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Reads and writes the vanilla 1.20.1 potion tags without mixing them into brewing history. */
public record PotionContents(Optional<Potion> potion, Optional<Integer> customColor, List<MobEffectInstance> customEffects) {
    public static final PotionContents EMPTY = new PotionContents(Optional.empty(), Optional.empty(), List.of());
    public static final String BREWED_NAME = "immersive_alchemy:brewed_name";
    private static final String DATA = "immersive_alchemy:data";

    public PotionContents(Potion potion) {
        this(Optional.of(potion), Optional.empty(), List.of());
    }

    public static PotionContents read(ItemStack stack) {
        var base = PotionUtils.getPotion(stack);
        var tag = stack.getTag();
        Optional<Integer> color = tag != null && tag.contains("CustomPotionColor", Tag.TAG_ANY_NUMERIC)
                ? Optional.of(tag.getInt("CustomPotionColor")) : Optional.empty();
        return new PotionContents(base == Potions.EMPTY ? Optional.empty() : Optional.of(base), color,
                PotionUtils.getCustomEffects(stack));
    }

    public void write(ItemStack stack) {
        PotionUtils.setPotion(stack, potion.orElse(Potions.EMPTY));
        stack.removeTagKey("CustomPotionEffects");
        PotionUtils.setCustomEffects(stack, customEffects);
        stack.removeTagKey("CustomPotionColor");
        customColor.ifPresent(color -> stack.getOrCreateTag().putInt("CustomPotionColor", color));
    }

    public List<MobEffectInstance> getAllEffects() {
        var effects = new ArrayList<MobEffectInstance>();
        potion.ifPresent(base -> effects.addAll(base.getEffects()));
        effects.addAll(customEffects);
        return effects;
    }

    public int getColor() {
        return customColor.orElseGet(() -> PotionUtils.getColor(getAllEffects()));
    }

    public static ItemStack createItemStack(Item item, Potion potion) {
        return PotionUtils.setPotion(new ItemStack(item), potion);
    }

    static ResourceLocation effectId(MobEffectInstance effect) {
        return BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect());
    }

    static CompoundTag alchemyData(ItemStack stack) {
        var data = stack.getTagElement(DATA);
        return data == null ? new CompoundTag() : data.copy();
    }

    static void setAlchemyData(ItemStack stack, CompoundTag data) {
        stack.addTagElement(DATA, data);
    }

    static void setBrewedName(ItemStack stack, Component name) {
        stack.getOrCreateTag().putString(BREWED_NAME, Component.Serializer.toJson(name));
    }

    public static Component brewedName(ItemStack stack) {
        var tag = stack.getTag();
        if (tag == null || !tag.contains(BREWED_NAME, Tag.TAG_STRING)) return null;
        try {
            return Component.Serializer.fromJson(tag.getString(BREWED_NAME));
        } catch (com.google.gson.JsonParseException ignored) {
            return null;
        }
    }
}
