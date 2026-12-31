package io.github.jayyybieee.immersivealchemy;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Optional;

public final class PotionProcessing {
    static final String PURIFIED_EFFECT = "immersive_alchemy:purified_effect";
    static final String REFINEMENT = "immersive_alchemy:refinement";

    private PotionProcessing() {}

    public static boolean isPotion(ItemStack stack) {
        return stack.getCount() == 1 && stack.hasTag()
                && (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION));
    }

    public static boolean isModifier(ItemStack stack) {
        return stack.is(Items.GUNPOWDER) || stack.is(Items.DRAGON_BREATH)
                || stack.is(Items.REDSTONE) || stack.is(Items.GLOWSTONE_DUST) || EssenceExtract.effect(stack) != null;
    }

    static ItemStack apply(ItemStack input, ItemStack ingredient) {
        if (!isPotion(input) || !isModifier(ingredient)) return ItemStack.EMPTY;
        if (ingredient.is(Items.REDSTONE) || ingredient.is(Items.GLOWSTONE_DUST)) return refine(input, ingredient);
        if (ingredient.is(Items.GUNPOWDER) || ingredient.is(Items.DRAGON_BREATH)) return convert(input, ingredient);
        return purify(input, EssenceExtract.effect(ingredient));
    }

    private static ItemStack convert(ItemStack input, ItemStack ingredient) {
        Item target;
        if (input.is(Items.POTION) && ingredient.is(Items.GUNPOWDER)) target = Items.SPLASH_POTION;
        else if (input.is(Items.SPLASH_POTION) && ingredient.is(Items.DRAGON_BREATH)) target = Items.LINGERING_POTION;
        else return ItemStack.EMPTY;
        ItemStack output = new ItemStack(target);
        output.setTag(input.getTag().copy());
        var data = PotionContents.alchemyData(output);
        PotionNames.update(output, data.getCompound(EssenceColor.POINTS));
        return output;
    }

    static ItemStack refine(ItemStack input, ItemStack modifier) {
        boolean durationRefinement = modifier.is(Items.REDSTONE);
        if ((!durationRefinement && !modifier.is(Items.GLOWSTONE_DUST)) || input.getCount() != 1
                || !(input.is(Items.POTION) || input.is(Items.SPLASH_POTION) || input.is(Items.LINGERING_POTION))) return ItemStack.EMPTY;
        var history = PotionContents.alchemyData(input);
        if (history.contains(REFINEMENT)) return ItemStack.EMPTY;
        var contents = PotionContents.read(input);
        if (contents.potion().isPresent() || contents.customEffects().isEmpty()) return ItemStack.EMPTY;

        var refined = new ArrayList<MobEffectInstance>();
        boolean changed = false;
        for (var effect : contents.customEffects()) {
            int duration = effect.getDuration();
            int amplifier = effect.getAmplifier();
            boolean timed = !effect.getEffect().isInstantenous() && !effect.isInfiniteDuration();
            if (durationRefinement) {
                if (timed) duration = (int) Math.min(Integer.MAX_VALUE, (long) duration * 3 / 2);
            } else {
                var rule = EssenceDefinitions.rule(PotionContents.effectId(effect));
                if (rule != null && amplifier < rule.maxLevel() - 1) {
                    amplifier++;
                    if (timed) duration = Math.max(1, duration / 2);
                }
            }
            if (duration == effect.getDuration() && amplifier == effect.getAmplifier()) {
                refined.add(effect);
                continue;
            }
            changed = true;
            refined.add(copyEffect(effect, duration, amplifier));
        }
        if (!changed) return ItemStack.EMPTY;
        ItemStack output = input.copy();
        new PotionContents(contents.potion(), contents.customColor(), refined).write(output);
        history.putString(REFINEMENT, durationRefinement ? "duration" : "potency");
        PotionContents.setAlchemyData(output, history);
        PotionNames.update(output, history.getCompound(EssenceColor.POINTS));
        return output;
    }

    public static MobEffectInstance copyEffect(MobEffectInstance effect, int duration, int amplifier) {
        var copy = new MobEffectInstance(effect.getEffect(), duration, amplifier,
                effect.isAmbient(), effect.isVisible(), effect.showIcon());
        AlchemyPlatform.copyEffectCures(effect, copy);
        return copy;
    }

    static ItemStack purify(ItemStack input, ResourceLocation effect) {
        if (effect == null || input.getCount() != 1 || !(input.is(Items.POTION) || input.is(Items.SPLASH_POTION)
                || input.is(Items.LINGERING_POTION))) return ItemStack.EMPTY;
        var history = PotionContents.alchemyData(input);
        if (history.contains(PURIFIED_EFFECT)) return ItemStack.EMPTY;
        var contents = PotionContents.read(input);
        var remaining = new ArrayList<MobEffectInstance>();
        contents.getAllEffects().forEach(remaining::add);
        if (!remaining.removeIf(instance -> effect.equals(PotionContents.effectId(instance))))
            return ItemStack.EMPTY;
        remaining.sort(Comparator.comparing(PotionContents::effectId));
        var points = history.getCompound(EssenceColor.POINTS);
        var color = EssenceColor.blend(remaining, points).or(contents::customColor);
        ItemStack output = input.copy();
        (remaining.isEmpty() ? new PotionContents(Potions.MUNDANE)
                : new PotionContents(Optional.empty(), color, remaining)).write(output);
        if (remaining.isEmpty()) output.removeTagKey(PotionContents.BREWED_NAME);
        else PotionNames.update(output, points);
        history.putString(PURIFIED_EFFECT, effect.toString());
        PotionContents.setAlchemyData(output, history);
        return output;
    }
}
