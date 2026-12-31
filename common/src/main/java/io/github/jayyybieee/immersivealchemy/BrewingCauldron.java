package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.ArrayList;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

public final class BrewingCauldron extends BlockEntity {
    public static final int STIRS_REQUIRED = 32;
    public static final int DROP_TICKS = 8;
    public static final int POUR_TICKS = 20;
    public static final int BUCKET_POUR_TICKS = 26;
    public static final int SEAL_TICKS = 12;
    public static final int MAX_SPOON_RADIUS = 22;
    public static final int HEALING_COLOR = 0xe64e73;
    public static final int HEAT_TICKS = 60;
    private static final float TRAVEL_PER_PROGRESS = 0.22f;
    private int stage;
    private int ingredientCount;
    private String thirdIngredient = "";
    private int thirdPigment;
    private long thirdAdded = Long.MIN_VALUE;
    private int thirdDropX, thirdDropZ, thirdLandX, thirdLandZ;
    private List<EssenceDefinitions.ResolvedEffect> effects = List.of();
    private ResourceLocation primaryEssence;
    private ResourceLocation bottledEssence;
    private ItemStack purifiedBottle = ItemStack.EMPTY;
    private long purifiedAt = Long.MIN_VALUE;
    private int removedEssenceColor;
    private int progress;
    private final int[] previousIngredientProgress = new int[3];
    private boolean stirringPose;
    private int spoonAngle;
    private int spoonRadius = 15;
    private ItemStack spoon = ItemStack.EMPTY;
    private long lastStir = Long.MIN_VALUE;
    private long lastPose = Long.MIN_VALUE;
    private String firstIngredient = "minecraft:nether_wart", secondIngredient = "minecraft:glistering_melon_slice";
    private int firstPigment = 0xa13b77, secondPigment = 0xf0ac4b;
    private AlchemyDefinitions.Result result = AlchemyDefinitions.HEALING;
    private long wartAdded = Long.MIN_VALUE;
    private long melonAdded = Long.MIN_VALUE;
    private long pourStarted = Long.MIN_VALUE;
    private int pourWater;
    private long bucketPouredAt = Long.MIN_VALUE;
    private int bucketFrom, bucketAngle, bucketX = 50, bucketZ = 50;
    private int bottleX = 50, bottleZ = 50;
    private int toolAngle;
    private boolean unsealedBottle;
    private long sealedAt = Long.MIN_VALUE;
    private int wartDropX = 36;
    private int wartDropZ = 44;
    private int melonDropX = 64;
    private int melonDropZ = 56;
    private int wartLandX = 36, wartLandZ = 44, melonLandX = 64, melonLandZ = 56;
    private float stirTravel;
    private long heatedSince = Long.MIN_VALUE;
    private long readySince = Long.MIN_VALUE;

    public BrewingCauldron(BlockPos pos, BlockState state) {
        this(ImmersiveAlchemy.BREW.get(), pos, state);
    }

