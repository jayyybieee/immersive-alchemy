package io.github.jayyybieee.immersivealchemy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class AlchemyChecks {
    static void run() {
        var binding = Map.of("binding", 1);
        var vitality = Map.of("vitality", 2);
        var agility = Map.of("agility", 2);
        var formulas = List.of(
                new AlchemyDefinitions.Formula("minecraft:healing", Map.of("binding", 1, "vitality", 2), 0xe64e73, 0),
                new AlchemyDefinitions.Formula("minecraft:swiftness", Map.of("binding", 1, "agility", 2), 0x7cafc6, 0),
                new AlchemyDefinitions.Formula("minecraft:strong_swiftness", Map.of("agility", 4), 0x57a9d1, 0));
        if (!AlchemyDefinitions.resolve(binding, vitality, formulas).equals(AlchemyDefinitions.HEALING))
            throw new AssertionError("Healing must still use the original attribute combination");
        if (!AlchemyDefinitions.resolve(vitality, binding, formulas).equals(AlchemyDefinitions.HEALING))
            throw new AssertionError("Ingredient order must not change the combined traits");
        if (!AlchemyDefinitions.resolve(binding, agility, formulas).potion().equals("minecraft:swiftness"))
            throw new AssertionError("Different attributes should choose another potion");
        if (!AlchemyDefinitions.resolve(agility, agility, formulas).potion().equals("minecraft:strong_swiftness"))
            throw new AssertionError("Matching traits from both ingredients must add together");
        if (!AlchemyDefinitions.resolve(vitality, agility, formulas).equals(AlchemyDefinitions.FAILED))
            throw new AssertionError("Missing required traits must produce an undiscovered failed mixture");
        var elemental = List.of(
                new AlchemyDefinitions.Formula("minecraft:healing", Map.of("earth", 1, "life", 2), 0xe64e73, 0),
                new AlchemyDefinitions.Formula("minecraft:water_breathing", Map.of("earth", 1, "air", 1, "water", 2), 0x3f85a9, 0));
        if (!AlchemyDefinitions.resolve(Map.of("earth", 1), Map.of("life", 2), elemental).equals(AlchemyDefinitions.HEALING))
            throw new AssertionError("Elemental profiles must still resolve the original healing recipe");
        if (!AlchemyDefinitions.resolve(Map.of("earth", 1), Map.of("water", 2, "air", 1, "death", 1), elemental)
                .potion().equals("minecraft:water_breathing"))
            throw new AssertionError("Multi-element profiles must resolve their matching formula");
        checkStarterRecipes();
        EssenceChecks.run();
    }

    private static void checkStarterRecipes() {
        try (var stream = AlchemyChecks.class.getResourceAsStream("/data/immersive_alchemy/immersive_alchemy/alchemy/defaults.json");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject ingredients = root.getAsJsonObject("ingredients");
            var formulas = root.getAsJsonObject("formulas").entrySet().stream().map(entry -> {
                JsonObject formula = entry.getValue().getAsJsonObject();
                return new AlchemyDefinitions.Formula(formula.get("potion").getAsString(),
                        AlchemyDefinitions.attributes(formula.getAsJsonObject("requires")),
                        Integer.parseInt(formula.get("color").getAsString().substring(1), 16),
                        formula.has("priority") ? formula.get("priority").getAsInt() : 0);
            }).toList();
            var expected = Map.ofEntries(
                    Map.entry("glistering_melon_slice", "minecraft:healing"),
                    Map.entry("sugar", "minecraft:swiftness"),
                    Map.entry("blaze_powder", "minecraft:strength"),
                    Map.entry("magma_cream", "minecraft:fire_resistance"),
                    Map.entry("ghast_tear", "minecraft:regeneration"),
                    Map.entry("golden_carrot", "minecraft:night_vision"),
                    Map.entry("spider_eye", "minecraft:poison"),
                    Map.entry("rabbit_foot", "minecraft:leaping"),
                    Map.entry("pufferfish", "minecraft:water_breathing"),
                    Map.entry("ink_sac", "minecraft:invisibility"),
                    Map.entry("fermented_spider_eye", "immersive_alchemy:blindness"),
                    Map.entry("snowball", "minecraft:slowness"),
                    Map.entry("ice", "immersive_alchemy:frostbite"),
                    Map.entry("iron_nugget", "immersive_alchemy:resistance"),
                    Map.entry("iron_ingot", "immersive_alchemy:toughness"),
                    Map.entry("echo_shard", "immersive_alchemy:spectral_sight"),
                    Map.entry("phantom_membrane", "immersive_alchemy:levitation"),
                    Map.entry("amethyst_shard", "immersive_alchemy:arcane_power"),
                    Map.entry("chorus_fruit", "immersive_alchemy:chaos"));
            expected.forEach((item, potion) -> checkRecipe(ingredients, formulas, "nether_wart", item, potion));
            checkRecipe(ingredients, formulas, "amethyst_shard", "glistering_melon_slice", "minecraft:strong_healing");
            checkRecipe(ingredients, formulas, "amethyst_shard", "blaze_powder", "minecraft:strong_strength");
            checkRecipe(ingredients, formulas, "amethyst_shard", "sugar", "minecraft:strong_swiftness");
            checkRecipe(ingredients, formulas, "amethyst_shard", "ghast_tear", "minecraft:strong_regeneration");
            checkRecipe(ingredients, formulas, "amethyst_shard", "rabbit_foot", "minecraft:strong_leaping");
            checkRecipe(ingredients, formulas, "golden_apple", "ghast_tear", "minecraft:strong_regeneration");
            checkRecipe(ingredients, formulas, "sugar", "sugar", "minecraft:strong_swiftness");
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not read starter alchemy definitions", exception);
        }
    }

    private static void checkRecipe(JsonObject ingredients, List<AlchemyDefinitions.Formula> formulas,
                                    String first, String second, String expected) {
        var a = AlchemyDefinitions.attributes(ingredients.getAsJsonObject("minecraft:" + first).getAsJsonObject("elements"));
        var b = AlchemyDefinitions.attributes(ingredients.getAsJsonObject("minecraft:" + second).getAsJsonObject("elements"));
        if (!AlchemyDefinitions.resolve(a, b, formulas).potion().equals(expected)
                || !AlchemyDefinitions.resolve(b, a, formulas).potion().equals(expected))
            throw new AssertionError(first + " and " + second + " should produce " + expected);
    }
}
