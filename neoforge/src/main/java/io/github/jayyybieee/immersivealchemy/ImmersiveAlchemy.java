package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ImmersiveAlchemy.MOD_ID)
public final class ImmersiveAlchemy {
    public static final String MOD_ID = "immersive_alchemy";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredItem<Item> SPOON = ITEMS.registerSimpleItem("stirring_spoon", new Item.Properties().stacksTo(1));
    // Keep old ladle stacks loadable in existing worlds.
    public static final DeferredItem<Item> LADLE = ITEMS.registerSimpleItem("ladle", new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> EXTRACT = ITEMS.register("essence_extract", EssenceExtract::new);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, MOD_ID);
    public static final DeferredHolder<Block, BrewingCauldronBlock> BREWING_CAULDRON = BLOCKS.register(
            "brewing_cauldron", () -> new BrewingCauldronBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.WATER_CAULDRON)
                    .lightLevel(state -> state.getValue(BrewingCauldronBlock.LIT) ? 10 : 0)));
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BrewingCauldron>> BREW = BLOCK_ENTITIES.register(
            "brewing_cauldron", () -> BlockEntityType.Builder.of(BrewingCauldron::new, BREWING_CAULDRON.get()).build(null));


    public ImmersiveAlchemy(IEventBus modBus) {
        AlchemyDefinitions.LEGACY_INGREDIENTS.forEach((oldId, rawId) -> ITEMS.addAlias(
                net.minecraft.resources.ResourceLocation.parse(oldId), net.minecraft.resources.ResourceLocation.parse(rawId)));
        ITEMS.register(modBus);
        var effects = DeferredRegister.create(Registries.MOB_EFFECT, MOD_ID);
        var potions = DeferredRegister.create(Registries.POTION, MOD_ID);
        AlchemyPotions.register(effects::register, potions::register);
        effects.register(modBus);
        potions.register(modBus);
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) ->
                event.setAmount(AlchemyPotions.amplifyMagic(event.getSource(), event.getAmount())));
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(this::addCreativeItems);
        modBus.addListener(AlchemyPlatform::registerPackets);
        NeoForge.EVENT_BUS.addListener(this::interact);
        NeoForge.EVENT_BUS.addListener(this::registerReloadListeners);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> GrimoireDiscoveries.registerCommands(event.getDispatcher()));
    }

    private void interact(PlayerInteractEvent.RightClickBlock event) {
        InteractionResult result = BrewingCauldronBlock.interact(event.getEntity(), event.getLevel(), event.getHand(), event.getHitVec());
        if (result != InteractionResult.PASS) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    private void registerReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new AlchemyDefinitions());
        event.addListener(new EssenceDefinitions());
    }

    private void addCreativeItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(SPOON.get());
        }
    }

}
