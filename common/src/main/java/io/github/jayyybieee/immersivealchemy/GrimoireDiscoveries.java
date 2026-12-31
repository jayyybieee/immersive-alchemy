package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;

import java.util.List;

/** The journal is earned per player and saved with their persistent player data. */
public final class GrimoireDiscoveries {
    public static final String HEALING = "minecraft:healing";
    static final String PERSISTED_NBT_TAG = "PlayerPersisted";
    private static final String KEY = "ImmersiveAlchemyGrimoire";
    private static final String INGREDIENT_KEY = "ImmersiveAlchemyIngredients";

    public record Effect(String id, int amplifier, int duration) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Effect> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Effect::id, ByteBufCodecs.VAR_INT, Effect::amplifier,
                ByteBufCodecs.VAR_INT, Effect::duration, Effect::new);
    }

    public record RecipeNotes(String name, boolean bookmarked) {
        static final StreamCodec<RegistryFriendlyByteBuf, RecipeNotes> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, RecipeNotes::name, ByteBufCodecs.BOOL, RecipeNotes::bookmarked, RecipeNotes::new);
    }

    public record Discovery(String potion, int color, List<String> ingredients, List<Effect> effects, String purified,
                            String refinement, RecipeNotes notes, CompoundTag essencePoints) {
        public Discovery {
            if (potion.equals("immersive_alchemy:essence_brew")) {
                ingredients = ingredients.stream().sorted().toList();
                effects = effects.stream().sorted(java.util.Comparator.comparing(Effect::id)).toList();
            }
        }
        public Discovery(String potion, int color, List<String> ingredients) {
            this(potion, color, ingredients, List.of(), "");
        }
        public Discovery(String potion, int color, List<String> ingredients, List<Effect> effects, String purified) {
            this(potion, color, ingredients, effects, purified, new RecipeNotes("", false));
        }
        public Discovery(String potion, int color, List<String> ingredients, List<Effect> effects, String purified, RecipeNotes notes) {
            this(potion, color, ingredients, effects, purified, "", notes);
        }
        public Discovery(String potion, int color, List<String> ingredients, List<Effect> effects, String purified,
                         String refinement, RecipeNotes notes) {
            this(potion, color, ingredients, effects, purified, refinement, notes, new CompoundTag());
        }
        private static final StreamCodec<RegistryFriendlyByteBuf, Discovery> BASE_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Discovery::potion, ByteBufCodecs.INT, Discovery::color,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Discovery::ingredients,
                Effect.CODEC.apply(ByteBufCodecs.list()), Discovery::effects,
                ByteBufCodecs.STRING_UTF8, Discovery::purified, RecipeNotes.CODEC, Discovery::notes, Discovery::new);
        public static final StreamCodec<RegistryFriendlyByteBuf, Discovery> CODEC = StreamCodec.of((buffer, entry) -> {
            BASE_CODEC.encode(buffer, entry);
            ByteBufCodecs.STRING_UTF8.encode(buffer, entry.refinement());
            ByteBufCodecs.COMPOUND_TAG.encode(buffer, entry.essencePoints());
        }, buffer -> {
            var entry = BASE_CODEC.decode(buffer);
            return new Discovery(entry.potion(), entry.color(), entry.ingredients(), entry.effects(), entry.purified(),
                    ByteBufCodecs.STRING_UTF8.decode(buffer), entry.notes(), ByteBufCodecs.COMPOUND_TAG.decode(buffer));
        });
        public boolean modern() { return potion.equals("immersive_alchemy:essence_brew"); }
        public String key() { return modern() ? potion + "|" + ingredients + "|" + effects + "|" + purified
                + (refinement.isEmpty() ? "" : "|" + refinement) : potion; }
        public Component title() {
            return notes.name().isEmpty() ? stack().getHoverName() : Component.literal(notes.name());
        }
        public ItemStack stack() {
            ItemStack stack = potionStack();
            if (!notes.name().isEmpty())
                stack.set(DataComponents.CUSTOM_NAME, Component.literal(notes.name()));
            return stack;
        }
        private ItemStack potionStack() {
            if (!modern()) return AlchemyDefinitions.potion(potion, color);
            if (effects.isEmpty() && !purified.isEmpty()) return AlchemyDefinitions.potion("minecraft:mundane", color);
            ItemStack stack = new ItemStack(net.minecraft.world.item.Items.POTION);
            var resolved = effects.stream().map(e -> new EssenceDefinitions.ResolvedEffect(
                    net.minecraft.resources.ResourceLocation.parse(e.id()), 0, e.amplifier(), e.duration())).toList();
            stack.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                    EssenceDefinitions.contents(resolved, color));
            if (essencePoints.isEmpty()) {
                stack.set(net.minecraft.core.component.DataComponents.ITEM_NAME, Component.translatable("item.immersive_alchemy.essence_potion"));
            } else {
                PotionNames.update(stack, essencePoints);
            }
            return stack;
        }
    }

    private static final String RECIPE_INGREDIENTS = "immersive_alchemy:recipe_ingredients";

    static void attachRecipe(ItemStack stack, List<String> ingredients) {
        var data = stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        ListTag list = new ListTag();
        ingredients.stream().sorted().forEach(id -> list.add(StringTag.valueOf(id)));
        data.put(RECIPE_INGREDIENTS, list);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(data));
    }

    static boolean recordPotion(ServerPlayer player, ItemStack stack) {
        return recordPotion(AlchemyPlatform.playerData(player), stack);
    }

    static boolean recordPotion(CompoundTag journal, ItemStack stack) {
        var data = stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        List<String> ingredients = data.getList(RECIPE_INGREDIENTS, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
        if (ingredients.isEmpty()) return false;
        var contents = stack.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                net.minecraft.world.item.alchemy.PotionContents.EMPTY);
        var effects = new java.util.ArrayList<Effect>();
        contents.getAllEffects().forEach(e -> e.getEffect().unwrapKey().ifPresent(key ->
                effects.add(new Effect(key.location().toString(), e.getAmplifier(), e.getDuration()))));
        effects.sort(java.util.Comparator.comparing(Effect::id));
        return recordPotion(journal, stack, new Discovery("immersive_alchemy:essence_brew", contents.getColor(), ingredients,
                List.copyOf(effects), data.getString(PotionProcessing.PURIFIED_EFFECT), data.getString(PotionProcessing.REFINEMENT),
                new RecipeNotes("", false), data.getCompound(EssenceColor.POINTS)));
    }

    static boolean recordPotion(CompoundTag journal, ItemStack stack, Discovery discovery) {
        if (!stack.has(DataComponents.CUSTOM_NAME)) {
            String name = journal.getCompound(PERSISTED_NBT_TAG).getCompound(KEY)
                    .getCompound(discovery.key()).getString("Name");
            if (!name.isEmpty()) stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        }
        return record(journal, discovery);
    }

    public record Element(String name, int amount) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Element> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Element::name, ByteBufCodecs.VAR_INT, Element::amount, Element::new);
    }

    public record IngredientDiscovery(String item, List<Element> elements, String preparation) {
        public IngredientDiscovery(String item, List<Element> elements) { this(item, elements, ""); }
        public static final StreamCodec<RegistryFriendlyByteBuf, IngredientDiscovery> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, IngredientDiscovery::item,
                Element.CODEC.apply(ByteBufCodecs.list()), IngredientDiscovery::elements, ByteBufCodecs.STRING_UTF8, IngredientDiscovery::preparation, IngredientDiscovery::new);
        public ItemStack stack() { return AlchemyDefinitions.item(item); }
    }

    public static List<IngredientDiscovery> ingredients(ServerPlayer player) {
        return ingredients(AlchemyPlatform.playerData(player));
    }

    static List<IngredientDiscovery> ingredients(CompoundTag data) {
        CompoundTag entries = data.getCompound(PERSISTED_NBT_TAG).getCompound(INGREDIENT_KEY);
        return entries.getAllKeys().stream().sorted().map(id -> {
            CompoundTag elements = entries.getCompound(id);
            return new IngredientDiscovery(id, elements.getAllKeys().stream().filter(name -> elements.contains(name, Tag.TAG_INT)).sorted()
                    .map(name -> new Element(name, elements.getInt(name))).toList(), elements.getString("Preparation").isEmpty() ? "" : "direct");
        }).toList();
    }

    static IngredientDiscovery essenceDiscovery(String id, EssenceDefinitions.Profile profile) {
        return new IngredientDiscovery(id, profile.essences().stream()
                .map(e -> new Element(e.effect().toString(), e.points()))
                .sorted(java.util.Comparator.comparing(Element::name)).toList(), "direct");
    }

    static boolean recordEssences(CompoundTag data, IngredientDiscovery discovery) {
        CompoundTag elements = new CompoundTag();
        discovery.elements().forEach(e -> elements.putInt(e.name(), e.amount()));
        elements.putString("Preparation", discovery.preparation());
        return recordIngredient(data, discovery.item(), elements);
    }

    static boolean recordIngredient(CompoundTag data, String id, AlchemyDefinitions.Ingredient ingredient) {
        CompoundTag elements = new CompoundTag();
        ingredient.attributes().forEach(elements::putInt);
        return recordIngredient(data, id, elements);
    }

    private static boolean recordIngredient(CompoundTag data, String id, CompoundTag elements) {
        CompoundTag persistent = data.getCompound(PERSISTED_NBT_TAG);
        CompoundTag entries = persistent.getCompound(INGREDIENT_KEY);
        if (elements.equals(entries.getCompound(id))) return false;
        entries.put(id, elements);
        persistent.put(INGREDIENT_KEY, entries);
        data.put(PERSISTED_NBT_TAG, persistent);
        return true;
    }

    public static final Discovery LEGACY_HEALING = new Discovery(HEALING, BrewingCauldron.HEALING_COLOR,
            List.of("minecraft:nether_wart", "minecraft:glistering_melon_slice"));

    private GrimoireDiscoveries() {}

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("grimoire")
                .then(Commands.literal("reset").executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    reset(AlchemyPlatform.playerData(player));
                    AlchemyPlatform.sendToPlayer(player, new BrewingNetwork.Journal(read(player), ingredients(player)));
                    context.getSource().sendSuccess(() -> Component.literal("Your grimoire discoveries have been reset."), false);
                    return 1;
                })));
    }

    static void reset(CompoundTag data) {
        CompoundTag persistent = data.getCompound(PERSISTED_NBT_TAG);
        persistent.remove(KEY);
        persistent.remove(INGREDIENT_KEY);
        data.put(PERSISTED_NBT_TAG, persistent);
    }

    public static List<Discovery> read(ServerPlayer player) {
        return read(AlchemyPlatform.playerData(player));
    }

    static List<Discovery> read(CompoundTag data) {
        CompoundTag persistent = data.getCompound(PERSISTED_NBT_TAG);
        CompoundTag discoveries = persistent.getCompound(KEY);
        return discoveries.getAllKeys().stream().sorted().map(id -> {
            if (discoveries.contains(id, Tag.TAG_COMPOUND)) {
                CompoundTag entry = discoveries.getCompound(id);
                ListTag ingredients = entry.getList("Ingredients", Tag.TAG_STRING);
                ListTag effects = entry.getList("Effects", Tag.TAG_COMPOUND);
                return new Discovery(entry.contains("Potion") ? entry.getString("Potion") : id,
                        entry.getInt("Color"), ingredients.stream().map(Tag::getAsString).toList(),
                        effects.stream().map(tag -> (CompoundTag) tag).map(effect -> new Effect(effect.getString("Id"),
                                effect.getInt("Amplifier"), effect.getInt("Duration"))).toList(), entry.getString("Purified"), entry.getString("Refinement"),
                        new RecipeNotes(entry.getString("Name"), entry.getBoolean("Bookmarked")), entry.getCompound("EssencePoints"));
            }
            return HEALING.equals(id) && discoveries.getBoolean(id) ? LEGACY_HEALING : null;
        }).filter(java.util.Objects::nonNull).toList();
    }

    public static boolean record(ServerPlayer player, Discovery discovery) {
        return record(AlchemyPlatform.playerData(player), discovery);
    }

    static boolean record(CompoundTag data, Discovery discovery) {
        CompoundTag persistent = data.getCompound(PERSISTED_NBT_TAG);
        CompoundTag discoveries = persistent.getCompound(KEY);
        if (discoveries.contains(discovery.key())) return false;
        CompoundTag entry = new CompoundTag();
        entry.putInt("Color", discovery.color());
        ListTag ingredients = new ListTag();
        discovery.ingredients().forEach(id -> ingredients.add(StringTag.valueOf(id)));
        entry.put("Ingredients", ingredients);
        entry.putString("Potion", discovery.potion());
        ListTag effects = new ListTag();
        for (Effect effect : discovery.effects()) {
            CompoundTag value = new CompoundTag();
            value.putString("Id", effect.id());
            value.putInt("Amplifier", effect.amplifier());
            value.putInt("Duration", effect.duration());
            effects.add(value);
        }
        entry.put("Effects", effects);
        entry.putString("Purified", discovery.purified());
        entry.putString("Refinement", discovery.refinement());
        if (!discovery.essencePoints().isEmpty()) entry.put("EssencePoints", discovery.essencePoints().copy());
        discoveries.put(discovery.key(), entry);
        persistent.put(KEY, discoveries);
        data.put(PERSISTED_NBT_TAG, persistent);
        return true;
    }

    static boolean editNotes(CompoundTag data, String key, RecipeNotes notes) {
        CompoundTag persistent = data.getCompound(PERSISTED_NBT_TAG);
        CompoundTag discoveries = persistent.getCompound(KEY);
        if (notes.name().length() > 40
                || notes.name().chars().anyMatch(Character::isISOControl)) return false;
        if (HEALING.equals(key) && discoveries.contains(key, Tag.TAG_BYTE) && discoveries.getBoolean(key)) {
            discoveries.remove(key);
            record(data, LEGACY_HEALING);
        }
        if (!discoveries.contains(key, Tag.TAG_COMPOUND)) return false;
        CompoundTag entry = discoveries.getCompound(key);
        entry.putString("Name", notes.name().strip());
        entry.putBoolean("Bookmarked", notes.bookmarked());
        return true;
    }
}
