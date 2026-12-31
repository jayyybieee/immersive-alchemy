package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class BrewingNetwork {
    public static void sendToServer(Packet payload) {
        AlchemyPlatform.sendToServer(payload);
    }

    static void editRecipe(ServerPlayer player, RecipeEdit payload) {
        if (GrimoireDiscoveries.editNotes(AlchemyPlatform.playerData(player), payload.key(), payload.notes())) {
            AlchemyPlatform.sendToPlayer(player,
                    new Journal(GrimoireDiscoveries.read(player), GrimoireDiscoveries.ingredients(player)));
        }
    }

    static void handleStationAction(ServerPlayer player, StationAction payload) {
        BlockPos pos = payload.pos();
        if (player.isSpectator() || !player.canReach(pos, 0) || !player.serverLevel().hasChunkAt(pos)) return;
        if (payload instanceof Stir stir) {
            if (player.serverLevel().getBlockEntity(pos) instanceof BrewingCauldron brew) {
                brew.stir(stir.x(), stir.z(), stir.advance());
            }
        } else if (payload instanceof Use use) {
            BrewingAction action = BrewingAction.fromId(use.action());
            if (action != null) {
                BrewingCauldronBlock.useFromInventory(player, pos, action, use.dropX(), use.dropZ(), use.landX(), use.landZ());
            }
        } else if (payload instanceof Seal seal) {
            BrewingCauldronBlock.sealBottle(player, pos, seal.filledAt());
        } else if (payload instanceof Fill fill) {
            BrewingCauldronBlock.fillBottle(player, pos, fill.angle(), fill.x(), fill.z(), fill.essence());
        } else if (payload instanceof Purify purify) {
            BrewingCauldronBlock.purifyBottle(player, purify);
        }
    }

    public interface Packet {}

    sealed interface StationAction extends Packet permits Stir, Use, Seal, Fill, Purify {
        BlockPos pos();
    }

    public record Focus(BlockPos pos, List<GrimoireDiscoveries.Discovery> discoveries,
                        List<String> ingredients, List<GrimoireDiscoveries.IngredientDiscovery> researched) implements Packet {}

    public record Journal(List<GrimoireDiscoveries.Discovery> discoveries,
                          List<GrimoireDiscoveries.IngredientDiscovery> researched) implements Packet {}

    public record RecipeEdit(String key, GrimoireDiscoveries.RecipeNotes notes) implements Packet {}

    public record Stir(BlockPos pos, int x, int z, boolean advance) implements StationAction {}

    public record Use(BlockPos pos, String action, int dropX, int dropZ, int landX, int landZ) implements StationAction {}

    public record Seal(BlockPos pos, long filledAt) implements StationAction {}

    public record Fill(BlockPos pos, int angle, int x, int z, String essence) implements StationAction {}

    public record Purify(BlockPos pos, long filledAt, ResourceLocation effect) implements StationAction {}
}
