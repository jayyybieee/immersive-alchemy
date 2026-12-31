package io.github.jayyybieee.immersivealchemy;

import com.google.gson.JsonParser;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class EssenceChecks {
    private static void checkChaosOutcomes() {
        var outcomes = List.of(MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST, MobEffects.REGENERATION,
                MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.POISON);
        var allEffects = outcomes.stream().map(effect -> new MobEffectInstance(effect, 400)).toList();
        var explicit = new PotionContents(Optional.of(Potions.SWIFTNESS), Optional.empty(), allEffects.subList(1, 5));
        if (!ChaosEffect.eligibleOutcomes(explicit.getAllEffects()).equals(List.of(MobEffects.POISON))
                || !ChaosEffect.eligibleOutcomes(allEffects).equals(outcomes)
                || !ChaosEffect.eligibleOutcomes(List.of()).equals(outcomes)) {
            throw new AssertionError("Chaos must exclude explicit potion effects and fall back to the full pool");
        }
    }

    static void run() {
        checkDefinitionParsing();
        var rules = new HashMap<ResourceLocation, EssenceDefinitions.EffectRule>();
        var profiles = new HashMap<String, EssenceDefinitions.Profile>();
        try (var stream = EssenceChecks.class.getResourceAsStream("/data/immersive_alchemy/immersive_alchemy/essences/defaults.json");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var root = JsonParser.parseReader(reader).getAsJsonObject();
            root.getAsJsonObject("effects").entrySet().forEach(entry -> rules.put(ResourceLocation.parse(entry.getKey()),
                    EssenceDefinitions.readRule(entry.getValue().getAsJsonObject())));
            root.getAsJsonObject("ingredients").entrySet().forEach(entry -> profiles.put(entry.getKey(),
                    EssenceDefinitions.readProfile(entry.getValue().getAsJsonObject())));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        if (profiles.size() != 44 || rules.size() != 38) throw new AssertionError("Incomplete starter essence pool");
        try (var stream = EssenceChecks.class.getResourceAsStream("/data/immersive_alchemy/immersive_alchemy/essences/tag_compatibility.json");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var tags = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("ingredients");
            profiles.put("minecraft:sweet_berries", EssenceDefinitions.readProfile(tags.getAsJsonObject("#c:foods/berry")));
            profiles.put("minecraft:cod", EssenceDefinitions.readProfile(tags.getAsJsonObject("#c:foods/raw_fish")));
            profiles.put("minecraft:salmon", profiles.get("minecraft:cod"));
            profiles.put("minecraft:brown_mushroom", EssenceDefinitions.readProfile(tags.getAsJsonObject("#c:mushrooms")));
            profiles.put("minecraft:beetroot", EssenceDefinitions.readProfile(tags.getAsJsonObject("#c:crops/beetroot")));
            profiles.put("minecraft:carrot", EssenceDefinitions.readProfile(tags.getAsJsonObject("#c:crops/carrot")));
            profiles.put("minecraft:cocoa_beans", EssenceDefinitions.readProfile(tags.getAsJsonObject("#c:crops/cocoa_bean")));
            profiles.put("minecraft:sugar_cane", EssenceDefinitions.readProfile(tags.getAsJsonObject("#c:crops/sugar_cane")));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        var pool = new ArrayList<>(profiles.values());
        int count = 0;
        for (int i = 0; i < pool.size(); i++) {
            check(List.of(pool.get(i)), rules); count++;
            for (int j = i; j < pool.size(); j++) {
                check(List.of(pool.get(i), pool.get(j)), rules); count++;
                for (int k = j; k < pool.size(); k++) {
                    check(List.of(pool.get(i), pool.get(j), pool.get(k)), rules); count++;
                }
            }
        }
        if (count != 26234) throw new AssertionError("Wrong batch count: " + count);
        validateCurves(rules);
        validateInvalidProfiles(rules);
        var sugar = profiles.get("minecraft:sugar");
        var melon = profiles.get("minecraft:glistering_melon_slice");
        var carrot = profiles.get("minecraft:golden_carrot");
        var berries = profiles.get("minecraft:glow_berries");
        expect(EssenceDefinitions.resolveProfiles(List.of(sugar), rules), "minecraft:speed", 4, 0, 3600);
        expect(EssenceDefinitions.resolveProfiles(List.of(sugar, sugar, sugar), rules), "minecraft:speed", 12, 1, 5400);
        var mixed = EssenceDefinitions.resolveProfiles(List.of(melon, carrot, berries), rules);
        expect(mixed, "minecraft:instant_health", 4, 0, 1);
        expect(mixed, "minecraft:regeneration", 4, 0, 900);
        expect(mixed, "minecraft:night_vision", 6, 0, 4500);
        expect(mixed, "minecraft:absorption", 2, 0, 600);
        var concentrated = EssenceDefinitions.resolveProfiles(List.of(melon, melon, melon), rules);
        expect(concentrated, "minecraft:instant_health", 12, 2, 1);
        expect(concentrated, "minecraft:regeneration", 6, 1, 450);
        var chaos = profiles.get("minecraft:chorus_fruit");
        expect(EssenceDefinitions.resolveProfiles(List.of(chaos, chaos, chaos), rules), "immersive_alchemy:chaos", 12, 1, 1);
        var six = EssenceDefinitions.resolveProfiles(List.of(profiles.get("minecraft:pufferfish"), profiles.get("minecraft:rabbit_foot"), profiles.get("minecraft:blaze_powder")), rules);
        if (six.size() != 6) throw new AssertionError("Six distinct essences must survive resolution");
        var armor = EssenceDefinitions.resolveProfiles(List.of(profiles.get("minecraft:ghast_tear"), profiles.get("minecraft:turtle_scute"), profiles.get("minecraft:iron_ingot")), rules);
        expect(armor, "minecraft:regeneration", 5, 0, 990);
        expect(armor, "minecraft:resistance", 8, 1, 1350);
        expect(armor, "minecraft:slowness", 6, 1, 900);
        expect(armor, "immersive_alchemy:toughness", 4, 0, 1800);
        var fire = EssenceDefinitions.resolveProfiles(List.of(profiles.get("minecraft:blaze_powder"), profiles.get("minecraft:magma_cream"), profiles.get("minecraft:amethyst_shard")), rules);
        expect(fire, "minecraft:strength", 4, 0, 3600);
        expect(fire, "minecraft:fire_resistance", 6, 0, 4500);
        expect(fire, "immersive_alchemy:arcane_power", 3, 0, 900);
        var water = EssenceDefinitions.resolveProfiles(List.of(profiles.get("minecraft:pufferfish"), profiles.get("minecraft:tropical_fish"), profiles.get("minecraft:nautilus_shell")), rules);
        expect(water, "minecraft:water_breathing", 9, 0, 5832);
        expect(water, "minecraft:poison", 2, 0, 450);
        expect(water, "minecraft:dolphins_grace", 5, 0, 672);
        var echo = profiles.get("minecraft:echo_shard");
        var sight = EssenceDefinitions.resolveProfiles(List.of(echo, profiles.get("minecraft:glow_ink_sac"), carrot), rules);
        expect(sight, "immersive_alchemy:spectral_sight", 5, 0, 1320);
        expect(sight, "minecraft:darkness", 3, 0, 300);
        expect(sight, "minecraft:glowing", 3, 0, 450);
        expect(sight, "minecraft:night_vision", 6, 0, 4500);
        expect(sight, "minecraft:absorption", 2, 0, 600);
        expect(EssenceDefinitions.resolveProfiles(List.of(echo, echo, echo), rules), "immersive_alchemy:spectral_sight", 15, 1, 2160);
        var chaotic = EssenceDefinitions.resolveProfiles(List.of(chaos, profiles.get("minecraft:amethyst_shard"), profiles.get("minecraft:fermented_spider_eye")), rules);
        expect(chaotic, "immersive_alchemy:chaos", 4, 0, 1);
        expect(chaotic, "immersive_alchemy:arcane_power", 3, 0, 900);
        expect(chaotic, "minecraft:instant_damage", 4, 0, 1);
        expect(chaotic, "minecraft:weakness", 2, 0, 900);
        checkPotionProcessing();
        checkChaosOutcomes();
        checkPotionNames();
        checkTagCompatibility();
        checkRefinement();
        checkWeightedColor();
        var changedRules = new HashMap<>(rules);
        var speed = ResourceLocation.parse("minecraft:speed");
        changedRules.put(speed, new EssenceDefinitions.EffectRule(EssenceDefinitions.Category.MULTI, 1800, 2));
        var original = EssenceDefinitions.resolveProfiles(List.of(sugar), rules);
        expect(EssenceDefinitions.extendProfiles(List.of(sugar, sugar), rules, original), "minecraft:speed", 8, 1, 2700);
        var oldSugarBatch = List.of(new EssenceDefinitions.ResolvedEffect(speed, 2, 0, 3600));
        rejected(() -> EssenceDefinitions.extendProfiles(List.of(sugar, sugar), rules, oldSugarBatch));
        rejected(() -> EssenceDefinitions.extendProfiles(List.of(sugar, sugar), changedRules, original));
        rejected(() -> EssenceDefinitions.extendProfiles(List.of(berries, sugar), rules, original));
        System.out.println("Essence checks passed for " + count + " unordered ingredient combinations");
    }

    private static void checkDefinitionParsing() {
        try {
            var valid = EssenceDefinitions.readDefinition(new java.io.StringReader("{\"ingredients\":{}}"));
            if (!valid.has("ingredients")) throw new AssertionError("Valid essence definition not read");
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        for (String invalid : List.of("", "null", "[]", "{\"ingredients\":", "{\"ingredients\":{}} {}",
                "{\"ingredients\":{},}")) {
            try {
                EssenceDefinitions.readDefinition(new java.io.StringReader(invalid));
            } catch (java.io.IOException | RuntimeException expected) {
                continue;
            }
            throw new AssertionError("Malformed essence definition accepted: " + invalid);
        }
    }

    private static void checkTagCompatibility() {
        var id = ResourceLocation.parse("test:compatibility");
        var registry = BuiltInRegistries.ITEM;
        var berry = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("c:foods/berry"));
        var fish = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("c:foods/raw_fish"));
        var mushroom = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("c:mushrooms"));
        var feather = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("c:feathers"));
        var carrot = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("c:crops/carrot"));
        var quartz = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("c:gems/quartz"));
        var alternate = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("test:alternate"));
        var excluded = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("immersive_alchemy:essence_excluded"));
        registry.bindTags(Map.of(
                berry, List.of(Items.SWEET_BERRIES.builtInRegistryHolder(), Items.GLOW_BERRIES.builtInRegistryHolder()),
                fish, List.of(Items.COD.builtInRegistryHolder(), Items.SALMON.builtInRegistryHolder(), Items.PUFFERFISH.builtInRegistryHolder()),
                mushroom, List.of(Items.BROWN_MUSHROOM.builtInRegistryHolder()),
                feather, List.of(Items.FEATHER.builtInRegistryHolder()),
                carrot, List.of(Items.CARROT.builtInRegistryHolder(), Items.SWEET_BERRIES.builtInRegistryHolder(), Items.REDSTONE.builtInRegistryHolder()),
                quartz, List.of(Items.QUARTZ.builtInRegistryHolder(), Items.PRISMARINE_CRYSTALS.builtInRegistryHolder()),
                alternate, List.of(Items.SWEET_BERRIES.builtInRegistryHolder()),
                excluded, List.of(Items.REDSTONE.builtInRegistryHolder(), Items.PUFFERFISH.builtInRegistryHolder())));
        checkPackReload();
        try (var stream = EssenceChecks.class.getResourceAsStream("/data/immersive_alchemy/immersive_alchemy/essences/tag_compatibility.json");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var tags = JsonParser.parseReader(reader).getAsJsonObject();
            var fixture = JsonParser.parseString("""
                    {"effects": {
                      "minecraft:night_vision": {"category":"single","duration":3600,"max_level":1},
                      "minecraft:water_breathing": {"category":"single","duration":3600,"max_level":1},
                      "minecraft:nausea": {"category":"single","duration":300,"max_level":1},
                      "minecraft:poison": {"category":"multi","duration":900,"max_level":2},
                      "minecraft:regeneration": {"category":"multi","duration":900,"max_level":2},
                      "minecraft:speed": {"category":"multi","duration":3600,"max_level":2},
                      "minecraft:haste": {"category":"multi","duration":1800,"max_level":2},
                      "minecraft:instant_health": {"category":"instant","duration":1,"max_level":3},
                      "minecraft:slow_falling": {"category":"single","duration":1800,"max_level":1},
                      "minecraft:conduit_power": {"category":"single","duration":1200,"max_level":1}
                    }, "ingredients": {
                      "minecraft:pufferfish": {"essences":[{"effect":"minecraft:poison","points":2}],"color":"#123456"},
                      "minecraft:quartz": {"essences":[{"effect":"minecraft:haste","points":3}],"color":"#E9DDD1"},
                      "minecraft:kelp": {"essences":[{"effect":"minecraft:conduit_power","points":1}],"color":"#123456"}
                    }}
                    """);
            new EssenceDefinitions().apply(Map.of(id, fixture, ResourceLocation.parse("test:tags"), tags),
                    net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE, net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
            for (var item : List.of(Items.SWEET_BERRIES, Items.COD, Items.SALMON, Items.BROWN_MUSHROOM, Items.FEATHER)) {
                var stack = new ItemStack(item);
                if (!EssenceDefinitions.canBrew(stack) || EssenceDefinitions.rawProfile(stack) == null)
                    throw new AssertionError("Tagged natural ingredient is unavailable: " + item);
            }
            expect(EssenceDefinitions.resolve(List.of(new ItemStack(Items.SWEET_BERRIES), new ItemStack(Items.COD), new ItemStack(Items.BROWN_MUSHROOM))),
                    "minecraft:night_vision", 2, 0, 1800);
            expect(EssenceDefinitions.resolve(List.of(new ItemStack(Items.CARROT))), "minecraft:night_vision", 1, 0, 900);
            expect(EssenceDefinitions.resolve(List.of(new ItemStack(Items.PRISMARINE_CRYSTALS))), "minecraft:haste", 1, 0, 450);
            expect(EssenceDefinitions.resolve(List.of(new ItemStack(Items.QUARTZ))), "minecraft:haste", 3, 0, 1350);
            expect(EssenceDefinitions.resolve(List.of(new ItemStack(Items.KELP))), "minecraft:conduit_power", 1, 0, 300);
            if (EssenceDefinitions.profile(new ItemStack(Items.REDSTONE)) != null || EssenceDefinitions.profile(new ItemStack(Items.DIAMOND_SWORD)) != null
                    || !EssenceDefinitions.canBrew(new ItemStack(Items.PUFFERFISH)) || EssenceDefinitions.canBrew(new ItemStack(Items.PAPER)))
                throw new AssertionError("Tag fallback bypassed exclusion or exact ingredient profile");
            ItemStack raw = new ItemStack(Items.PUFFERFISH);
            List<String> expectedIds = registry.stream().filter(item -> EssenceDefinitions.canBrew(new ItemStack(item)))
                    .map(AlchemyDefinitions::id).sorted().toList();
            var actions = BrewingAction.available(EssenceDefinitions.brewingIds());
            var rawAction = BrewingAction.ingredient("minecraft:pufferfish");
            if (!EssenceDefinitions.ingredientIds().equals(expectedIds) || !actions.contains(rawAction)
                    || !rawAction.equals(BrewingAction.fromId(rawAction.id()))
                    || !rawAction.equals(BrewingAction.forStack(raw, false))
                    || BrewingAction.forStack(new ItemStack(Items.WATER_BUCKET), false) != BrewingAction.WATER_BUCKET)
                throw new AssertionError("Catalog, held-item and network actions must agree on eligible ingredients");
            expect(EssenceDefinitions.resolve(List.of(raw, raw)), "minecraft:poison", 4, 0, 900);
            var invalid = fixture.deepCopy().getAsJsonObject();
            invalid.getAsJsonObject("effects").add("test:missing_effect", invalid.getAsJsonObject("effects").get("minecraft:conduit_power"));
            rejected(() -> new EssenceDefinitions().apply(Map.of(id, invalid),
                    net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE, net.minecraft.util.profiling.InactiveProfiler.INSTANCE));
            expect(EssenceDefinitions.resolve(List.of(new ItemStack(Items.KELP))), "minecraft:conduit_power", 1, 0, 300);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void checkPackReload() {
        try {
            var root = java.nio.file.Files.createTempDirectory("alchemy-essence-packs");
            root.toFile().deleteOnExit();
            packFile(root, "low", "z.json", """
                    {"effects":{"minecraft:speed":{"category":"multi","duration":3600,"max_level":2}},
                    "ingredients":{
                        "#c:foods/berry":{"essences":[{"effect":"minecraft:speed","points":2}],"color":"#123456"},
                        "#test:alternate":{"essences":[{"effect":"minecraft:speed","points":1}],"color":"#234567"}}}
                    """);
            packFile(root, "low", "a.json", """
                    {"ingredients":{"#test:alternate":{"essences":[{"effect":"minecraft:speed","points":2}],"color":"#123456"}}}
                    """);
            var high = packFile(root, "high", "a.json", """
                    {"effects":{"minecraft:speed":{"category":"multi","duration":1800,"max_level":2}},
                    "ingredients":{"#c:foods/berry":{"essences":[{"effect":"minecraft:speed","points":2}],"color":"#123456"}}}
                    """);
            var listener = new EssenceDefinitions();
            var profiler = net.minecraft.util.profiling.InactiveProfiler.INSTANCE;
            var berry = new ItemStack(Items.SWEET_BERRIES);
            var effect = "minecraft:speed";
            try (var manager = packManager(root, "low")) {
                listener.apply(listener.prepare(manager, profiler), manager, profiler);
                expect(EssenceDefinitions.resolve(List.of(berry)), effect, 1, 0, 900);
            }
            try (var manager = packManager(root, "low", "high")) {
                listener.apply(listener.prepare(manager, profiler), manager, profiler);
                expect(EssenceDefinitions.resolve(List.of(berry)), effect, 2, 0, 900);
                // A broken higher-priority file must reject the reload, not fall back
                // to lower-priority or unrelated definitions.
                java.nio.file.Files.writeString(high, "{\"ingredients\":");
            }
            try (var manager = packManager(root, "low", "high")) {
                rejected(() -> listener.apply(listener.prepare(manager, profiler), manager, profiler));
                expect(EssenceDefinitions.resolve(List.of(berry)), effect, 2, 0, 900);
            }
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private static java.nio.file.Path packFile(java.nio.file.Path root, String pack, String name, String contents)
            throws java.io.IOException {
        var directory = root;
        for (String part : List.of(pack, "data", "test", "immersive_alchemy", "essences")) {
            directory = directory.resolve(part);
            java.nio.file.Files.createDirectories(directory);
            directory.toFile().deleteOnExit();
        }
        var file = directory.resolve(name);
        java.nio.file.Files.writeString(file, contents);
        file.toFile().deleteOnExit();
        return file;
    }

    private static net.minecraft.server.packs.resources.MultiPackResourceManager packManager(java.nio.file.Path root, String... packs) {
        var resources = new ArrayList<net.minecraft.server.packs.PackResources>();
        for (String pack : packs) resources.add(new net.minecraft.server.packs.PathPackResources(
                new net.minecraft.server.packs.PackLocationInfo(pack, net.minecraft.network.chat.Component.literal(pack),
                        net.minecraft.server.packs.repository.PackSource.DEFAULT, Optional.empty()), root.resolve(pack)));
        return new net.minecraft.server.packs.resources.MultiPackResourceManager(
                net.minecraft.server.packs.PackType.SERVER_DATA, resources);
    }

    private static void checkPotionNames() {
        var poison = ResourceLocation.parse("minecraft:poison");
        var regen = ResourceLocation.parse("minecraft:regeneration");
        var speed = ResourceLocation.parse("minecraft:speed");
        var effects = List.of(new EssenceDefinitions.ResolvedEffect(speed, 3, 1, 900),
                new EssenceDefinitions.ResolvedEffect(regen, 3, 0, 450),
                new EssenceDefinitions.ResolvedEffect(poison, 5, 1, 900));
        var points = EssenceColor.points(effects);
        var potion = new ItemStack(Items.POTION);
        var contents = EssenceDefinitions.contents(effects);
        potion.set(DataComponents.POTION_CONTENTS, contents);
        var data = new CompoundTag();
        data.put(EssenceColor.POINTS, points);
        potion.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        var component = DataComponents.ITEM_NAME;
        String prefix = "item.immersive_alchemy.essence_potion.";
        var poisonName = MobEffects.POISON.value().getDisplayName();
        var regenName = MobEffects.REGENERATION.value().getDisplayName();
        var speedName = MobEffects.MOVEMENT_SPEED.value().getDisplayName();
        PotionNames.update(potion, points);
        if (!net.minecraft.network.chat.Component.translatable(prefix + "drinkable.pair", poisonName, regenName).equals(potion.get(component)))
            throw new AssertionError("The 60% boundary and namespaced ID tie-break must select Poison and Regeneration");

        var custom = net.minecraft.network.chat.Component.literal("Witch's Brew");
        potion.set(DataComponents.CUSTOM_NAME, custom);
        var splash = PotionProcessing.apply(potion, new ItemStack(Items.GUNPOWDER));
        var lingering = PotionProcessing.apply(splash, new ItemStack(Items.DRAGON_BREATH));
        var purified = PotionProcessing.purify(lingering, poison);
        if (!net.minecraft.network.chat.Component.translatable(prefix + "splash.pair", poisonName, regenName).equals(splash.get(component))
                || !net.minecraft.network.chat.Component.translatable(prefix + "lingering.pair", poisonName, regenName).equals(lingering.get(component))
                || !net.minecraft.network.chat.Component.translatable(prefix + "lingering.pair", regenName, speedName).equals(purified.get(component))
                || !lingering.get(DataComponents.POTION_CONTENTS).equals(contents) || !custom.equals(purified.getHoverName()))
            throw new AssertionError("Conversion and purification must update generated names and preserve custom names");

        GrimoireDiscoveries.attachRecipe(purified, List.of("minecraft:spider_eye", "minecraft:ghast_tear", "minecraft:sugar"));
        var journal = new CompoundTag();
        GrimoireDiscoveries.recordPotion(journal, purified);
        var entry = GrimoireDiscoveries.read(journal.copy()).getFirst();
        if (!net.minecraft.network.chat.Component.translatable(prefix + "drinkable.pair", regenName, speedName).equals(entry.title()))
            throw new AssertionError("The journal must name the surviving effects from saved essence points");

        var notes = new GrimoireDiscoveries.RecipeNotes("Swift Antidote", false);
        if (!GrimoireDiscoveries.editNotes(journal, entry.key(), notes))
            throw new AssertionError("The potion recipe must accept a custom name");
        var renamedEntry = GrimoireDiscoveries.read(journal.copy()).getFirst();
        var preview = renamedEntry.stack();
        if (!renamedEntry.title().equals(preview.getHoverName())
                || !entry.stack().get(DataComponents.POTION_CONTENTS).equals(preview.get(DataComponents.POTION_CONTENTS)))
            throw new AssertionError("The recipe tooltip must use the saved title and preserve potion contents");
        GrimoireDiscoveries.recordPotion(journal, purified);
        var unnamed = purified.copy();
        unnamed.remove(DataComponents.CUSTOM_NAME);
        var rebottled = unnamed.copy();
        GrimoireDiscoveries.recordPotion(new CompoundTag(), unnamed);
        if (GrimoireDiscoveries.recordPotion(journal, rebottled)
                || !custom.equals(purified.getHoverName()) || unnamed.has(DataComponents.CUSTOM_NAME))
            throw new AssertionError("Recipe names must be player-specific and preserve existing bottle names");
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var reloaded = ItemStack.parse(registries, rebottled.save(registries)).orElseThrow();
        if (!net.minecraft.network.chat.Component.literal(notes.name()).equals(reloaded.getHoverName()))
            throw new AssertionError("The name from the grimoire must persist on the bottled item");

        points.putInt(regen.toString(), 2);
        points.putInt(speed.toString(), 1);
        PotionNames.update(potion, points);
        if (!net.minecraft.network.chat.Component.translatable(prefix + "drinkable.single", poisonName).equals(potion.get(component)))
            throw new AssertionError("Secondary effects below 60% must be omitted from the name");
        potion.set(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        PotionNames.update(potion, points);
        if (!net.minecraft.network.chat.Component.translatable(prefix + "drinkable.mixture").equals(potion.get(component)))
            throw new AssertionError("A brew with no available named effects must be a Suspicious Mixture");
    }

    private static void checkRefinement() {
        var component = DataComponents.POTION_CONTENTS;
        var potion = new ItemStack(Items.POTION);
        var poison = new MobEffectInstance(MobEffects.POISON, 451, 0, true, false, true);
        var regen = new MobEffectInstance(MobEffects.REGENERATION, 900, 1);
        var health = new MobEffectInstance(MobEffects.HEAL, 1, 1);
        var water = new MobEffectInstance(MobEffects.WATER_BREATHING, 3600, 0);
        var original = new PotionContents(Optional.empty(), Optional.of(0x123456), List.of(poison, regen, health, water));
        potion.set(component, original);
        GrimoireDiscoveries.attachRecipe(potion, List.of("minecraft:ghast_tear", "immersive_alchemy:spider_eye_paste"));
        var redstone = new ItemStack(Items.REDSTONE);
        var glowstone = new ItemStack(Items.GLOWSTONE_DUST);
        var duration = PotionProcessing.apply(potion, redstone);
        var potency = PotionProcessing.apply(potion, glowstone);
        if (duration.isEmpty() || potency.isEmpty() || !potion.get(component).equals(original))
            throw new AssertionError("Refinement failed or mutated the source potion");
        if (!duration.get(component).customEffects().equals(List.of(
                new MobEffectInstance(MobEffects.POISON, 676, 0, true, false, true),
                new MobEffectInstance(MobEffects.REGENERATION, 1350, 1), health,
                new MobEffectInstance(MobEffects.WATER_BREATHING, 5400, 0))))
            throw new AssertionError("Redstone must extend all timed effects and preserve instant effects");
        if (!potency.get(component).customEffects().equals(List.of(
                new MobEffectInstance(MobEffects.POISON, 225, 1, true, false, true), regen,
                new MobEffectInstance(MobEffects.HEAL, 1, 2), water)))
            throw new AssertionError("Glowstone must raise eligible levels and halve only their timed durations");
        if (!duration.get(component).customColor().equals(original.customColor()) || !potency.get(component).customColor().equals(original.customColor())
                || !PotionProcessing.refine(duration, redstone).isEmpty() || !PotionProcessing.refine(duration, glowstone).isEmpty()
                || !PotionProcessing.refine(potency, redstone).isEmpty() || !PotionProcessing.refine(potency, glowstone).isEmpty())
            throw new AssertionError("Refinement lost color or allowed a second modifier");
        var capped = new ItemStack(Items.POTION);
        capped.set(component, new PotionContents(Optional.empty(), Optional.empty(), List.of(water, regen)));
        if (!PotionProcessing.refine(capped, glowstone).isEmpty() || PotionProcessing.refine(capped, redstone).isEmpty())
            throw new AssertionError("A no-op modifier must leave the refinement allowance available");
        capped.set(component, new PotionContents(Optional.empty(), Optional.empty(), List.of(health)));
        if (!PotionProcessing.refine(capped, redstone).isEmpty() || PotionProcessing.refine(capped, glowstone).isEmpty())
            throw new AssertionError("Instant-only potions cannot receive duration refinement");
        if (!PotionProcessing.refine(PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS), redstone).isEmpty())
            throw new AssertionError("Vanilla potions must retain their normal brewing recipes");
        var brewing = new PotionBrewing.Builder(FeatureFlags.DEFAULT_FLAGS);
        PotionBrewing.addVanillaMixes(brewing);
        var vanilla = brewing.build();
        if (vanilla.hasMix(potion, redstone) || vanilla.hasMix(potion, glowstone)
                || !vanilla.hasMix(PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS), redstone))
            throw new AssertionError("Refining essence potions must not use the shared ingredient cup");
        var poisonId = ResourceLocation.parse("minecraft:poison");
        var purifiedFirst = PotionProcessing.refine(PotionProcessing.purify(potion, poisonId), glowstone);
        var refinedFirst = PotionProcessing.purify(potency, poisonId);
        if (!ItemStack.matches(purifiedFirst, refinedFirst))
            throw new AssertionError("Refinement and purification must preserve each other's histories");
        var splash = PotionProcessing.apply(refinedFirst, new ItemStack(Items.GUNPOWDER));
        var lingering = PotionProcessing.apply(splash, new ItemStack(Items.DRAGON_BREATH));
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var reloaded = ItemStack.parse(registries, lingering.save(registries)).orElseThrow();
        if (!ItemStack.matches(reloaded, lingering) || !PotionProcessing.refine(reloaded, redstone).isEmpty()
                || !PotionProcessing.purify(reloaded, ResourceLocation.parse("minecraft:regeneration")).isEmpty())
            throw new AssertionError("Refinement history must survive conversion and saving");
        var journal = new CompoundTag();
        if (!GrimoireDiscoveries.recordPotion(journal, reloaded) || GrimoireDiscoveries.recordPotion(journal, refinedFirst))
            throw new AssertionError("Refined recipe must be recorded once across delivery forms");
        var record = GrimoireDiscoveries.read(journal.copy()).getFirst();
        if (!record.refinement().equals("potency") || !record.purified().equals(poisonId.toString()))
            throw new AssertionError("Refined journal entry must preserve both modifiers");
        var convertedFirst = PotionProcessing.apply(potion, new ItemStack(Items.GUNPOWDER));
        if (!ItemStack.matches(PotionProcessing.refine(convertedFirst, redstone),
                PotionProcessing.apply(duration, new ItemStack(Items.GUNPOWDER))))
            throw new AssertionError("Refinement after delivery conversion must give the same result");
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), registries);
        try {
            GrimoireDiscoveries.Discovery.CODEC.encode(buffer, record);
            if (!GrimoireDiscoveries.Discovery.CODEC.decode(buffer).equals(record) || buffer.isReadable())
                throw new AssertionError("Refined journal entry must survive network serialization");
        } finally {
            buffer.release();
        }
    }

    private static void checkWeightedColor() {
        var regen = new EssenceDefinitions.ResolvedEffect(ResourceLocation.parse("minecraft:regeneration"), 4, 1, 675);
        var poison = new EssenceDefinitions.ResolvedEffect(ResourceLocation.parse("minecraft:poison"), 2, 0, 900);
        var heal = new EssenceDefinitions.ResolvedEffect(ResourceLocation.parse("minecraft:instant_health"), 1, 0, 1);
        var effects = List.of(heal, poison, regen);
        var contents = EssenceDefinitions.contents(effects);
        if (contents.getColor() != 0xc4728e || EssenceDefinitions.contents(effects.reversed()).getColor() != 0xc4728e
                || EssenceDefinitions.contents(List.of(poison)).getColor() != MobEffects.POISON.value().getColor())
            throw new AssertionError("Potion color must blend every registered effect color by its essence points");

        var potion = new ItemStack(Items.POTION);
        potion.set(DataComponents.POTION_CONTENTS, contents);
        var data = new CompoundTag();
        data.put(EssenceColor.POINTS, EssenceColor.points(effects));
        potion.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        var refined = PotionProcessing.refine(potion, new ItemStack(Items.GLOWSTONE_DUST));
        var splash = PotionProcessing.apply(refined, new ItemStack(Items.GUNPOWDER));
        var lingering = PotionProcessing.apply(splash, new ItemStack(Items.DRAGON_BREATH));
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var reloaded = ItemStack.parse(registries, lingering.save(registries)).orElseThrow();
        if (reloaded.get(DataComponents.POTION_CONTENTS).getColor() != 0xc4728e)
            throw new AssertionError("Weighted tint must survive refinement, conversion, and saving");
        var purified = PotionProcessing.purify(reloaded, heal.effect());
        if (purified.get(DataComponents.POTION_CONTENTS).getColor() != 0xb97a98)
            throw new AssertionError("Purification must reblend the surviving effects using their saved points");
    }

    private static void checkPotionProcessing() {
        CheckBootstrap.initialize();
        checkCauldronBottling();
        if (AlchemyDefinitions.LEGACY_INGREDIENTS.size() != 35)
            throw new AssertionError("Missing legacy ingredient mappings");
        AlchemyDefinitions.LEGACY_INGREDIENTS.forEach((oldId, rawId) -> {
            var raw = AlchemyDefinitions.item(rawId);
            if (raw.isEmpty() || !AlchemyDefinitions.item(oldId).is(raw.getItem()))
                throw new AssertionError("Invalid legacy ingredient mapping: " + oldId);
        });
        var potion = new ItemStack(Items.POTION);
        var poison = new MobEffectInstance(MobEffects.POISON, 450, 1);
        var regeneration = new MobEffectInstance(MobEffects.REGENERATION, 900, 2);
        var contents = new PotionContents(Optional.empty(), Optional.of(0x123456), List.of(poison, regeneration));
        var component = DataComponents.POTION_CONTENTS;
        potion.set(component, contents);
        var data = new CompoundTag();
        data.putString("refinement", "duration");
        potion.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        var ingredients = List.of("minecraft:sugar", "immersive_alchemy:spider_eye_paste", "minecraft:sugar");
        var journal = new CompoundTag();
        if (GrimoireDiscoveries.recordPotion(journal, potion))
            throw new AssertionError("A potion without recipe provenance must not invent a recipe");
        GrimoireDiscoveries.attachRecipe(potion, ingredients);
        if (!GrimoireDiscoveries.recordPotion(journal, potion) || GrimoireDiscoveries.recordPotion(journal, potion))
            throw new AssertionError("Sealed potion provenance must produce one discovery");
        var poisonId = ResourceLocation.parse("minecraft:poison");
        var regenId = ResourceLocation.parse("minecraft:regeneration");
        if (!PotionProcessing.purify(potion, ResourceLocation.parse("minecraft:speed")).isEmpty())
            throw new AssertionError("Nonmatching extract accepted");
        var purified = PotionProcessing.purify(potion, poisonId);
        if (!purified.get(component).customEffects().equals(List.of(regeneration)) || !potion.get(component).equals(contents)
                || !purified.get(component).customColor().equals(contents.customColor()))
            throw new AssertionError("Purification changed the source, retained the wrong effects, or lost the legacy tint");
        if (!purified.get(DataComponents.CUSTOM_DATA).copyTag().getString("refinement").equals("duration"))
            throw new AssertionError("Purification lost existing refinement history");
        var gunpowder = new ItemStack(Items.GUNPOWDER);
        var breath = new ItemStack(Items.DRAGON_BREATH);
        var splash = PotionProcessing.apply(purified, gunpowder);
        var lingering = PotionProcessing.apply(splash, breath);
        if (!splash.is(Items.SPLASH_POTION) || !lingering.is(Items.LINGERING_POTION)
                || !lingering.get(component).equals(purified.get(component)) || !PotionProcessing.purify(lingering, regenId).isEmpty()
                || !lingering.get(DataComponents.CUSTOM_DATA).equals(purified.get(DataComponents.CUSTOM_DATA)))
            throw new AssertionError("Delivery conversion lost contents or processing history");
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var reloaded = ItemStack.parse(registries, lingering.save(registries)).orElseThrow();
        if (!ItemStack.matches(lingering, reloaded) || !PotionProcessing.purify(reloaded, regenId).isEmpty())
            throw new AssertionError("Purification history did not survive saving");
        if (!GrimoireDiscoveries.recordPotion(journal, reloaded) || GrimoireDiscoveries.recordPotion(journal, purified))
            throw new AssertionError("Purified recipe provenance must survive conversion and saving without duplicate entries");
        var recorded = GrimoireDiscoveries.read(journal).stream().filter(entry -> !entry.purified().isEmpty()).findFirst().orElseThrow();
        if (!recorded.ingredients().equals(ingredients.stream().sorted().toList())
                || !recorded.effects().equals(List.of(new GrimoireDiscoveries.Effect(regenId.toString(), 2, 900)))
                || !recorded.purified().equals(poisonId.toString()))
            throw new AssertionError("Purified journal records must retain exact ingredients, effects and removed essence");
        var unpurifiedSplash = PotionProcessing.apply(potion, gunpowder);
        if (!unpurifiedSplash.get(component).equals(contents) || PotionProcessing.purify(unpurifiedSplash, poisonId).isEmpty())
            throw new AssertionError("Conversion before purification failed");
        var sole = PotionContents.createItemStack(Items.POTION, Potions.POISON);
        var mundane = PotionProcessing.purify(sole, poisonId);
        if (!mundane.get(component).is(Potions.MUNDANE))
            throw new AssertionError("Purifying a sole effect should produce mundane potion");
    }

    private static void checkCauldronBottling() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var brew = new BrewingCauldron(net.minecraft.world.level.block.entity.BlockEntityType.BREWING_STAND,
                net.minecraft.core.BlockPos.ZERO, net.minecraft.world.level.block.Blocks.BREWING_STAND.defaultBlockState());
        var speed = ResourceLocation.parse("minecraft:speed");
        var poison = ResourceLocation.parse("minecraft:poison");
        var legacyTransfer = new CompoundTag();
        legacyTransfer.putInt("Stage", 3);
        legacyTransfer.putInt("Progress", BrewingCauldron.STIRS_REQUIRED);
        legacyTransfer.putLong("ScoopedAt", 80);
        brew.loadAdditional(legacyTransfer, registries);
        if (brew.stage() != 2 || !brew.ready() || brew.ingredientCount() != 2 || brew.unsealedBottle())
            throw new AssertionError("An unfinished legacy ladle transfer must reload as a finished brew");

        var draft = new CompoundTag();
        draft.putInt("Stage", 2);
        draft.putString("FirstIngredient", "minecraft:sugar");
        draft.putString("PrimaryEssence", speed.toString());
        draft.putInt("Progress", BrewingCauldron.STIRS_REQUIRED);
        var effect = new CompoundTag();
        effect.putString("Effect", speed.toString());
        effect.putInt("Points", 2);
        effect.putInt("Duration", 3600);
        var effects = new net.minecraft.nbt.ListTag();
        effects.add(effect);
        draft.put("Effects", effects);

        draft.putInt("IngredientCount", 1);
        brew.loadAdditional(draft, registries);
        if (!brew.extractionReady() || !brew.canAddIngredients() || brew.batchLocked())
            throw new AssertionError("A stirred single ingredient must be ready to extract and still accept another ingredient");
        expect(brew.resolvedEffects(), "minecraft:speed", 2, 0, 3600);
        brew.fillBottle(3, 0, 50, 50, speed, 100);
        var saved = new CompoundTag();
        brew.saveAdditional(saved, registries);
        brew.loadAdditional(saved, registries);
        if (!brew.ready() || !brew.batchLocked() || !brew.unsealedBottle() || brew.canAddIngredients()
                || brew.canPurifyBottle() || !speed.equals(brew.bottledEssence()))
            throw new AssertionError("The first vial must lock the extract recipe and leave two more fills after reload");
        saved.putBoolean("UnsealedBottle", false);
        brew.loadAdditional(saved, registries);
        brew.fillBottle(2, 0, 50, 50, poison, 130);
        if (!brew.ready() || !speed.equals(brew.bottledEssence()))
            throw new AssertionError("The second extract must use the first fill's selected essence");
        brew.fillBottle(1, 0, 50, 50, null, 160);
        if (brew.stage() != 0 || !speed.equals(brew.bottledEssence()))
            throw new AssertionError("The third extract must empty the batch and keep its essence until corked");
        saved.putInt("Stage", 0);
        saved.putBoolean("UnsealedBottle", true);
        brew.loadAdditional(saved, registries);
        if (brew.ready() || !brew.unsealedBottle() || !speed.equals(brew.bottledEssence()))
            throw new AssertionError("Older worlds must retain an already filled single extract");

        draft.putInt("IngredientCount", 2);
        draft.putString("SecondIngredient", "minecraft:spider_eye");
        var poisonEffect = effect.copy();
        poisonEffect.putString("Effect", poison.toString());
        poisonEffect.putInt("Duration", 900);
        effects.add(poisonEffect);
        brew.loadAdditional(draft, registries);
        if (brew.extractionReady() || !brew.canAddIngredients())
            throw new AssertionError("A stirred two-ingredient batch must be ready for potions and still accept a third ingredient");
        if (brew.purifyBottle(poison, 99))
            throw new AssertionError("Purification requires a filled vial");
        brew.fillBottle(3, 0, 50, 50, null, 100);
        var unmodified = brew.resultStack();
        if (brew.purifyBottle(ResourceLocation.parse("minecraft:regeneration"), 125)
                || !brew.purifyBottle(poison, 125) || brew.purifyBottle(speed, 126))
            throw new AssertionError("Only one matching extract may purify a vial");
        saved = new CompoundTag();
        brew.saveAdditional(saved, registries);
        brew.loadAdditional(saved, registries);
        var purified = brew.bottledPotion();
        if (!brew.unsealedBottle() || brew.canPurifyBottle()
                || !ItemStack.matches(PotionProcessing.purify(unmodified, poison), purified)
                || !ItemStack.matches(unmodified, brew.resultStack()))
            throw new AssertionError("The open vial must retain its purification across saves without changing the batch");
        GrimoireDiscoveries.attachRecipe(purified, brew.ingredientIds());
        var journal = new CompoundTag();
        if (!GrimoireDiscoveries.recordPotion(journal, purified)
                || !GrimoireDiscoveries.read(journal).getFirst().purified().equals(poison.toString()))
            throw new AssertionError("The grimoire must keep the purification and recipe origin of the sealed vial");
        saved.putBoolean("UnsealedBottle", false);
        brew.loadAdditional(saved, registries);
        if (!brew.ready() || !brew.batchLocked() || brew.canAddIngredients() || brew.bottledEssence() != null
                || brew.purifyBottle(poison, 129))
            throw new AssertionError("The first potion fill must lock the recipe for subsequent bottles across reloads");
        brew.fillBottle(2, 0, 50, 50, null, 130);
        if (!brew.ready() || !brew.batchLocked() || !brew.canPurifyBottle() || !ItemStack.matches(unmodified, brew.bottledPotion()))
            throw new AssertionError("The second vial must start unmodified and leave the last potion available");
        brew.fillBottle(1, 0, 50, 50, null, 160);
        if (brew.stage() != 0) throw new AssertionError("The third potion must finish the batch");

        draft.putInt("IngredientCount", 3);
        brew.loadAdditional(draft, registries);
        if (!brew.ready() || brew.extractionReady() || brew.canAddIngredients())
            throw new AssertionError("Three ingredients must be a complete potion recipe");

        draft.putInt("IngredientCount", 1);
        draft.putLong("PourStarted", 100);
        draft.remove("PrimaryEssence");
        brew.loadAdditional(draft, registries);
        if (!brew.batchLocked() || brew.extractionReady() || !brew.ready())
            throw new AssertionError("Already bottled single-ingredient potions must finish as potions after updating");
    }

    private static void validateCurves(Map<ResourceLocation, EssenceDefinitions.EffectRule> rules) {
        int[] multi = {900, 1800, 2700, 3600, 3960, 1800, 2232, 2700, 3132, 3600, 4500, 5400, 5760, 6120, 6480};
        int[] single = {900, 1800, 2700, 3600, 4032, 4500, 4932, 5400, 5832, 6300, 6732, 7200, 7560, 7920, 8280};
        var speed = ResourceLocation.parse("minecraft:speed");
        var vision = ResourceLocation.parse("minecraft:night_vision");
        var health = ResourceLocation.parse("minecraft:instant_health");
        var chaos = ResourceLocation.parse("immersive_alchemy:chaos");
        var capped = new EssenceDefinitions.EffectRule(EssenceDefinitions.Category.MULTI, 3600, 1);
        for (int points = 1; points <= 15; points++) {
            int level = points < 6 ? 0 : 1;
            int instantLevel = points < 6 ? 0 : points < 10 ? 1 : 2;
            if (!rules.get(speed).resolve(speed, points).equals(new EssenceDefinitions.ResolvedEffect(speed, points, level, multi[points - 1])))
                throw new AssertionError("Incorrect multi-level curve");
            if (!rules.get(vision).resolve(vision, points).equals(new EssenceDefinitions.ResolvedEffect(vision, points, 0, single[points - 1])))
                throw new AssertionError("Incorrect single-level curve");
            if (!capped.resolve(speed, points).equals(new EssenceDefinitions.ResolvedEffect(speed, points, 0, single[points - 1])))
                throw new AssertionError("Multi-level effects capped at I must use the single-level curve");
            if (!rules.get(health).resolve(health, points).equals(new EssenceDefinitions.ResolvedEffect(health, points, instantLevel, 1)))
                throw new AssertionError("Incorrect instant curve");
            if (!rules.get(chaos).resolve(chaos, points).equals(new EssenceDefinitions.ResolvedEffect(chaos, points, level, 1)))
                throw new AssertionError("Incorrect Chaos curve");
        }
        rejected(() -> rules.get(speed).resolve(speed, 0));
        rejected(() -> rules.get(speed).resolve(speed, 16));
    }

    private static void validateInvalidProfiles(Map<ResourceLocation, EssenceDefinitions.EffectRule> rules) {
        var speed = ResourceLocation.parse("minecraft:speed");
        var valid = new EssenceDefinitions.Essence(speed, 1);
        rejected(() -> new EssenceDefinitions.Essence(speed, 0));
        rejected(() -> new EssenceDefinitions.Essence(speed, 6));
        rejected(() -> new EssenceDefinitions.Profile(List.of(valid, valid), 0));
        rejected(() -> new EssenceDefinitions.Profile(List.of(), 0));
        rejected(() -> new EssenceDefinitions.EffectRule(EssenceDefinitions.Category.SINGLE, 20, 2));
        rejected(() -> new EssenceDefinitions.EffectRule(EssenceDefinitions.Category.INSTANT, 20, 3));
        rejected(() -> EssenceDefinitions.resolveProfiles(List.of(), rules));
        var unknown = new EssenceDefinitions.Profile(List.of(new EssenceDefinitions.Essence(ResourceLocation.parse("test:unknown"), 1)), 0);
        rejected(() -> EssenceDefinitions.resolveProfiles(List.of(unknown), rules));
    }

    private static void rejected(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Invalid essence definition accepted");
    }

    private static void check(List<EssenceDefinitions.Profile> profiles, Map<ResourceLocation, EssenceDefinitions.EffectRule> rules) {
        var effects = EssenceDefinitions.resolveProfiles(profiles, rules);
        if (!effects.equals(EssenceDefinitions.resolveProfiles(profiles.reversed(), rules)))
            throw new AssertionError("Ingredient order changed resolution");
        var totals = new HashMap<ResourceLocation, Integer>();
        for (var profile : profiles) for (var essence : profile.essences()) totals.merge(essence.effect(), essence.points(), Integer::sum);
        if (totals.size() != effects.size()) throw new AssertionError("Lost resolved effects");
        for (var effect : effects) {
            if (effect.points() != totals.get(effect.effect()) || effect.duration() < 1 || effect.amplifier() < 0
                    || effect.amplifier() >= rules.get(effect.effect()).maxLevel()) throw new AssertionError("Invalid resolved effect " + effect);
        }
    }

    private static void expect(List<EssenceDefinitions.ResolvedEffect> effects, String id, int points, int amplifier, int ticks) {
        var expected = new EssenceDefinitions.ResolvedEffect(ResourceLocation.parse(id), points, amplifier, ticks);
        if (!effects.contains(expected)) throw new AssertionError("Missing " + expected + " in " + effects);
    }
}
