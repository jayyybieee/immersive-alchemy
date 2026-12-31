package io.github.jayyybieee.immersivealchemy.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.util.Mth;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Client resource packs assign landing reactions by item or item tag. */
public final class IngredientReactions extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DIRECTORY = "immersive_alchemy/ingredient_reactions";
    private static final FileToIdConverter CATEGORIES = FileToIdConverter.json("immersive_alchemy/ingredient_reaction_categories");
    private static final FileToIdConverter TAGS = FileToIdConverter.json("immersive_alchemy/ingredient_reaction_tags");
    private static final Reaction LEGACY_DEFAULT = new Reaction(new Emitter(0xe8ded8, 12, 3, 1),
            new Emitter(0xffdf9b, 12, 8, 1), new Emitter(0xffb650, 0, 0, 1),
            new Fizz(0xd8edf4, 12, 1), new Flames(0xffa34b, 0, 1, 0.65f), 1, 0.55f, 1, LandingStyle.DEFAULT);
    private static final Profile NEUTRAL = new Profile(Reaction.empty(0xffffff, 0), -1, Dissolution.ORGANIC);
    private static volatile Profiles profiles = new Profiles(Map.of(), List.of());

    enum Dissolution {
        SOFT(3, 0.12f, 0.85f, 0.09f, 0.48f, 0.055f),
        GRANULAR(4, 0.01f, 0.40f, 0.055f, 0.70f, 0.075f),
        ORGANIC(2, 0.40f, 1.15f, 0.07f, 0.80f, 0.065f),
        CRYSTALLINE(3, 0.25f, 1.65f, 0.045f, 1.4f, 0.045f),
        SOLUBLE(0, 1, 0.55f, 0.035f, 1, 0.065f),
        MAGICAL(3, 0.08f, 0.75f, 0.06f, 0.65f, 0.055f);

        final int splits;
        final float breakupAt, exponent, pigmentRadius, thickness, sinkDepth;

        Dissolution(int splits, float breakupAt, float exponent, float pigmentRadius, float thickness, float sinkDepth) {
            this.splits = splits;
            this.breakupAt = breakupAt;
            this.exponent = exponent;
            this.pigmentRadius = pigmentRadius;
            this.thickness = thickness;
            this.sinkDepth = sinkDepth;
        }

        float dissolved(float progress) {
            return (float)Math.pow(Mth.clamp(progress, 0, 1), exponent);
        }
    }

    record Emitter(int color, int surfaceCount, int airCount, float size) {}
    record Fizz(int color, int count, float size) {}
    record Flames(int color, int count, float size, float height) {}
    enum LandingStyle { DEFAULT, QUENCH, FROST, HALO }

    record Reaction(Emitter smoke, Emitter sparkles, Emitter fireworks, Fizz fizz, Flames flames,
                    float surfaceSpread, float airHeight, float duration, LandingStyle landingStyle) {
        static Reaction empty(int color, int fizzCount) {
            Emitter disabled = new Emitter(color, 0, 0, 1);
            return new Reaction(disabled, disabled, disabled, new Fizz(color, fizzCount, 0.95f),
                    new Flames(color, 0, 1, 0.65f), 1, 0.55f, 1, LandingStyle.DEFAULT);
        }
    }

    record Profile(Reaction landing, int pigment, Dissolution dissolution) {
        int liquidColor(int fallback) { return pigment < 0 ? fallback : pigment; }
    }

    record TaggedProfile(TagKey<Item> tag, Profile profile) {}

    record Profiles(Map<ResourceLocation, Profile> items, List<TaggedProfile> tags) {
        Profile find(ResourceLocation item, Predicate<TagKey<Item>> matches) {
            Profile exact = items.get(item);
            if (exact != null) return exact;
            for (TaggedProfile tagged : tags) {
                if (matches.test(tagged.tag())) return tagged.profile();
            }
            return NEUTRAL;
        }
    }

    IngredientReactions() {
        super(new Gson(), DIRECTORY);
    }

    static Profile forItem(Item item) {
        return profiles.find(BuiltInRegistries.ITEM.getKey(item), item.builtInRegistryHolder()::is);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, Reaction> categories = new HashMap<>();
        CATEGORIES.listMatchingResources(manager).forEach((file, resource) -> {
            try {
                categories.put(CATEGORIES.fileToId(file), parseReaction(read(resource), NEUTRAL.landing()));
            } catch (IOException | RuntimeException exception) {
                LOGGER.warn("Ignoring invalid ingredient reaction category {}: {}", file, exception.getMessage());
            }
        });
        Map<ResourceLocation, Profile> loaded = new HashMap<>();
        resources.forEach((item, json) -> {
            try {
                loaded.put(item, parse(json.getAsJsonObject(), categories));
            } catch (RuntimeException exception) {
                LOGGER.warn("Ignoring invalid ingredient reaction {}: {}", item, exception.getMessage());
            }
        });
        List<TaggedProfile> tags = new ArrayList<>();
        List<String> packs = manager.listPacks().map(pack -> pack.packId()).toList();
        TAGS.listMatchingResources(manager).entrySet().stream()
                .sorted(Comparator.<Map.Entry<ResourceLocation, Resource>>comparingInt(entry -> packs.indexOf(entry.getValue().sourcePackId()))
                        .thenComparing(entry -> entry.getKey().toString()).reversed())
                .forEach(entry -> {
                    try {
                        JsonObject json = read(entry.getValue());
                        if (!json.has("category")) throw new IllegalArgumentException("Missing category");
                        TagKey<Item> tag = TagKey.create(Registries.ITEM, TAGS.fileToId(entry.getKey()));
                        tags.add(new TaggedProfile(tag, parse(json, categories)));
                    } catch (IOException | RuntimeException exception) {
                        LOGGER.warn("Ignoring invalid ingredient reaction tag {}: {}", entry.getKey(), exception.getMessage());
                    }
                });
        profiles = new Profiles(Map.copyOf(loaded), List.copyOf(tags));
    }

    private static JsonObject read(Resource resource) throws IOException {
        try (var reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    static Profile parse(JsonObject object, Map<ResourceLocation, Reaction> categories) {
        Reaction landing;
        if (object.has("category")) {
            ResourceLocation id = new ResourceLocation(GsonHelper.getAsString(object, "category"));
            landing = categories.get(id);
            if (landing == null) throw new IllegalArgumentException("Unknown reaction category " + id);
        } else {
            landing = parseReaction(object, LEGACY_DEFAULT);
        }
        return new Profile(landing, color(object, "liquid_color", -1),
                Dissolution.valueOf(GsonHelper.getAsString(object, "dissolution", "organic").toUpperCase(java.util.Locale.ROOT)));
    }

    static Reaction parseReaction(JsonObject object, Reaction defaults) {
        return new Reaction(emitter(object, "smoke", defaults.smoke),
                emitter(object, "sparkles", defaults.sparkles), emitter(object, "fireworks", defaults.fireworks), fizz(object, defaults.fizz),
                flames(object, defaults.flames), number(object, "surface_spread", defaults.surfaceSpread, 0, 1),
                number(object, "air_height", defaults.airHeight, 0.1f, 1.2f),
                number(object, "duration", defaults.duration, 0.25f, 3),
                LandingStyle.valueOf(GsonHelper.getAsString(object, "landing_style", defaults.landingStyle.name())
                        .toUpperCase(java.util.Locale.ROOT)));
    }

    private static Emitter emitter(JsonObject root, String name, Emitter defaults) {
        if (!root.has(name)) return defaults;
        JsonObject json = GsonHelper.getAsJsonObject(root, name);
        return new Emitter(color(json, "color", defaults.color),
                count(json, "surface_count", defaults.surfaceCount), count(json, "air_count", defaults.airCount),
                number(json, "size", defaults.size, 0.1f, 3));
    }

    private static Fizz fizz(JsonObject root, Fizz defaults) {
        if (!root.has("fizz")) return defaults;
        JsonObject json = GsonHelper.getAsJsonObject(root, "fizz");
        return new Fizz(color(json, "color", defaults.color), count(json, "count", defaults.count),
                number(json, "size", defaults.size, 0.1f, 3));
    }

    private static Flames flames(JsonObject root, Flames defaults) {
        if (!root.has("flames")) return defaults;
        JsonObject json = GsonHelper.getAsJsonObject(root, "flames");
        return new Flames(color(json, "color", defaults.color), count(json, "count", defaults.count),
                number(json, "size", defaults.size, 0.1f, 3),
                number(json, "height", defaults.height, 0.15f, 1.2f));
    }

    private static int color(JsonObject json, String key, int fallback) {
        if (!json.has(key)) return fallback;
        String value = GsonHelper.getAsString(json, key);
        if (!value.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException(key + " must be #RRGGBB");
        return Integer.parseInt(value.substring(1), 16);
    }

    private static int count(JsonObject json, String key, int fallback) {
        int count = GsonHelper.getAsInt(json, key, fallback);
        if (count < 0 || count > 64) throw new IllegalArgumentException(key + " must be 0–64");
        return count;
    }

    private static float number(JsonObject json, String key, float fallback, float min, float max) {
        float value = GsonHelper.getAsFloat(json, key, fallback);
        if (!Float.isFinite(value) || value < min || value > max)
            throw new IllegalArgumentException(key + " must be between " + min + " and " + max);
        return value;
    }
}
