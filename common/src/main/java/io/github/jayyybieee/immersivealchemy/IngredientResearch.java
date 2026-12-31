package io.github.jayyybieee.immersivealchemy;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;

final class IngredientResearch {
    private IngredientResearch() {}

    static ResourceLocation selectEssence(GrimoireDiscoveries.IngredientDiscovery discovery, ResourceLocation primary,
                                          boolean known, String requested) {
        if (known && discovery.elements().stream().anyMatch(effect -> effect.name().equals(requested)))
            return ResourceLocation.parse(requested);
        return primary;
    }

    static void record(ServerPlayer player, GrimoireDiscoveries.IngredientDiscovery discovery) {
        if (GrimoireDiscoveries.recordEssences(AlchemyPlatform.playerData(player), discovery)) {
            player.displayClientMessage(Component.translatable("research.immersive_alchemy.discovered", discovery.stack().getHoverName()), true);
            AlchemyPlatform.sendToPlayer(player, new BrewingNetwork.Journal(GrimoireDiscoveries.read(player), GrimoireDiscoveries.ingredients(player)));
        }
    }
}
