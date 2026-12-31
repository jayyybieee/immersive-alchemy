package io.github.jayyybieee.immersivealchemy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.Gson;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.core.Holder;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.core.component.DataComponents;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/** Server-side ingredient traits and potion formulas, replaced atomically after a data-pack reload. */
public final class AlchemyDefinitions extends SimpleJsonResourceReloadListener {
    public record Ingredient(Map<String, Integer> attributes, int color) {}
    public record Formula(String potion, Map<String, Integer> required, int color, int priority) {}
    public record Result(String potion, int color, boolean discovered) {}
    private record Definitions(Map<String, Ingredient> ingredients, Map<String, Ingredient> tags, List<Formula> formulas) {}
    private static volatile Definitions definitions = new Definitions(Map.of(), Map.of(), List.of());
    public static final Result FAILED = new Result("minecraft:mundane", 0x99744d, false);
    public static final Result HEALING = new Result("minecraft:healing", BrewingCauldron.HEALING_COLOR, true);

    AlchemyDefinitions() { super(new Gson(), "immersive_alchemy/alchemy"); }

    public static List<String> ingredientIds() {
        Definitions current = definitions;
        var items = new TreeSet<>(current.ingredients().keySet());
        for (String tag : current.tags().keySet()) {
            BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse(tag)))
                    .ifPresent(holders -> holders.forEach(holder -> items.add(id(holder.value()))));
        }
        return List.copyOf(items);
    }

    public static Ingredient ingredient(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Definitions current = definitions;
        Ingredient direct = current.ingredients().get(id(stack.getItem()));
        if (direct != null) return direct;
        return current.tags().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .filter(entry -> stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(entry.getKey()))))
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }

    public static String id(Item item) { return BuiltInRegistries.ITEM.getKey(item).toString(); }

    // Preserve old recipe illustrations and unfinished batches after removing processed ingredients.
    static final Map<String, String> LEGACY_INGREDIENTS = Map.ofEntries(
            Map.entry("immersive_alchemy:red_mushroom_paste", "minecraft:red_mushroom"),
            Map.entry("immersive_alchemy:golden_apple_paste", "minecraft:golden_apple"),
            Map.entry("immersive_alchemy:golden_carrot_paste", "minecraft:golden_carrot"),
            Map.entry("immersive_alchemy:spider_eye_paste", "minecraft:spider_eye"),
            Map.entry("immersive_alchemy:pufferfish_paste", "minecraft:pufferfish"),
            Map.entry("immersive_alchemy:fermented_spider_eye_paste", "minecraft:fermented_spider_eye"),
            Map.entry("immersive_alchemy:chorus_fruit_paste", "minecraft:chorus_fruit"),
            Map.entry("immersive_alchemy:tropical_fish_paste", "minecraft:tropical_fish"),
            Map.entry("immersive_alchemy:rotten_flesh_paste", "minecraft:rotten_flesh"),
            Map.entry("immersive_alchemy:poisonous_potato_paste", "minecraft:poisonous_potato"),
            Map.entry("immersive_alchemy:enchanted_golden_apple_paste", "minecraft:enchanted_golden_apple"),
            Map.entry("immersive_alchemy:rabbit_foot_powder", "minecraft:rabbit_foot"),
            Map.entry("immersive_alchemy:iron_nugget_powder", "minecraft:iron_nugget"),
            Map.entry("immersive_alchemy:iron_ingot_powder", "minecraft:iron_ingot"),
            Map.entry("immersive_alchemy:echo_shard_powder", "minecraft:echo_shard"),
            Map.entry("immersive_alchemy:phantom_membrane_powder", "minecraft:phantom_membrane"),
            Map.entry("immersive_alchemy:amethyst_shard_powder", "minecraft:amethyst_shard"),
            Map.entry("immersive_alchemy:ender_pearl_powder", "minecraft:ender_pearl"),
            Map.entry("immersive_alchemy:turtle_scute_powder", "minecraft:turtle_scute"),
            Map.entry("immersive_alchemy:shulker_shell_powder", "minecraft:shulker_shell"),
            Map.entry("immersive_alchemy:feather_powder", "minecraft:feather"),
            Map.entry("immersive_alchemy:copper_ingot_powder", "minecraft:copper_ingot"),
            Map.entry("immersive_alchemy:quartz_powder", "minecraft:quartz"),
            Map.entry("immersive_alchemy:prismarine_shard_powder", "minecraft:prismarine_shard"),
            Map.entry("immersive_alchemy:nautilus_shell_powder", "minecraft:nautilus_shell"),
            Map.entry("immersive_alchemy:wither_rose_powder", "minecraft:wither_rose"),
            Map.entry("immersive_alchemy:sculk_powder", "minecraft:sculk"),
            Map.entry("immersive_alchemy:breeze_rod_powder", "minecraft:breeze_rod"),
            Map.entry("immersive_alchemy:cobweb_powder", "minecraft:cobweb"),
            Map.entry("immersive_alchemy:stone_powder", "minecraft:stone"),
            Map.entry("immersive_alchemy:ground_nether_wart", "minecraft:nether_wart"),
            Map.entry("immersive_alchemy:crushed_ice", "minecraft:ice"),
            Map.entry("immersive_alchemy:glistering_melon_paste", "minecraft:glistering_melon_slice"),
            Map.entry("immersive_alchemy:glow_berry_paste", "minecraft:glow_berries"),
            Map.entry("immersive_alchemy:slime_paste", "minecraft:slime_block"));

    public static ResourceLocation legacyItemId(ResourceLocation id) {
        String replacement = LEGACY_INGREDIENTS.get(id.toString());
        return replacement == null ? null : ResourceLocation.parse(replacement);
    }

    public static ItemStack item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(LEGACY_INGREDIENTS.getOrDefault(id, id));
        return key == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(key));
    }

    public static Result resolve(ItemStack first, ItemStack second) {
        Ingredient a = ingredient(first), b = ingredient(second);
        if (a == null || b == null) return FAILED;
        return resolve(a.attributes(), b.attributes(), definitions.formulas());
    }

    static Result resolve(Map<String, Integer> first, Map<String, Integer> second, List<Formula> formulas) {
        Map<String, Integer> total = new HashMap<>(first);
        second.forEach((key, value) -> total.merge(key, value, Integer::sum));
        return formulas.stream().filter(formula -> formula.required().entrySet().stream()
                        .allMatch(requirement -> total.getOrDefault(requirement.getKey(), 0) >= requirement.getValue()))
                .sorted(Comparator.comparingInt(Formula::priority).reversed()
                        .thenComparing(Comparator.comparingInt((Formula f) -> f.required().values().stream().mapToInt(Integer::intValue).sum()).reversed())
                        .thenComparing(Formula::potion).thenComparingInt(Formula::color))
                .findFirst().map(f -> new Result(f.potion(), f.color(), true)).orElse(FAILED);
    }

    public static ItemStack potion(String id, int color) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        Holder<Potion> holder = key == null ? Potions.MUNDANE : BuiltInRegistries.POTION.getHolder(key).<Holder<Potion>>map(ref -> ref).orElse(Potions.MUNDANE);
        ItemStack stack = new ItemStack(Items.POTION);
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.of(holder), Optional.of(color), List.of()));
        return stack;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, Ingredient> ingredients = new HashMap<>();
        Map<String, Ingredient> tags = new HashMap<>();
        Map<ResourceLocation, Formula> formulas = new HashMap<>();
        files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(file -> {
            try {
                Map<String, Ingredient> fileIngredients = new HashMap<>();
                Map<String, Ingredient> fileTags = new HashMap<>();
                Map<ResourceLocation, Formula> fileFormulas = new HashMap<>();
                JsonObject root = file.getValue().getAsJsonObject();
                if (root.has("ingredients")) {
                    for (var entry : root.getAsJsonObject("ingredients").entrySet()) {
                        boolean isTag = entry.getKey().startsWith("#");
                        ResourceLocation item = ResourceLocation.parse(isTag ? entry.getKey().substring(1) : entry.getKey());
                        if (!isTag && !BuiltInRegistries.ITEM.containsKey(item)) throw new IllegalArgumentException("Unknown item " + item);
                        JsonObject value = entry.getValue().getAsJsonObject();
                        Ingredient ingredient = new Ingredient(attributes(value.getAsJsonObject(value.has("elements") ? "elements" : "attributes")), color(value));
                        (isTag ? fileTags : fileIngredients).put(item.toString(), ingredient);
                    }
                }
                if (root.has("formulas")) {
                    for (var entry : root.getAsJsonObject("formulas").entrySet()) {
                        ResourceLocation name = ResourceLocation.parse(entry.getKey());
                        JsonObject value = entry.getValue().getAsJsonObject();
                        ResourceLocation potion = ResourceLocation.parse(value.get("potion").getAsString());
                        if (!BuiltInRegistries.POTION.containsKey(potion)) throw new IllegalArgumentException("Unknown potion " + potion);
                        fileFormulas.put(name, new Formula(potion.toString(), attributes(value.getAsJsonObject("requires")), color(value),
                                value.has("priority") ? value.get("priority").getAsInt() : 0));
                    }
                }
                ingredients.putAll(fileIngredients);
                tags.putAll(fileTags);
                formulas.putAll(fileFormulas);
            } catch (RuntimeException e) {
                LoggerFactory.getLogger(AlchemyDefinitions.class).error("Invalid alchemy definitions {}", file.getKey(), e);
            }
        });
        definitions = new Definitions(Map.copyOf(ingredients), Map.copyOf(tags), List.copyOf(formulas.values()));
    }

    static Map<String, Integer> attributes(JsonObject json) {
        Map<String, Integer> map = new HashMap<>();
        for (var entry : json.entrySet()) {
            int amount = entry.getValue().getAsBigDecimal().intValueExact();
            if (entry.getKey().isBlank() || amount < 1 || amount > 1000) throw new IllegalArgumentException("Invalid attribute " + entry.getKey());
            map.put(entry.getKey(), amount);
        }
        if (map.isEmpty()) throw new IllegalArgumentException("Attributes are required");
        return Map.copyOf(map);
    }

    private static int color(JsonObject value) {
        String valueString = value.get("color").getAsString();
        if (!valueString.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Expected #RRGGBB color");
        return Integer.parseInt(valueString.substring(1), 16);
    }
}
