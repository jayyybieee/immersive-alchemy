package io.github.jayyybieee.immersivealchemy;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

public final class BrewingCauldronBlock extends AbstractCauldronBlock implements EntityBlock {
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 3);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final MapCodec<BrewingCauldronBlock> CODEC = simpleCodec(BrewingCauldronBlock::new);

    public BrewingCauldronBlock(Properties properties) {
        super(properties, CauldronInteraction.EMPTY);
        registerDefaultState(stateDefinition.any().setValue(LEVEL, 0).setValue(LIT, false));
    }

    @Override public MapCodec<BrewingCauldronBlock> codec() { return CODEC; }
    @Override public boolean isFull(BlockState state) { return state.getValue(LEVEL) == 3; }
    @Override protected double getContentHeight(BlockState state) { return state.getValue(LEVEL) == 0 ? 0 : (6 + state.getValue(LEVEL) * 3) / 16.0; }
    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) { return state.getValue(LEVEL); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LEVEL, LIT); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new BrewingCauldron(pos, state); }

    public static boolean isStation(BlockState state) {
        return state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON) || state.is(ImmersiveAlchemy.BREWING_CAULDRON.get());
    }

    public static int waterLevel(BlockState state) {
        if (state.is(Blocks.WATER_CAULDRON)) return state.getValue(LayeredCauldronBlock.LEVEL);
        if (state.is(ImmersiveAlchemy.BREWING_CAULDRON.get())) return state.getValue(LEVEL);
        return 0;
    }

    public static boolean isLit(BlockState state) {
        return state.is(ImmersiveAlchemy.BREWING_CAULDRON.get()) && state.getValue(LIT);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!level.isClientSide && !state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof BrewingCauldron brew) {
            if (brew.hasSpoon()) Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, brew.spoon().copy());
            if (brew.unsealedBottle()) Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(Items.GLASS_BOTTLE));
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof BrewingCauldron brew && brew.stage() == 0 && !brew.hasSpoon() && !brew.pouring() && !brew.unsealedBottle() && !isLit(state)) {
            if (brew.bucketPouring()) {
                level.scheduleTick(pos, this, BrewingCauldron.BUCKET_POUR_TICKS);
                return;
            }
            restoreVanilla(level, pos, waterLevel(state));
            return;
        }
        super.tick(state, level, pos, random);
    }

    public static InteractionResult interact(Player entity, Level level, InteractionHand hand, BlockHitResult hitResult) {
        BlockPos pos = hitResult.getBlockPos();
        BlockState state = level.getBlockState(pos);
        ItemStack held = entity.getItemInHand(hand);
        boolean active = state.is(ImmersiveAlchemy.BREWING_CAULDRON.get());
        if (entity.isSpectator() || !isStation(state)) return InteractionResult.PASS;
        ItemStack modifier = entity.getOffhandItem();
        if (hand == InteractionHand.MAIN_HAND && PotionProcessing.isPotion(held)
                && EssenceExtract.effect(modifier) == null && PotionProcessing.isModifier(modifier)
                && !(level.getBlockEntity(pos) instanceof BrewingCauldron brew && (brew.pouring() || brew.unsealedBottle()))) {
            if (entity instanceof ServerPlayer player) processFinishedBottle(player, pos, held, modifier);
            return InteractionResult.SUCCESS;
        }
        if (!active && !held.isEmpty() && !held.is(ImmersiveAlchemy.SPOON.get()) && EssenceDefinitions.profile(held) == null && !held.is(Items.FLINT_AND_STEEL)) return InteractionResult.PASS;

        if (!(entity instanceof ServerPlayer player)) return InteractionResult.SUCCESS;

        if (held.is(Items.FLINT_AND_STEEL) && player.isShiftKeyDown() && isLit(state)) {
            if (level.getBlockEntity(pos) instanceof BrewingCauldron brew) {
                if (brew.stage() == 0 && !brew.hasSpoon() && !brew.pouring() && !brew.unsealedBottle()) restoreVanilla(level, pos, waterLevel(state));
                else {
                    level.setBlockAndUpdate(pos, state.setValue(LIT, false));
                    brew.stopHeating();
                }
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6f, 1.0f);
            }
            return InteractionResult.SUCCESS;
        }

        if (player.isShiftKeyDown() && held.isEmpty() && level.getBlockEntity(pos) instanceof BrewingCauldron brew) {
            if (brew.pouring() || brew.unsealedBottle()) return InteractionResult.SUCCESS;
            if (brew.hasSpoon()) {
                give(player, brew.removeSpoon());
                if (brew.stage() == 0 && !isLit(state)) restoreVanilla(level, pos, waterLevel(state));
            } else {
                restoreVanilla(level, pos, 0);
            }
            return InteractionResult.SUCCESS;
        }

        if (held.isEmpty() || held.is(ImmersiveAlchemy.SPOON.get())) {
            if (held.is(ImmersiveAlchemy.SPOON.get())) apply(player, pos, BrewingAction.SPOON, held, 50, 50, 50, 50);
            openFocus(player, pos);
            return InteractionResult.SUCCESS;
        }
        BrewingAction action = BrewingAction.forStack(held, awaitingLegacyIngredient(level, pos));
        if (action != null) {
            var hit = hitResult.getLocation();
            int x = (int)Math.round((hit.x - pos.getX()) * 100);
            int z = (int)Math.round((hit.z - pos.getZ()) * 100);
            apply(player, pos, action, held, x, z, x, z);
        }
        return InteractionResult.SUCCESS;
    }

    public static void useFromInventory(ServerPlayer player, BlockPos pos, BrewingAction action, int x, int z, int landX, int landZ) {
        ItemStack stack = action.find(player.getInventory());
        if (!stack.isEmpty()) apply(player, pos, action, stack, x, z, landX, landZ);
    }

    private static void apply(ServerPlayer player, BlockPos pos, BrewingAction action, ItemStack stack, int x, int z, int landX, int landZ) {
        Level level = player.level();
        BlockState state = level.getBlockState(pos);
        if (!isStation(state) || !action.matches(stack)) return;
        int water = waterLevel(state);
        BrewingCauldron brew = level.getBlockEntity(pos) instanceof BrewingCauldron existing ? existing : null;
        int stage = brew == null ? 0 : brew.stage();
        if (brew != null && (brew.pouring() || brew.unsealedBottle())) return;

        if (action == BrewingAction.IGNITE && !isLit(state)) {
            brew = activate(level, pos, water);
            if (brew != null) {
                level.setBlockAndUpdate(pos, brew.getBlockState().setValue(LIT, true));
                brew.startHeating();
                stack.hurtAndBreak(1, player.serverLevel(), player, item -> {});
                player.getInventory().setChanged();
                level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8f, 1.0f);
            }
        } else if (action == BrewingAction.SPOON && (brew == null || !brew.hasSpoon())) {
            brew = activate(level, pos, water);
            if (brew != null) {
                brew.placeSpoon(stack);
                consume(player, stack);
                level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6f, 1.2f);
            }
        } else if ((action == BrewingAction.WATER_BUCKET || action == BrewingAction.WATER_BOTTLE) && stage == 0 && water < 3) {
            int filled = action == BrewingAction.WATER_BUCKET ? 3 : water + 1;
            boolean bucket = action == BrewingAction.WATER_BUCKET;
            if (bucket && brew == null) {
                brew = activate(level, pos, water);
                if (brew == null) return;
            }
            if (brew != null) {
                level.setBlockAndUpdate(pos, brew.getBlockState().setValue(LEVEL, filled));
                if (isLit(state)) brew.startHeating();
                if (bucket) {
                    // Match the station camera's cardinal side without trusting a client angle.
                    var offset = player.position().subtract(net.minecraft.world.phys.Vec3.atCenterOf(pos));
                    int angle = Math.abs(offset.x) > Math.abs(offset.z)
                            ? (offset.x > 0 ? 270 : 90) : (offset.z > 0 ? 0 : 180);
                    brew.recordBucketPour(water, angle, landX, landZ);
                    if (!brew.hasSpoon() && !isLit(brew.getBlockState()))
                        level.scheduleTick(pos, brew.getBlockState().getBlock(), BrewingCauldron.BUCKET_POUR_TICKS);
                }
            } else restoreVanilla(level, pos, filled);
            if (!player.getAbilities().instabuild) {
                consume(player, stack);
                give(player, new ItemStack(action == BrewingAction.WATER_BUCKET ? Items.BUCKET : Items.GLASS_BOTTLE));
            }
            level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.75f, 1.0f);
        } else if (action.isIngredient() && stage < 3 && (water == 3 || water > 0 && stage == 1 && brew != null && !brew.essenceBatch())) {
            brew = activate(level, pos, water);
            if (brew != null) {
                if (brew.addIngredient(stack, x, z, landX, landZ)) consume(player, stack);
            }
        } else if (action == BrewingAction.BOTTLE && stage >= 2 && brew != null && brew.ready()) {
            openFocus(player, pos);
        }
    }

    private static boolean awaitingLegacyIngredient(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof BrewingCauldron brew && brew.stage() == 1 && !brew.essenceBatch();
    }

    private static void openFocus(ServerPlayer player, BlockPos pos) {
        List<String> ingredients = awaitingLegacyIngredient(player.level(), pos)
                ? AlchemyDefinitions.ingredientIds() : EssenceDefinitions.ingredientIds();
        AlchemyPlatform.sendToPlayer(player, new BrewingNetwork.Focus(pos, GrimoireDiscoveries.read(player), ingredients,
                GrimoireDiscoveries.ingredients(player)));
    }

    public static void fillBottle(ServerPlayer player, BlockPos pos, int angle, int x, int z, String requestedEssence) {
        if (!(player.level().getBlockEntity(pos) instanceof BrewingCauldron brew)
                || brew.pouring() || brew.unsealedBottle() || !brew.ready() || brew.stage() != 2
                || x < 13 || x > 87 || z < 13 || z > 87) return;
        ItemStack bottle = BrewingAction.BOTTLE.find(player.getInventory());
        BlockState state = brew.getBlockState();
        int water = waterLevel(state);
        if (bottle.isEmpty() || water == 0) return;
        ResourceLocation extract = null;
        if (brew.extractionReady()) {
            var discovery = brew.extractDiscovery();
            extract = IngredientResearch.selectEssence(discovery, brew.primaryEssence(),
                    GrimoireDiscoveries.ingredients(player).contains(discovery), requestedEssence);
        }
        brew.fillBottle(water, angle, x, z, extract, player.level().getGameTime());
        player.level().setBlockAndUpdate(pos, state.setValue(LEVEL, water - 1));
        consume(player, bottle);
    }
    public static void sealBottle(ServerPlayer player, BlockPos pos, long filledAt) {
        if (!(player.level().getBlockEntity(pos) instanceof BrewingCauldron brew)
                || brew.pourStarted() != filledAt || !brew.sealBottle()) return;
        if (brew.bottledEssence() != null) {
            give(player, EssenceExtract.create(brew.bottledEssence()));
            IngredientResearch.record(player, brew.extractDiscovery());
        } else {
            collectPotion(player, brew);
        }
        player.level().playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8f, 1.3f);
        if (!brew.hasSpoon() && !isLit(brew.getBlockState())) {
            player.level().scheduleTick(pos, brew.getBlockState().getBlock(), BrewingCauldron.SEAL_TICKS);
        }
    }

    private static void collectPotion(ServerPlayer player, BrewingCauldron brew) {
        ItemStack output = brew.bottledPotion();
        if (brew.essenceBatch()) GrimoireDiscoveries.attachRecipe(output, brew.ingredientIds());
        if (brew.essenceBatch() ? GrimoireDiscoveries.recordPotion(player, output)
                : brew.result().discovered() && GrimoireDiscoveries.recordPotion(AlchemyPlatform.playerData(player), output,
                        new GrimoireDiscoveries.Discovery(brew.result().potion(), brew.resultColor(), brew.ingredientIds()))) {
            AlchemyPlatform.sendToPlayer(player, new BrewingNetwork.Journal(GrimoireDiscoveries.read(player), GrimoireDiscoveries.ingredients(player)));
        }
        give(player, output);
    }

    static void purifyBottle(ServerPlayer player, BrewingNetwork.Purify request) {
        BlockPos pos = request.pos();
        if (!(player.level().getBlockEntity(pos) instanceof BrewingCauldron brew)
                || brew.pourStarted() != request.filledAt() || !brew.canPurifyBottle()) return;
        ItemStack extract = BrewingAction.extract(request.effect()).find(player.getInventory());
        if (extract.isEmpty()) return;
        if (!brew.purifyBottle(request.effect(), player.level().getGameTime())) {
            player.displayClientMessage(Component.translatable("screen.immersive_alchemy.purification_failed", EssenceExtract.name(request.effect())), true);
            return;
        }
        extract.shrink(1);
        player.getInventory().setChanged();
        player.level().playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.65f, 1.4f);
    }

    private static void processFinishedBottle(ServerPlayer player, BlockPos pos, ItemStack potion, ItemStack modifier) {
        ItemStack output = PotionProcessing.apply(potion, modifier);
        if (output.isEmpty()) {
            player.displayClientMessage(Component.translatable("screen.immersive_alchemy.processing_failed"), true);
            return;
        }
        boolean returnBottle = modifier.is(Items.DRAGON_BREATH);
        boolean discovered = GrimoireDiscoveries.recordPotion(player, output);
        player.setItemInHand(InteractionHand.MAIN_HAND, output);
        modifier.shrink(1);
        if (returnBottle) give(player, new ItemStack(Items.GLASS_BOTTLE));
        player.getInventory().setChanged();
        if (discovered) {
            AlchemyPlatform.sendToPlayer(player, new BrewingNetwork.Journal(GrimoireDiscoveries.read(player), GrimoireDiscoveries.ingredients(player)));
        }
        player.level().playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.8f, 1.2f);
    }

    private static BrewingCauldron activate(Level level, BlockPos pos, int water) {
        if (level.getBlockEntity(pos) instanceof BrewingCauldron existing) return existing;
        level.setBlockAndUpdate(pos, ImmersiveAlchemy.BREWING_CAULDRON.get().defaultBlockState().setValue(LEVEL, water));
        return level.getBlockEntity(pos) instanceof BrewingCauldron created ? created : null;
    }

    private static void restoreVanilla(Level level, BlockPos pos, int water) {
        BlockState state = water == 0 ? Blocks.CAULDRON.defaultBlockState()
                : Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, water);
        level.setBlockAndUpdate(pos, state);
    }


    private static void consume(ServerPlayer player, ItemStack stack) {
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
            player.getInventory().setChanged();
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }
}
