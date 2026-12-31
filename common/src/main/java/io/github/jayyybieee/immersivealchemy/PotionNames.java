package io.github.jayyybieee.immersivealchemy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;

final class PotionNames {
    private record NamedEffect(String id, int points, Component name) {}

    private PotionNames() {}

    static void update(ItemStack stack, CompoundTag points) {
        if (points.isEmpty()) return;
        var contents = PotionContents.read(stack);
        if (contents.potion().isPresent()) return;

        var effects = new ArrayList<NamedEffect>();
        for (var effect : contents.customEffects()) {
            var id = PotionContents.effectId(effect);
            if (id == null) continue;
            int weight = points.getInt(id.toString());
            if (weight >= 1 && weight <= 15) {
                effects.add(new NamedEffect(id.toString(), weight, effect.getEffect().getDisplayName()));
            }
        }
        effects.sort(Comparator.comparingInt(NamedEffect::points).reversed().thenComparing(NamedEffect::id));
        String form = stack.is(Items.SPLASH_POTION) ? "splash"
                : stack.is(Items.LINGERING_POTION) ? "lingering" : "drinkable";
        String key = "item.immersive_alchemy.essence_potion." + form;
        Component name;
        if (effects.isEmpty()) {
            name = Component.translatable(key + ".mixture");
        } else {
            var primary = effects.get(0);
            if (effects.size() > 1 && effects.get(1).points() * 5 >= primary.points() * 3) {
                name = Component.translatable(key + ".pair", primary.name(), effects.get(1).name());
            } else {
                name = Component.translatable(key + ".single", primary.name());
            }
        }
        PotionContents.setBrewedName(stack, name);
    }
}