    BrewingCauldron(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    public ItemStack firstIngredient() { return AlchemyDefinitions.item(firstIngredient); }
    public ItemStack secondIngredient() { return AlchemyDefinitions.item(secondIngredient); }
    public int firstPigment() { return firstPigment; }
    public int secondPigment() { return secondPigment; }
    public int ingredientCount() { return ingredientCount; }
    public ItemStack thirdIngredient() { return AlchemyDefinitions.item(thirdIngredient); }
    public int thirdPigment() { return thirdPigment; }
    public long thirdAdded() { return thirdAdded; }
    public float thirdDropX() { return thirdDropX / 100f; }
    public float thirdDropZ() { return thirdDropZ / 100f; }
    public float thirdLandX() { return thirdLandX / 100f; }
    public float thirdLandZ() { return thirdLandZ / 100f; }
    public boolean essenceBatch() { return !effects.isEmpty(); }
    public List<EssenceDefinitions.ResolvedEffect> resolvedEffects() { return effects; }
    public boolean extractionReady() { return ready() && essenceBatch() && ingredientCount == 1 && !batchLocked(); }
    public boolean batchLocked() { return stage != 0 && pourStarted != Long.MIN_VALUE; }
    public ResourceLocation bottledEssence() { return bottledEssence; }
    public boolean canPurifyBottle() {
        return unsealedBottle && !pouring() && essenceBatch() && bottledEssence == null && purifiedBottle.isEmpty();
    }

    public boolean canPurifyBottleWith(ResourceLocation effect) {
        return canPurifyBottle() && effects.stream().anyMatch(entry -> entry.effect().equals(effect));
    }

    boolean purifyBottle(ResourceLocation effect, long time) {
        if (!canPurifyBottle() || effect == null) return false;
        ItemStack output = PotionProcessing.purify(resultStack(), effect);
        if (output.isEmpty()) return false;
        purifiedBottle = output;
        purifiedAt = time;
        removedEssenceColor = essenceColor(effect);
        update();
        return true;
    }

    ItemStack bottledPotion() { return purifiedBottle.isEmpty() ? resultStack() : purifiedBottle.copy(); }
    public long purifiedAt() { return purifiedAt; }
    public int removedEssenceColor() { return removedEssenceColor; }
    public int bottleColor() {
        if (bottledEssence != null) return essenceColor(bottledEssence);
        var contents = purifiedBottle.get(DataComponents.POTION_CONTENTS);
        return contents == null ? resultColor() : contents.getColor();
    }

    private int essenceColor(ResourceLocation effect) {
        return BuiltInRegistries.MOB_EFFECT.getHolder(effect).map(holder -> holder.value().getColor()).orElse(resultColor());
    }

    public boolean canAddIngredients() {
        return !batchLocked() && !pouring() && !unsealedBottle
                && (stage == 0 || ingredientCount < 3 && (essenceBatch() || !ready()));
    }

    public ResourceLocation primaryEssence() { return primaryEssence == null ? effects.getFirst().effect() : primaryEssence; }

    public GrimoireDiscoveries.IngredientDiscovery extractDiscovery() {
        return new GrimoireDiscoveries.IngredientDiscovery(firstIngredient, effects.stream()
                .map(effect -> new GrimoireDiscoveries.Element(effect.effect().toString(), effect.points())).toList(), "direct");
    }
    public int resultColor() { return result.color(); }
    public AlchemyDefinitions.Result result() { return result; }
    public ItemStack resultStack() {
        if (!essenceBatch()) return AlchemyDefinitions.potion(result.potion(), result.color());
        ItemStack stack = new ItemStack(Items.POTION);
        stack.set(DataComponents.POTION_CONTENTS, EssenceDefinitions.contents(effects, resultColor()));
        var data = new CompoundTag();
        var points = EssenceColor.points(effects);
        data.put(EssenceColor.POINTS, points);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        PotionNames.update(stack, points);
        return stack;
    }
    public List<String> ingredientIds() { return List.of(firstIngredient, secondIngredient, thirdIngredient).subList(0, ingredientCount); }
    public int stage() { return stage; }
    public int progress() { return progress; }
    public int previousIngredientProgress(int slot) { return previousIngredientProgress[slot]; }
    public boolean stirringPose() { return stirringPose; }
    public int spoonAngle() { return spoonAngle; }
    public long spoonMovedAt() { return lastPose; }
    public float spoonRadius() { return spoonRadius / 100f; }
    public ItemStack spoon() { return spoon; }
    public boolean hasSpoon() { return !spoon.isEmpty(); }
    public long wartAdded() { return wartAdded; }
    public long melonAdded() { return melonAdded; }
    public long pourStarted() { return pourStarted; }
    public int pourWater() { return pourWater; }
    public long bucketPouredAt() { return bucketPouredAt; }
    public int bucketFrom() { return bucketFrom; }
    public int bucketAngle() { return bucketAngle; }
    public float bucketX() { return bucketX / 100f; }
    public float bucketZ() { return bucketZ / 100f; }
    public boolean bucketPouring() { return elapsed(bucketPouredAt) < BUCKET_POUR_TICKS; }

    void recordBucketPour(int from, int angle, int x, int z) {
        bucketPouredAt = level.getGameTime();
        bucketFrom = Math.clamp(from, 0, 2);
        bucketAngle = Math.floorMod(angle, 360);
        bucketX = Math.clamp(x, 24, 76);
        bucketZ = Math.clamp(z, 24, 76);
        update();
    }
    public float bottleX() { return bottleX / 100f; }
    public float bottleZ() { return bottleZ / 100f; }
    public int toolAngle() { return toolAngle; }
    public boolean unsealedBottle() { return unsealedBottle; }
    public long sealedAt() { return sealedAt; }

    public boolean sealBottle() {
        if (!unsealedBottle || pouring()) return false;
        unsealedBottle = false;
        sealedAt = level.getGameTime();
        update();
        return true;
    }
    public float wartDropX() { return wartDropX / 100f; }
    public float wartDropZ() { return wartDropZ / 100f; }
    public float melonDropX() { return melonDropX / 100f; }
    public float melonDropZ() { return melonDropZ / 100f; }
    public float wartLandX() { return wartLandX / 100f; }
    public float wartLandZ() { return wartLandZ / 100f; }
    public float melonLandX() { return melonLandX / 100f; }
    public float melonLandZ() { return melonLandZ / 100f; }
    public long readySince() { return readySince; }

    public float heat() {
        if (!BrewingCauldronBlock.isLit(getBlockState()) || BrewingCauldronBlock.waterLevel(getBlockState()) == 0 || heatedSince == Long.MIN_VALUE) return 0;
        return Math.clamp(elapsed(heatedSince) / (float) HEAT_TICKS, 0, 1);
    }

    public boolean boiling() { return heat() >= 1; }

    public void startHeating() {
        heatedSince = BrewingCauldronBlock.waterLevel(getBlockState()) > 0 ? level.getGameTime() : Long.MIN_VALUE;
        update();
    }

    public void stopHeating() {
        heatedSince = Long.MIN_VALUE;
        update();
    }

    public boolean pouring() { return elapsed(pourStarted) < POUR_TICKS; }

    private long elapsed(long started) {
        return level == null || started == Long.MIN_VALUE ? Long.MAX_VALUE : Math.max(0, level.getGameTime() - started);
    }

    public void placeSpoon(ItemStack stack) {
        spoon = stack.copyWithCount(1);
        update();
    }

    public ItemStack removeSpoon() {
        ItemStack result = spoon;
        spoon = ItemStack.EMPTY;
        update();
        return result;
    }

    public boolean addIngredient(ItemStack stack, int x, int z, int landX, int landZ) {
        if (!canAddIngredients()) return false;
        if (stage != 0 && !essenceBatch()) {
            AlchemyDefinitions.Ingredient legacy = AlchemyDefinitions.ingredient(stack);
            if (stage != 1 || legacy == null) return false;
            secondIngredient = AlchemyDefinitions.id(stack.getItem());
            secondPigment = legacy.color();
            result = AlchemyDefinitions.resolve(firstIngredient(), stack);
            ingredientCount = 2;
            stage = 2;
            melonDropX = Math.clamp(x, -75, 175);
            melonDropZ = Math.clamp(z, -75, 175);
            melonLandX = Math.clamp(landX, 24, 76);
            melonLandZ = Math.clamp(landZ, 24, 76);
            melonAdded = level.getGameTime();
            update();
            return true;
        }
        EssenceDefinitions.Profile profile = EssenceDefinitions.profile(stack);
        if (profile == null) return false;
        List<ItemStack> ingredients = new ArrayList<>();
        if (stage != 0) ingredientIds().forEach(id -> ingredients.add(AlchemyDefinitions.item(id)));
        ingredients.add(stack);
        List<EssenceDefinitions.ResolvedEffect> next;
        try {
            next = EssenceDefinitions.extend(ingredients, stage == 0 ? List.of() : effects);
        } catch (IllegalArgumentException exception) {
            return false;
        }
        if (stage == 0) {
            ingredientCount = 0;
            primaryEssence = profile.primary().effect();
            bottledEssence = null;
            java.util.Arrays.fill(previousIngredientProgress, 0);
            melonAdded = thirdAdded = Long.MIN_VALUE;
            pourStarted = readySince = Long.MIN_VALUE;
        }
        String id = AlchemyDefinitions.id(stack.getItem());
        x = Math.clamp(x, -75, 175);
        z = Math.clamp(z, -75, 175);
        landX = Math.clamp(landX, 24, 76);
        landZ = Math.clamp(landZ, 24, 76);
        long now = level.getGameTime();
        for (int slot = 0; slot < ingredientCount; slot++) {
            previousIngredientProgress[slot] = Math.max(previousIngredientProgress[slot], progress);
        }
        switch (ingredientCount++) {
            case 0 -> {
                firstIngredient = id; firstPigment = profile.color(); wartAdded = now;
                wartDropX = x; wartDropZ = z; wartLandX = landX; wartLandZ = landZ;
            }
            case 1 -> {
                secondIngredient = id; secondPigment = profile.color(); melonAdded = now;
                melonDropX = x; melonDropZ = z; melonLandX = landX; melonLandZ = landZ;
            }
            case 2 -> {
                thirdIngredient = id; thirdPigment = profile.color(); thirdAdded = now;
                thirdDropX = x; thirdDropZ = z; thirdLandX = landX; thirdLandZ = landZ;
            }
        }
        effects = next;
        result = new AlchemyDefinitions.Result("immersive_alchemy:essence_brew", EssenceDefinitions.contents(effects).getColor(), false);
        stage = ingredientCount == 1 ? 1 : 2;
        progress = 0;
        readySince = Long.MIN_VALUE;
        stirTravel = 0;
        update();
        return true;
    }

    public void stir(int x, int z, boolean advance) {
        if (!(level instanceof ServerLevel server) || !hasSpoon() || unsealedBottle || pouring() || BrewingCauldronBlock.waterLevel(getBlockState()) == 0) return;
        long tick = server.getGameTime();
        if (lastPose == tick) {
            if (!advance && stirringPose) {
                stirringPose = false;
                update();
            }
            return;
        }
        lastPose = tick;
        stirringPose = advance;
        double radians = Math.toRadians(spoonAngle);
        double oldX = Math.cos(radians) * spoonRadius / 100;
        double oldZ = Math.sin(radians) * spoonRadius / 100;
        double radius = Math.min(MAX_SPOON_RADIUS, Math.hypot(x, z));
        double angle = Math.atan2(z, x);
        double nextX = Math.cos(angle) * radius / 100;
        double nextZ = Math.sin(angle) * radius / 100;
        spoonAngle = Math.floorMod((int)Math.round(Math.toDegrees(angle)), 360);
        spoonRadius = (int)Math.round(radius);

        if (advance && boiling() && stage >= 1 && (essenceBatch() || stage == 2) && !ready() && elapsed(Math.max(wartAdded, Math.max(melonAdded, thirdAdded))) >= DROP_TICKS
                && (lastStir == Long.MIN_VALUE || tick - lastStir >= 2)) {
            lastStir = tick;
            stirTravel += (float)Math.min(0.22, Math.hypot(nextX - oldX, nextZ - oldZ));
            int previousProgress = progress;
            while (stirTravel >= TRAVEL_PER_PROGRESS && progress < STIRS_REQUIRED) {
                stirTravel -= TRAVEL_PER_PROGRESS;
                progress++;
            }
            if (progress == STIRS_REQUIRED && previousProgress != STIRS_REQUIRED) {
                stage = 2;
                readySince = tick;
                server.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.85f, 1.2f);
            }
        }
        update();
    }

