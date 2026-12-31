package io.github.jayyybieee.immersivealchemy;

import net.minecraft.nbt.CompoundTag;

public final class GrimoireChecks {
    public static void run() {
        CompoundTag firstPlayer = new CompoundTag();
        CompoundTag secondPlayer = new CompoundTag();
        if (!GrimoireDiscoveries.read(firstPlayer).isEmpty())
            throw new AssertionError("New player already knows a recipe");
        if (!GrimoireDiscoveries.record(firstPlayer, GrimoireDiscoveries.LEGACY_HEALING))
            throw new AssertionError("First potion should become a discovery");
        if (GrimoireDiscoveries.record(firstPlayer, GrimoireDiscoveries.LEGACY_HEALING))
            throw new AssertionError("Repeated potion should not create another entry");
        if (!GrimoireDiscoveries.read(secondPlayer).isEmpty())
            throw new AssertionError("Discoveries leaked to another player");
        if (!GrimoireDiscoveries.read(firstPlayer.copy()).equals(java.util.List.of(GrimoireDiscoveries.LEGACY_HEALING)))
            throw new AssertionError("Discovery did not survive copying saved player data");
        GrimoireDiscoveries.reset(firstPlayer);
        if (!GrimoireDiscoveries.read(firstPlayer).isEmpty() || !GrimoireDiscoveries.record(firstPlayer, GrimoireDiscoveries.LEGACY_HEALING))
            throw new AssertionError("Reset must permit rediscovery");
        CompoundTag old = new CompoundTag();
        CompoundTag persisted = new CompoundTag();
        CompoundTag oldJournal = new CompoundTag();
        oldJournal.putBoolean(GrimoireDiscoveries.HEALING, true);
        persisted.put("ImmersiveAlchemyGrimoire", oldJournal);
        old.put(GrimoireDiscoveries.PERSISTED_NBT_TAG, persisted);
        if (!GrimoireDiscoveries.read(old).equals(java.util.List.of(GrimoireDiscoveries.LEGACY_HEALING)))
            throw new AssertionError("Legacy discoveries must still load");

        var alternate = new GrimoireDiscoveries.Discovery("minecraft:swiftness", 0x7cafc6,
                java.util.List.of("minecraft:sugar", "minecraft:red_mushroom"));
        if (!GrimoireDiscoveries.record(firstPlayer, alternate) || !GrimoireDiscoveries.read(firstPlayer.copy()).contains(alternate))
            throw new AssertionError("The actual ingredients and color of a new recipe must be recorded");
        var speed = new GrimoireDiscoveries.Effect("minecraft:speed", 0, 1800);
        var poison = new GrimoireDiscoveries.Effect("minecraft:poison", 1, 400);
        var combination = java.util.List.of("immersive_alchemy:spider_eye_paste", "minecraft:sugar", "minecraft:sugar");
        var brew = new GrimoireDiscoveries.Discovery("immersive_alchemy:essence_brew", 0x123456,
                combination, java.util.List.of(poison, speed), "");
        var purified = new GrimoireDiscoveries.Discovery(brew.potion(), brew.color(), combination,
                java.util.List.of(speed), poison.id());
        if (!GrimoireDiscoveries.record(firstPlayer, brew) || GrimoireDiscoveries.record(firstPlayer, brew)
                || !GrimoireDiscoveries.record(firstPlayer, purified)
                || !GrimoireDiscoveries.read(firstPlayer.copy()).containsAll(java.util.List.of(brew, purified)))
            throw new AssertionError("Multi-effect recipes and purified variants must persist independently with exact quantities and effects");
        var reordered = new GrimoireDiscoveries.Discovery(brew.potion(), brew.color(), java.util.List.of(combination.get(2), combination.get(1), combination.get(0)),
                java.util.List.of(speed, poison), "");
        if (GrimoireDiscoveries.record(firstPlayer, reordered))
            throw new AssertionError("Ingredient and effect order must not create duplicate recipes");
        var notes = new GrimoireDiscoveries.RecipeNotes("Swift antidote", true);
        if (!GrimoireDiscoveries.editNotes(firstPlayer, purified.key(), notes)
                || GrimoireDiscoveries.editNotes(secondPlayer, purified.key(), notes)
                || !GrimoireDiscoveries.read(firstPlayer.copy()).contains(new GrimoireDiscoveries.Discovery(
                        purified.potion(), purified.color(), purified.ingredients(), purified.effects(), purified.purified(), notes)))
            throw new AssertionError("Recipe notes must persist without changing another player's recipes");
        var ingredient = new AlchemyDefinitions.Ingredient(java.util.Map.of("life", 2, "water", 1), 0xe6b954);
        String sample = "minecraft:golden_apple";
        if (!GrimoireDiscoveries.recordIngredient(firstPlayer, sample, ingredient)
                || GrimoireDiscoveries.recordIngredient(firstPlayer, sample, ingredient))
            throw new AssertionError("Only new or changed research should be recorded");
        var expected = new GrimoireDiscoveries.IngredientDiscovery(sample, java.util.List.of(
                new GrimoireDiscoveries.Element("life", 2), new GrimoireDiscoveries.Element("water", 1)));
        if (!GrimoireDiscoveries.ingredients(firstPlayer.copy()).equals(java.util.List.of(expected))
                || !GrimoireDiscoveries.ingredients(secondPlayer).isEmpty())
            throw new AssertionError("Element research must persist only for the researching player");
        GrimoireDiscoveries.reset(firstPlayer);
        if (!GrimoireDiscoveries.ingredients(firstPlayer).isEmpty())
            throw new AssertionError("Reset must clear ingredient research");
        var primary = new EssenceDefinitions.Essence(new net.minecraft.resources.ResourceLocation("minecraft:speed"), 1);
        var secondary = new EssenceDefinitions.Essence(new net.minecraft.resources.ResourceLocation("minecraft:poison"), 2);
        var profile = new EssenceDefinitions.Profile(java.util.List.of(primary, secondary), 0);
        var discovery = GrimoireDiscoveries.essenceDiscovery(sample, profile);
        if (!GrimoireDiscoveries.recordEssences(firstPlayer, discovery)
                || GrimoireDiscoveries.recordEssences(firstPlayer, discovery)
                || !GrimoireDiscoveries.ingredients(firstPlayer.copy()).equals(java.util.List.of(discovery)))
            throw new AssertionError("Essence research must persist the complete profile");
        var singleEffect = new EssenceDefinitions.Profile(java.util.List.of(primary), 0);
        String requested = secondary.effect().toString();
        if (!IngredientResearch.selectEssence(discovery, primary.effect(), false, requested).equals(primary.effect())
                || !IngredientResearch.selectEssence(discovery, primary.effect(), true, "").equals(primary.effect())
                || !IngredientResearch.selectEssence(discovery, primary.effect(), true, requested).equals(secondary.effect())
                || !IngredientResearch.selectEssence(GrimoireDiscoveries.essenceDiscovery(sample, singleEffect),
                primary.effect(), true, requested).equals(primary.effect()))
            throw new AssertionError("Extraction must select only an essence from the researched batch");
        AlchemyChecks.run();
    }
}
