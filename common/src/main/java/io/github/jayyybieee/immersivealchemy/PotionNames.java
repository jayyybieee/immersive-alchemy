package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.ArrayList;
import java.util.Comparator;

final class PotionNames {
    private record NamedEffect(String id, int points, Component name) {}

    private PotionNames() {}

    static void update(ItemStack stack, CompoundTag points) {
        if (points.isEmpty()) return;
        var contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        if (contents.potion().isPresent()) return;

        var effects = new ArrayList<NamedEffect>();
        for (var effect : contents.customEffects()) {
            effect.getEffect().unwrapKey().ifPresent(key -> {
                String id = key.location().toString();
                int weight = points.getInt(id);
                if (weight >= 1 && weight <= 6) {
                    effects.add(new NamedEffect(id, weight, effect.getEffect().value().getDisplayName()));
                }
            });
        }
        effects.sort(Comparator.comparingInt(NamedEffect::points).reversed().thenComparing(NamedEffect::id));
        String form = stack.is(Items.SPLASH_POTION) ? "splash"
                : stack.is(Items.LINGERING_POTION) ? "lingering" : "drinkable";
        String key = "item.immersive_alchemy.essence_potion." + form;
        Component name;
        if (effects.isEmpty()) {
            name = Component.translatable(key + ".mixture");
        } else {
            var primary = effects.getFirst();
            if (effects.size() > 1 && effects.get(1).points() * 5 >= primary.points() * 3) {
                name = Component.translatable(key + ".pair", primary.name(), effects.get(1).name());
            } else {
                name = Component.translatable(key + ".single", primary.name());
            }
        }
        stack.set(DataComponents.ITEM_NAME, name);
    }
}
