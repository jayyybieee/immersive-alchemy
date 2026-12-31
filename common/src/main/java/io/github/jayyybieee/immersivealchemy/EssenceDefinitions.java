package io.github.jayyybieee.immersivealchemy;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side essence profiles and potion effect resolution. */
public final class EssenceDefinitions extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LoggerFactory.getLogger(EssenceDefinitions.class);
    private static final String DIRECTORY = "immersive_alchemy/essences";
    private static final Gson GSON = new Gson();
    private static final int MAX_ESSENCE_POINTS = 5;
    private static final int MAX_INGREDIENTS = 3;
    private static final int[] MULTI_DURATION_PERCENT = {25, 50, 75, 100, 110, 50, 62, 75, 87, 100, 125, 150, 160, 170, 180};
    private static final int[] SINGLE_DURATION_PERCENT = {25, 50, 75, 100, 112, 125, 137, 150, 162, 175, 187, 200, 210, 220, 230};
    private static final TagKey<Item> EXCLUDED = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("immersive_alchemy", "essence_excluded"));

    public enum Category { MULTI, SINGLE, INSTANT, CHAOS }

    public record Essence(ResourceLocation effect, int points) {
        public Essence {
            if (points < 1 || points > MAX_ESSENCE_POINTS)
                throw new IllegalArgumentException("Essence points must be 1–" + MAX_ESSENCE_POINTS);
        }
    }

    public record Profile(List<Essence> essences, int color) {
        public Profile {
            essences = List.copyOf(essences);
            if (essences.isEmpty() || essences.size() > 2 || essences.stream().map(Essence::effect).distinct().count() != essences.size())
                throw new IllegalArgumentException("Expected one or two distinct essences");
        }
        public Essence primary() { return essences.getFirst(); }
    }

    public record EffectRule(Category category, int duration, int maxLevel) {
        public EffectRule {
            int limit = switch (category) { case SINGLE -> 1; case INSTANT -> 3; default -> 2; };
            if (duration < 1 || maxLevel < 1 || maxLevel > limit ||
                    ((category == Category.INSTANT || category == Category.CHAOS) && duration != 1))
                throw new IllegalArgumentException("Invalid effect duration or maximum level");
        }

        ResolvedEffect resolve(ResourceLocation id, int points) {
            int maxPoints = MAX_INGREDIENTS * MAX_ESSENCE_POINTS;
            if (points < 1 || points > maxPoints)
                throw new IllegalArgumentException("Expected 1–" + maxPoints + " combined essence points");
            int level = switch (category) {
                case SINGLE -> 1;
                case MULTI, CHAOS -> points < 6 ? 1 : 2;
                case INSTANT -> points < 6 ? 1 : points < 10 ? 2 : 3;
            };
            int percent = switch (category) {
                case MULTI -> (maxLevel == 1 ? SINGLE_DURATION_PERCENT : MULTI_DURATION_PERCENT)[points - 1];
                case SINGLE -> SINGLE_DURATION_PERCENT[points - 1];
                case INSTANT, CHAOS -> 100;
            };
            int ticks = (int) Math.min(Integer.MAX_VALUE, Math.max(1, (long) duration * percent / 100));
            return new ResolvedEffect(id, points, Math.min(level, maxLevel) - 1, ticks);
        }
    }

    /** A registry-ID snapshot, independent of subsequent definition reloads. */
    public record ResolvedEffect(ResourceLocation effect, int points, int amplifier, int duration) {
        public Optional<MobEffectInstance> instance() {
            return BuiltInRegistries.MOB_EFFECT.getHolder(effect)
                    .map(holder -> new MobEffectInstance(holder, duration, amplifier));
        }
    }

    private record TagProfile(TagKey<Item> tag, Profile profile) {}
    private record Definitions(Map<ResourceLocation, Profile> items,
                               List<TagProfile> tags, Map<ResourceLocation, EffectRule> rules) {}
    private static volatile Definitions definitions = new Definitions(Map.of(), List.of(), Map.of());
    private static final Set<ResourceLocation> reportedOverlaps = ConcurrentHashMap.newKeySet();

    EssenceDefinitions() { super(GSON, DIRECTORY); }

    @Override
    protected Map<ResourceLocation, JsonElement> prepare(ResourceManager manager, ProfilerFiller profiler) {
        // The vanilla JSON listener logs and skips malformed files. These files
        // define gameplay, so rejecting the reload is safer than publishing a partial pool.
        FileToIdConverter converter = FileToIdConverter.json(DIRECTORY);
        Map<ResourceLocation, JsonElement> files = new HashMap<>();
        for (var entry : converter.listMatchingResources(manager).entrySet()) {
            try (Reader reader = entry.getValue().openAsReader()) {
                files.put(converter.fileToId(entry.getKey()), readDefinition(reader));
            } catch (IOException | RuntimeException exception) {
                throw new IllegalArgumentException("Invalid essence definition " + entry.getKey()
                        + " from pack " + entry.getValue().sourcePackId(), exception);
            }
        }
        return files;
    }

    static JsonObject readDefinition(Reader reader) throws IOException {
        JsonReader json = new JsonReader(reader);
        json.setLenient(false);
        JsonElement root = GSON.getAdapter(JsonElement.class).read(json);
        if (root == null || !root.isJsonObject() || json.peek() != JsonToken.END_DOCUMENT)
            throw new IllegalArgumentException("Expected exactly one essence definition object");
        return root.getAsJsonObject();
    }

    public static List<String> ingredientIds() {
        Definitions current = definitions;
        var registry = BuiltInRegistries.ITEM;
        var ids = new TreeSet<String>();
        current.items().keySet().forEach(id -> ids.add(id.toString()));
        for (TagProfile entry : current.tags()) {
            registry.getTag(entry.tag()).ifPresent(holders -> holders.forEach(holder -> {
                if (!holder.is(EXCLUDED)) ids.add(registry.getKey(holder.value()).toString());
            }));
        }
        ids.remove(registry.getKey(Items.AIR).toString());
        return List.copyOf(ids);
    }

    public static boolean canBrew(ItemStack stack) {
        return profile(stack) != null;
    }

    public static Profile rawProfile(ItemStack stack) {
        return profile(stack);
    }

    public static List<String> brewingIds() {
        return ingredientIds();
    }

    public static EffectRule rule(ResourceLocation effect) { return definitions.rules().get(effect); }

    public static Profile profile(ItemStack stack) { return profile(stack, definitions); }

    private static Profile profile(ItemStack stack, Definitions current) {
        if (stack.isEmpty()) return null;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        Profile exact = current.items().get(id);
        if (exact != null) return exact;
        if (stack.is(EXCLUDED)) return null;
        TagProfile best = null;
        for (TagProfile entry : current.tags()) {
            if (!stack.is(entry.tag())) continue;
            if (best == null) {
                best = entry;
            } else {
                if (reportedOverlaps.add(id)) {
                    var matches = current.tags().stream().filter(match -> stack.is(match.tag()))
                            .map(match -> match.tag().location()).toList();
                    LOGGER.warn("Overlapping essence tags for {}: {}; using {}", id, matches, best.tag().location());
                }
                break;
            }
        }
        return best == null ? null : best.profile();
    }

    public static PotionContents contents(List<ResolvedEffect> effects) {
        var instances = effectInstances(effects);
        return new PotionContents(Optional.empty(), EssenceColor.blend(instances, EssenceColor.points(effects)), instances);
    }

    static PotionContents contents(List<ResolvedEffect> effects, int color) {
        return new PotionContents(Optional.empty(), Optional.of(color), effectInstances(effects));
    }

    private static List<MobEffectInstance> effectInstances(List<ResolvedEffect> effects) {
        return effects.stream().flatMap(effect -> effect.instance().stream()).toList();
    }

    public static List<ResolvedEffect> resolve(List<ItemStack> ingredients) {
        Definitions current = definitions;
        List<Profile> profiles = ingredients.stream().map(stack -> profile(stack, current)).toList();
        return resolveProfiles(profiles, current.rules());
    }

    static List<ResolvedEffect> extend(List<ItemStack> ingredients, List<ResolvedEffect> previous) {
        Definitions current = definitions;
        List<Profile> profiles = ingredients.stream().map(stack -> profile(stack, current)).toList();
        return extendProfiles(profiles, current.rules(), previous);
    }

    static List<ResolvedEffect> extendProfiles(List<Profile> profiles, Map<ResourceLocation, EffectRule> rules,
                                               List<ResolvedEffect> previous) {
        // A changed or missing profile must not rewrite ingredients already consumed into a saved batch.
        if (!previous.isEmpty() && !resolveProfiles(profiles.subList(0, profiles.size() - 1), rules).equals(previous))
            throw new IllegalArgumentException("The existing batch uses different essence definitions");
        return resolveProfiles(profiles, rules);
    }

    static List<ResolvedEffect> resolveProfiles(List<Profile> profiles, Map<ResourceLocation, EffectRule> rules) {
        if (profiles.isEmpty() || profiles.size() > MAX_INGREDIENTS || profiles.stream().anyMatch(java.util.Objects::isNull))
            throw new IllegalArgumentException("Expected one to three defined ingredients");
        Map<ResourceLocation, Integer> totals = new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
        for (Profile profile : profiles) for (Essence essence : profile.essences())
            totals.merge(essence.effect(), essence.points(), Integer::sum);
        return totals.entrySet().stream().map(entry -> {
            EffectRule rule = rules.get(entry.getKey());
            if (rule == null) throw new IllegalArgumentException("Missing effect rule " + entry.getKey());
            return rule.resolve(entry.getKey(), entry.getValue());
        }).toList();
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<String> packs = manager.listPacks().map(pack -> pack.packId()).toList();
        List<ResourceLocation> ordered = files.keySet().stream().sorted(Comparator
                .comparingInt((ResourceLocation file) -> manager.getResource(file.withPath(DIRECTORY + "/" + file.getPath() + ".json"))
                        .map(resource -> packs.indexOf(resource.sourcePackId())).orElse(-1))
                .thenComparing(ResourceLocation::toString)).toList();
        Map<ResourceLocation, EffectRule> rules = new HashMap<>();
        Map<ResourceLocation, Profile> items = new HashMap<>();
        Map<ResourceLocation, TagProfile> tags = new LinkedHashMap<>();
        for (ResourceLocation file : ordered) {
            JsonObject root = files.get(file).getAsJsonObject();
            if (root.has("effects")) for (var entry : root.getAsJsonObject("effects").entrySet()) {
                ResourceLocation id = namespacedId(entry.getKey());
                var effect = BuiltInRegistries.MOB_EFFECT.getHolder(id).orElseThrow(() -> new IllegalArgumentException("Unknown effect " + id));
                EffectRule rule = readRule(entry.getValue().getAsJsonObject());
                if (effect.value().isInstantenous() != (rule.category() == Category.INSTANT || rule.category() == Category.CHAOS))
                    throw new IllegalArgumentException("Effect category does not match instant behavior: " + id);
                if (rule.category() == Category.CHAOS && !id.toString().equals("immersive_alchemy:chaos"))
                    throw new IllegalArgumentException("Chaos category is reserved for immersive_alchemy:chaos");
                if (rules.put(id, rule) != null) LOGGER.warn("Overriding essence rule {} from {}", id, file);
            }
            if (root.has("ingredients")) for (var entry : root.getAsJsonObject("ingredients").entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
                boolean tag = entry.getKey().startsWith("#");
                ResourceLocation id = namespacedId(tag ? entry.getKey().substring(1) : entry.getKey());
                Profile profile = readProfile(entry.getValue().getAsJsonObject());
                if (tag) {
                    if (tags.remove(id) != null) LOGGER.warn("Overriding essence tag {} from {}", id, file);
                    tags.put(id, new TagProfile(TagKey.create(Registries.ITEM, id), profile));
                } else {
                    if (!BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalArgumentException("Unknown ingredient " + id);
                    if (items.put(id, profile) != null) LOGGER.warn("Overriding essence ingredient {} from {}", id, file);
                }
            }
        }
        for (Profile profile : items.values()) validateRules(profile, rules);
        for (TagProfile tag : tags.values()) validateRules(tag.profile(), rules);
        List<TagProfile> orderedTags = new ArrayList<>(tags.values());
        definitions = new Definitions(Map.copyOf(items), List.copyOf(orderedTags.reversed()), Map.copyOf(rules));
        reportedOverlaps.clear();
    }

    private static void validateRules(Profile profile, Map<ResourceLocation, EffectRule> rules) {
        for (Essence essence : profile.essences()) if (!rules.containsKey(essence.effect()))
            throw new IllegalArgumentException("Missing effect rule " + essence.effect());
    }

    static EffectRule readRule(JsonObject json) {
        return new EffectRule(Category.valueOf(json.get("category").getAsString().toUpperCase(java.util.Locale.ROOT)),
                integer(json, "duration"), integer(json, "max_level"));
    }

    static Profile readProfile(JsonObject json) {
        List<Essence> essences = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("essences")) {
            JsonObject essence = element.getAsJsonObject();
            essences.add(new Essence(namespacedId(essence.get("effect").getAsString()), integer(essence, "points")));
        }
        String color = json.get("color").getAsString();
        if (!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Expected #RRGGBB color");
        return new Profile(essences, Integer.parseInt(color.substring(1), 16));
    }

    private static ResourceLocation namespacedId(String value) {
        if (value.indexOf(':') <= 0) throw new IllegalArgumentException("Expected namespaced registry ID: " + value);
        return ResourceLocation.parse(value);
    }

    private static int integer(JsonObject json, String key) {
        JsonElement value = json.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Expected integer " + key);
        return value.getAsBigDecimal().intValueExact();
    }
}
