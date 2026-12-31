package io.github.jayyybieee.immersivealchemy;

import io.github.jayyybieee.immersivealchemy.client.StirringFocus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class AlchemyPlatform {
    static void copyEffectCures(net.minecraft.world.effect.MobEffectInstance source,
                                net.minecraft.world.effect.MobEffectInstance target) {
        target.getCures().clear();
        target.getCures().addAll(source.getCures());
    }

    static CompoundTag playerData(ServerPlayer player) {
        return player.getPersistentData();
    }

    static void sendToServer(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    static void registerPackets(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("21");
        registrar.playToClient(BrewingNetwork.Focus.TYPE, BrewingNetwork.Focus.CODEC, (payload, context) ->
                StirringFocus.open(payload.pos(), payload.discoveries(), payload.ingredients(), payload.researched()));
        registrar.playToClient(BrewingNetwork.Journal.TYPE, BrewingNetwork.Journal.CODEC, (payload, context) ->
                StirringFocus.updateDiscoveries(payload.discoveries(), payload.researched()));
        registrar.playToServer(BrewingNetwork.RecipeEdit.TYPE, BrewingNetwork.RecipeEdit.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) BrewingNetwork.editRecipe(player, payload);
        });
        registrar.playToServer(BrewingNetwork.Stir.TYPE, BrewingNetwork.Stir.CODEC, (payload, context) -> handle(payload, context.player()));
        registrar.playToServer(BrewingNetwork.Use.TYPE, BrewingNetwork.Use.CODEC, (payload, context) -> handle(payload, context.player()));
        registrar.playToServer(BrewingNetwork.Seal.TYPE, BrewingNetwork.Seal.CODEC, (payload, context) -> handle(payload, context.player()));
        registrar.playToServer(BrewingNetwork.Fill.TYPE, BrewingNetwork.Fill.CODEC, (payload, context) -> handle(payload, context.player()));
        registrar.playToServer(BrewingNetwork.Purify.TYPE, BrewingNetwork.Purify.CODEC, (payload, context) -> handle(payload, context.player()));
    }

    private static void handle(BrewingNetwork.StationAction payload, net.minecraft.world.entity.player.Player player) {
        if (player instanceof ServerPlayer serverPlayer) BrewingNetwork.handleStationAction(serverPlayer, payload);
    }
}
