package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import java.util.ArrayList;
import java.util.List;

/** Inventory actions include fixed station tools and arbitrary data-defined ingredients. */
public record BrewingAction(String id, Kind kind) {
    public enum Kind { WATER_BUCKET, WATER_BOTTLE, INGREDIENT, SPOON, BOTTLE, IGNITE, EXTRACT }
    public static final BrewingAction WATER_BUCKET = new BrewingAction("water_bucket", Kind.WATER_BUCKET);
    public static final BrewingAction WATER_BOTTLE = new BrewingAction("water_bottle", Kind.WATER_BOTTLE);
    public static final BrewingAction SPOON = new BrewingAction("spoon", Kind.SPOON);
    public static final BrewingAction BOTTLE = new BrewingAction("bottle", Kind.BOTTLE);
    public static final BrewingAction IGNITE = new BrewingAction("ignite", Kind.IGNITE);
    private static final List<BrewingAction> WATER_ACTIONS = List.of(WATER_BUCKET, WATER_BOTTLE);
    private static final List<BrewingAction> TOOL_ACTIONS = List.of(SPOON, BOTTLE, IGNITE);

    public static BrewingAction ingredient(String item) { return new BrewingAction(item, Kind.INGREDIENT); }
    public static BrewingAction extract(ResourceLocation effect) { return new BrewingAction(effect.toString(), Kind.EXTRACT); }
    public boolean isIngredient() { return kind == Kind.INGREDIENT; }
    public boolean isExtract() { return kind == Kind.EXTRACT; }
    public ResourceLocation extractEffect() { return ResourceLocation.parse(id); }

    public static List<BrewingAction> available(List<String> ingredients) {
        List<BrewingAction> actions = new ArrayList<>(WATER_ACTIONS);
        for (String id : ingredients) {
            BrewingAction action = ingredient(id);
            if (!action.icon().isEmpty()) actions.add(action);
        }
        actions.addAll(TOOL_ACTIONS);
        return List.copyOf(actions);
    }

    public static BrewingAction fromId(String id) {
        for (BrewingAction action : List.of(WATER_BUCKET, WATER_BOTTLE, SPOON, BOTTLE, IGNITE)) {
            if (action.id.equals(id)) return action;
        }
        ItemStack stack = AlchemyDefinitions.item(id);
        return (EssenceDefinitions.canBrew(stack) || AlchemyDefinitions.ingredient(stack) != null) ? ingredient(id) : null;
    }

    static BrewingAction forStack(ItemStack stack, boolean legacy) {
        for (BrewingAction action : WATER_ACTIONS) {
            if (action.matches(stack)) return action;
        }
        if (legacy ? AlchemyDefinitions.ingredient(stack) != null : EssenceDefinitions.canBrew(stack)) {
            return ingredient(AlchemyDefinitions.id(stack.getItem()));
        }
        for (BrewingAction action : TOOL_ACTIONS) {
            if (action.matches(stack)) return action;
        }
        return null;
    }

    public ItemStack icon() {
        return switch (kind) {
            case WATER_BUCKET -> new ItemStack(Items.WATER_BUCKET);
            case WATER_BOTTLE -> PotionContents.createItemStack(Items.POTION, Potions.WATER);
            case INGREDIENT -> AlchemyDefinitions.item(id);
            case SPOON -> new ItemStack(ImmersiveAlchemy.SPOON.get());
            case BOTTLE -> new ItemStack(Items.GLASS_BOTTLE);
            case IGNITE -> new ItemStack(Items.FLINT_AND_STEEL);
            case EXTRACT -> EssenceExtract.create(extractEffect());
        };
    }

    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && switch (kind) {
            case WATER_BUCKET -> stack.is(Items.WATER_BUCKET);
            case WATER_BOTTLE -> stack.is(Items.POTION) && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
            case INGREDIENT -> AlchemyDefinitions.id(stack.getItem()).equals(id);
            case SPOON -> stack.is(ImmersiveAlchemy.SPOON.get());
            case BOTTLE -> stack.is(Items.GLASS_BOTTLE);
            case IGNITE -> stack.is(Items.FLINT_AND_STEEL);
            case EXTRACT -> extractEffect().equals(EssenceExtract.effect(stack));
        };
    }

    public int count(Inventory inventory) {
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (matches(stack)) count += stack.getCount();
        }
        return count;
    }

    public ItemStack find(Inventory inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (matches(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }
}
