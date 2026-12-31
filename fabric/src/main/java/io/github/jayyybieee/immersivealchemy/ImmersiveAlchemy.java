package io.github.jayyybieee.immersivealchemy;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.function.Supplier;

public final class ImmersiveAlchemy implements ModInitializer {
    public static final String MOD_ID = "immersive_alchemy";

    public static final Supplier<Item> SPOON = () -> BuiltInRegistries.ITEM.get(id("stirring_spoon"));
    public static final Supplier<Item> EXTRACT = () -> BuiltInRegistries.ITEM.get(id("essence_extract"));
    public static final Supplier<BrewingCauldronBlock> BREWING_CAULDRON =
            () -> (BrewingCauldronBlock) BuiltInRegistries.BLOCK.get(id("brewing_cauldron"));
    private static BlockEntityType<BrewingCauldron> brew;
    public static final Supplier<BlockEntityType<BrewingCauldron>> BREW = () -> brew;

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.ITEM, id("stirring_spoon"), new Item(new Item.Properties().stacksTo(1)));
        Registry.register(BuiltInRegistries.ITEM, id("ladle"), new Item(new Item.Properties().stacksTo(1)));
        Registry.register(BuiltInRegistries.ITEM, id("essence_extract"), new EssenceExtract());
        BrewingCauldronBlock cauldron = Registry.register(BuiltInRegistries.BLOCK, id("brewing_cauldron"),
                new BrewingCauldronBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.WATER_CAULDRON)
                        .lightLevel(state -> state.getValue(BrewingCauldronBlock.LIT) ? 10 : 0)));
        brew = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("brewing_cauldron"),
                BlockEntityType.Builder.of(BrewingCauldron::new, cauldron).build(null));
        AlchemyPotions.register(
                (name, effect) -> Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, id(name), effect.get()),
                (name, potion) -> Registry.register(BuiltInRegistries.POTION, id(name), potion.get()));

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> entries.accept(SPOON.get()));
        UseBlockCallback.EVENT.register(BrewingCauldronBlock::interact);
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> GrimoireDiscoveries.registerCommands(dispatcher));
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            var oldData = AlchemyPlatform.playerData(oldPlayer);
            if (oldData.contains(GrimoireDiscoveries.PERSISTED_NBT_TAG)) {
                AlchemyPlatform.playerData(newPlayer).put(GrimoireDiscoveries.PERSISTED_NBT_TAG,
                        oldData.getCompound(GrimoireDiscoveries.PERSISTED_NBT_TAG).copy());
            }
        });
        var resources = ResourceManagerHelper.get(PackType.SERVER_DATA);
        resources.registerReloadListener(new AlchemyReloadListener(id("legacy_alchemy"), new AlchemyDefinitions()));
        resources.registerReloadListener(new AlchemyReloadListener(id("essences"), new EssenceDefinitions()));
        AlchemyPlatform.registerPackets();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
