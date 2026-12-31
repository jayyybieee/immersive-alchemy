package io.github.jayyybieee.immersivealchemy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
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

    }

    public record RecipeNotes(String name, boolean bookmarked) {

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
        void encode(FriendlyByteBuf buffer) {
            buffer.writeUtf(potion);
            buffer.writeInt(color);
            buffer.writeCollection(ingredients, FriendlyByteBuf::writeUtf);
            buffer.writeCollection(effects, (out, effect) -> {
                out.writeUtf(effect.id());
                out.writeVarInt(effect.amplifier());
                out.writeVarInt(effect.duration());
            });
            buffer.writeUtf(purified);
            buffer.writeUtf(refinement);
            buffer.writeUtf(notes.name());
            buffer.writeBoolean(notes.bookmarked());
            buffer.writeNbt(essencePoints);
        }

        static Discovery decode(FriendlyByteBuf buffer) {
            return new Discovery(buffer.readUtf(), buffer.readInt(), buffer.readList(FriendlyByteBuf::readUtf),
                    buffer.readList(in -> new Effect(in.readUtf(), in.readVarInt(), in.readVarInt())),
                    buffer.readUtf(), buffer.readUtf(), new RecipeNotes(buffer.readUtf(40), buffer.readBoolean()),
                    java.util.Objects.requireNonNull(buffer.readNbt()));
        }

        public boolean modern() { return potion.equals("immersive_alchemy:essence_brew"); }
        public String key() { return modern() ? potion + "|" + ingredients + "|" + effects + "|" + purified
                + (refinement.isEmpty() ? "" : "|" + refinement) : potion; }
        public Component title() {
            return notes.name().isEmpty() ? stack().getHoverName() : Component.literal(notes.name());
        }
        public ItemStack stack() {
            ItemStack stack = potionStack();
            if (!notes.name().isEmpty())
                stack.setHoverName(Component.literal(notes.name()));
            return stack;
        }
        private ItemStack potionStack() {
            if (!modern()) return AlchemyDefinitions.potion(potion, color);
            if (effects.isEmpty() && !purified.isEmpty()) return AlchemyDefinitions.potion("minecraft:mundane", color);
            ItemStack stack = new ItemStack(net.minecraft.world.item.Items.POTION);
            var resolved = effects.stream().map(e -> new EssenceDefinitions.ResolvedEffect(
                    new net.minecraft.resources.ResourceLocation(e.id()), 0, e.amplifier(), e.duration())).toList();
            EssenceDefinitions.contents(resolved, color).write(stack);
            if (essencePoints.isEmpty()) {
                PotionContents.setBrewedName(stack, Component.translatable("item.immersive_alchemy.essence_potion"));
            } else {
                PotionNames.update(stack, essencePoints);
            }
            return stack;
        }
    }

    private static final String RECIPE_INGREDIENTS = "immersive_alchemy:recipe_ingredients";

    static void attachRecipe(ItemStack stack, List<String> ingredients) {
        var data = PotionContents.alchemyData(stack);
        ListTag list = new ListTag();
        ingredients.stream().sorted().forEach(id -> list.add(StringTag.valueOf(id)));
        data.put(RECIPE_INGREDIENTS, list);
        PotionContents.setAlchemyData(stack, data);
    }

    static boolean recordPotion(ServerPlayer player, ItemStack stack) {
        return recordPotion(AlchemyPlatform.playerData(player), stack);
    }

    static boolean recordPotion(CompoundTag journal, ItemStack stack) {
        var data = PotionContents.alchemyData(stack);
        List<String> ingredients = data.getList(RECIPE_INGREDIENTS, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
        if (ingredients.isEmpty()) return false;
        var contents = PotionContents.read(stack);
        var effects = new java.util.ArrayList<Effect>();
        for (var effect : contents.getAllEffects()) {
            var id = PotionContents.effectId(effect);
            if (id != null) effects.add(new Effect(id.toString(), effect.getAmplifier(), effect.getDuration()));
        }
        effects.sort(java.util.Comparator.comparing(Effect::id));
        return recordPotion(journal, stack, new Discovery("immersive_alchemy:essence_brew", contents.getColor(), ingredients,
                List.copyOf(effects), data.getString(PotionProcessing.PURIFIED_EFFECT), data.getString(PotionProcessing.REFINEMENT),
                new RecipeNotes("", false), data.getCompound(EssenceColor.POINTS)));
    }

    static boolean recordPotion(CompoundTag journal, ItemStack stack, Discovery discovery) {
        if (!stack.hasCustomHoverName()) {
            String name = journal.getCompound(PERSISTED_NBT_TAG).getCompound(KEY)
                    .getCompound(discovery.key()).getString("Name");
            if (!name.isEmpty()) stack.setHoverName(Component.literal(name));
        }
        return record(journal, discovery);
    }

    public record Element(String name, int amount) {

    }

    public record IngredientDiscovery(String item, List<Element> elements, String preparation) {
        public IngredientDiscovery(String item, List<Element> elements) { this(item, elements, ""); }
        void encode(FriendlyByteBuf buffer) {
            buffer.writeUtf(item);
            buffer.writeCollection(elements, (out, element) -> {
                out.writeUtf(element.name());
                out.writeVarInt(element.amount());
            });
            buffer.writeUtf(preparation);
        }

        static IngredientDiscovery decode(FriendlyByteBuf buffer) {
            return new IngredientDiscovery(buffer.readUtf(),
                    buffer.readList(in -> new Element(in.readUtf(), in.readVarInt())), buffer.readUtf());
        }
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