    public boolean ready() { return stage != 0 && progress == STIRS_REQUIRED; }

    void fillBottle(int water, int angle, int x, int z, ResourceLocation extract, long time) {
        if (!batchLocked()) bottledEssence = extract;
        purifiedBottle = ItemStack.EMPTY;
        purifiedAt = Long.MIN_VALUE;
        stage = essenceBatch() && water > 1 ? 2 : 0;
        if (stage == 0) progress = 0;
        pourStarted = time;
        bottleX = x;
        bottleZ = z;
        toolAngle = Math.floorMod(angle, 360);
        pourWater = water;
        unsealedBottle = true;
        sealedAt = Long.MIN_VALUE;
        lastStir = Long.MIN_VALUE;
        stirTravel = 0;
        if (stage == 0) readySince = Long.MIN_VALUE;
        if (water <= 1) heatedSince = Long.MIN_VALUE;
        update();
    }

    private void update() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Stage", stage);
        tag.putInt("IngredientCount", ingredientCount);
        tag.putString("ThirdIngredient", thirdIngredient);
        tag.putInt("ThirdPigment", thirdPigment);
        tag.putLong("ThirdAdded", thirdAdded);
        tag.putInt("ThirdDropX", thirdDropX);
        tag.putInt("ThirdDropZ", thirdDropZ);
        tag.putInt("ThirdLandX", thirdLandX);
        tag.putInt("ThirdLandZ", thirdLandZ);
        ListTag resolved = new ListTag();
        for (var effect : effects) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Effect", effect.effect().toString());
            entry.putInt("Points", effect.points());
            entry.putInt("Amplifier", effect.amplifier());
            entry.putInt("Duration", effect.duration());
            resolved.add(entry);
        }
        tag.put("Effects", resolved);
        if (primaryEssence != null) tag.putString("PrimaryEssence", primaryEssence.toString());
        if (bottledEssence != null) tag.putString("BottledEssence", bottledEssence.toString());
        if (!purifiedBottle.isEmpty()) {
            tag.put("PurifiedBottle", purifiedBottle.saveOptional(registries));
            tag.putLong("PurifiedAt", purifiedAt);
            tag.putInt("RemovedEssenceColor", removedEssenceColor);
        }
        tag.putString("FirstIngredient", firstIngredient);
        tag.putString("SecondIngredient", secondIngredient);
        tag.putInt("FirstPigment", firstPigment);
        tag.putInt("SecondPigment", secondPigment);
        tag.putString("ResultPotion", result.potion());
        tag.putInt("ResultColor", result.color());
        tag.putBoolean("ResultDiscovered", result.discovered());
        tag.putInt("Progress", progress);
        tag.putIntArray("PreviousIngredientProgress", previousIngredientProgress);
        tag.putBoolean("StirringPose", stirringPose);
        tag.putInt("SpoonAngle", spoonAngle);
        tag.putInt("SpoonRadius", spoonRadius);
        tag.putLong("LastStir", lastStir);
        tag.putLong("LastPose", lastPose);
        tag.putLong("WartAdded", wartAdded);
        tag.putLong("MelonAdded", melonAdded);
        tag.putLong("PourStarted", pourStarted);
        tag.putInt("PourWater", pourWater);
        tag.putLong("BucketPouredAt", bucketPouredAt);
        tag.putInt("BucketFrom", bucketFrom);
        tag.putInt("BucketAngle", bucketAngle);
        tag.putInt("BucketX", bucketX);
        tag.putInt("BucketZ", bucketZ);
        tag.putInt("BottleX", bottleX);
        tag.putInt("BottleZ", bottleZ);
        tag.putInt("ToolAngle", toolAngle);
        tag.putBoolean("UnsealedBottle", unsealedBottle);
        tag.putLong("SealedAt", sealedAt);
        tag.putInt("WartDropX", wartDropX);
        tag.putInt("WartDropZ", wartDropZ);
        tag.putInt("MelonDropX", melonDropX);
        tag.putInt("MelonDropZ", melonDropZ);
        tag.putInt("WartLandX", wartLandX);
        tag.putInt("WartLandZ", wartLandZ);
        tag.putInt("MelonLandX", melonLandX);
        tag.putInt("MelonLandZ", melonLandZ);
        tag.putFloat("StirTravel", stirTravel);
        tag.putLong("HeatedSince", heatedSince);
        tag.putLong("ReadySince", readySince);
        tag.put("Spoon", spoon.saveOptional(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // Restore unfinished ladle transfers from older saves to a completed brew.
        stage = Math.clamp(tag.getInt("Stage"), 0, 2);
        ingredientCount = tag.contains("IngredientCount") ? Math.clamp(tag.getInt("IngredientCount"), 0, 3)
                : stage == 1 ? 1 : stage >= 2 || tag.getBoolean("UnsealedBottle") ? 2 : 0;
        thirdIngredient = tag.getString("ThirdIngredient");
        thirdPigment = tag.getInt("ThirdPigment");
        thirdAdded = readTime(tag, "ThirdAdded");
        thirdDropX = readDrop(tag, "ThirdDropX", 50);
        thirdDropZ = readDrop(tag, "ThirdDropZ", 50);
        thirdLandX = readLanding(tag, "ThirdLandX", 50);
        thirdLandZ = readLanding(tag, "ThirdLandZ", 50);
        List<EssenceDefinitions.ResolvedEffect> loaded = new ArrayList<>();
        for (Tag value : tag.getList("Effects", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            ResourceLocation id = ResourceLocation.tryParse(entry.getString("Effect"));
            if (id != null) loaded.add(new EssenceDefinitions.ResolvedEffect(id, entry.getInt("Points"),
                    entry.getInt("Amplifier"), entry.getInt("Duration")));
        }
        effects = List.copyOf(loaded);
        firstIngredient = tag.contains("FirstIngredient") ? tag.getString("FirstIngredient") : "minecraft:nether_wart";
        primaryEssence = tag.contains("PrimaryEssence") ? ResourceLocation.tryParse(tag.getString("PrimaryEssence")) : null;
        if (primaryEssence == null && ingredientCount == 1 && essenceBatch()) {
            var current = EssenceDefinitions.profile(firstIngredient());
            if (current != null && effects.stream().anyMatch(effect -> effect.effect().equals(current.primary().effect())))
                primaryEssence = current.primary().effect();
        }
        bottledEssence = tag.contains("BottledEssence") ? ResourceLocation.tryParse(tag.getString("BottledEssence")) : null;
        purifiedBottle = ItemStack.parseOptional(registries, tag.getCompound("PurifiedBottle"));
        purifiedAt = readTime(tag, "PurifiedAt");
        removedEssenceColor = tag.getInt("RemovedEssenceColor");
        secondIngredient = tag.contains("SecondIngredient") ? tag.getString("SecondIngredient") : "minecraft:glistering_melon_slice";
        firstPigment = tag.contains("FirstPigment") ? tag.getInt("FirstPigment") : 0xa13b77;
        secondPigment = tag.contains("SecondPigment") ? tag.getInt("SecondPigment") : 0xf0ac4b;
        result = tag.contains("ResultPotion") ? new AlchemyDefinitions.Result(tag.getString("ResultPotion"),
                tag.getInt("ResultColor"), tag.getBoolean("ResultDiscovered")) : AlchemyDefinitions.HEALING;
        progress = Math.clamp(tag.getInt("Progress"), 0, STIRS_REQUIRED);
        int[] previous = tag.getIntArray("PreviousIngredientProgress");
        for (int slot = 0; slot < previousIngredientProgress.length; slot++) {
            previousIngredientProgress[slot] = slot < previous.length ? Math.clamp(previous[slot], 0, STIRS_REQUIRED) : 0;
        }
        stirringPose = tag.getBoolean("StirringPose");
        spoonAngle = Math.floorMod(tag.getInt("SpoonAngle"), 360);
        spoonRadius = tag.contains("SpoonRadius") ? Math.clamp(tag.getInt("SpoonRadius"), 0, MAX_SPOON_RADIUS) : 15;
        lastStir = readTime(tag, "LastStir");
        lastPose = readTime(tag, "LastPose");
        wartAdded = readTime(tag, "WartAdded");
        melonAdded = readTime(tag, "MelonAdded");
        pourStarted = readTime(tag, "PourStarted");
        pourWater = Math.clamp(tag.getInt("PourWater"), 0, 3);
        bucketPouredAt = readTime(tag, "BucketPouredAt");
        bucketFrom = Math.clamp(tag.getInt("BucketFrom"), 0, 2);
        bucketAngle = Math.floorMod(tag.getInt("BucketAngle"), 360);
        bucketX = readLanding(tag, "BucketX", 50);
        bucketZ = readLanding(tag, "BucketZ", 50);
        bottleX = tag.contains("BottleX") ? Math.clamp(tag.getInt("BottleX"), 13, 87) : 50;
        bottleZ = tag.contains("BottleZ") ? Math.clamp(tag.getInt("BottleZ"), 13, 87) : 50;
        toolAngle = Math.floorMod(tag.getInt("ToolAngle"), 360);
        unsealedBottle = tag.getBoolean("UnsealedBottle");
        sealedAt = readTime(tag, "SealedAt");
        wartDropX = readDrop(tag, "WartDropX", 36);
        wartDropZ = readDrop(tag, "WartDropZ", 44);
        melonDropX = readDrop(tag, "MelonDropX", 64);
        melonDropZ = readDrop(tag, "MelonDropZ", 56);
        wartLandX = readLanding(tag, "WartLandX", wartDropX);
        wartLandZ = readLanding(tag, "WartLandZ", wartDropZ);
        melonLandX = readLanding(tag, "MelonLandX", melonDropX);
        melonLandZ = readLanding(tag, "MelonLandZ", melonDropZ);
        stirTravel = Math.clamp(tag.getFloat("StirTravel"), 0, TRAVEL_PER_PROGRESS);
        heatedSince = readTime(tag, "HeatedSince");
        readySince = readTime(tag, "ReadySince");
        spoon = ItemStack.parseOptional(registries, tag.getCompound("Spoon"));
    }

    private static long readTime(CompoundTag tag, String key) {
        return tag.contains(key) ? tag.getLong(key) : Long.MIN_VALUE;
    }

    private static int readDrop(CompoundTag tag, String key, int fallback) {
        return tag.contains(key) ? Math.clamp(tag.getInt(key), -75, 175) : fallback;
    }

    private static int readLanding(CompoundTag tag, String key, int fallback) {
        return Math.clamp(tag.contains(key) ? tag.getInt(key) : fallback, 24, 76);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
