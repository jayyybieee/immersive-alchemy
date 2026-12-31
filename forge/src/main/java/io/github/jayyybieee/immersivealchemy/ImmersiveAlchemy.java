package io.github.jayyybieee.immersivealchemy;

import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;

@Mod(ImmersiveAlchemy.MOD_ID)
public final class ImmersiveAlchemy {
    public static final String MOD_ID = "immersive_alchemy";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    public static final RegistryObject<Item> SPOON = ITEMS.register("stirring_spoon", () -> new Item(new Item.Properties().stacksTo(1)));
    // Keep old ladle stacks loadable in existing worlds.
    public static final RegistryObject<Item> LADLE = ITEMS.register("ladle", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> EXTRACT = ITEMS.register("essence_extract", EssenceExtract::new);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    public static final RegistryObject<BrewingCauldronBlock> BREWING_CAULDRON = BLOCKS.register(
            "brewing_cauldron", () -> new BrewingCauldronBlock(BlockBehaviour.Properties.copy(Blocks.WATER_CAULDRON)
                    .lightLevel(state -> state.getValue(BrewingCauldronBlock.LIT) ? 10 : 0)));
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MOD_ID);
    public static final RegistryObject<BlockEntityType<BrewingCauldron>> BREW = BLOCK_ENTITIES.register(
            "brewing_cauldron", () -> BlockEntityType.Builder.of(BrewingCauldron::new, BREWING_CAULDRON.get()).build(null));


    public ImmersiveAlchemy(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();
        ITEMS.register(modBus);
        MinecraftForge.EVENT_BUS.addListener(this::remapLegacyIngredients);
        var effects = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, MOD_ID);
        var potions = DeferredRegister.create(ForgeRegistries.POTIONS, MOD_ID);
        AlchemyPotions.register(effects::register, potions::register);
        effects.register(modBus);
        potions.register(modBus);

        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.living.LivingHurtEvent event) ->
                event.setAmount(AlchemyPotions.amplifyMagic(event.getSource(), event.getAmount())));
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(this::addCreativeItems);
        AlchemyPlatform.registerPackets();
        MinecraftForge.EVENT_BUS.addListener(this::interact);
        MinecraftForge.EVENT_BUS.addListener(this::registerReloadListeners);
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> GrimoireDiscoveries.registerCommands(event.getDispatcher()));
    }

    private void remapLegacyIngredients(net.minecraftforge.registries.MissingMappingsEvent event) {
        for (var mapping : event.getMappings(ForgeRegistries.Keys.ITEMS, MOD_ID)) {
            String raw = AlchemyDefinitions.LEGACY_INGREDIENTS.get(mapping.getKey().toString());
            if (raw == null) continue;
            Item replacement = ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(raw));
            if (replacement != null) mapping.remap(replacement);
        }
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
