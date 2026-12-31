package io.github.jayyybieee.immersivealchemy;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

final class AlchemyPlatform {
    static void copyEffectCures(net.minecraft.world.effect.MobEffectInstance source,
                                net.minecraft.world.effect.MobEffectInstance target) {
        // Fabric uses vanilla's effect curing rules.
    }

    static CompoundTag playerData(ServerPlayer player) {
        return ((GrimoireStorage) player).immersiveAlchemy$playerData();
    }

    static void sendToServer(CustomPacketPayload payload) {
        if (ClientPlayNetworking.canSend(payload.type())) ClientPlayNetworking.send(payload);
    }

    static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player, payload);
    }

    static void registerPackets() {
        PayloadTypeRegistry.playS2C().register(BrewingNetwork.Focus.TYPE, BrewingNetwork.Focus.CODEC);
        PayloadTypeRegistry.playS2C().register(BrewingNetwork.Journal.TYPE, BrewingNetwork.Journal.CODEC);
        PayloadTypeRegistry.playC2S().register(BrewingNetwork.RecipeEdit.TYPE, BrewingNetwork.RecipeEdit.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BrewingNetwork.RecipeEdit.TYPE,
                (payload, context) -> BrewingNetwork.editRecipe(context.player(), payload));
        registerStationAction(BrewingNetwork.Stir.TYPE, BrewingNetwork.Stir.CODEC);
        registerStationAction(BrewingNetwork.Use.TYPE, BrewingNetwork.Use.CODEC);
        registerStationAction(BrewingNetwork.Seal.TYPE, BrewingNetwork.Seal.CODEC);
        registerStationAction(BrewingNetwork.Fill.TYPE, BrewingNetwork.Fill.CODEC);
        registerStationAction(BrewingNetwork.Purify.TYPE, BrewingNetwork.Purify.CODEC);
    }

    private static <T extends BrewingNetwork.StationAction> void registerStationAction(
            CustomPacketPayload.Type<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        PayloadTypeRegistry.playC2S().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type,
                (payload, context) -> BrewingNetwork.handleStationAction(context.player(), payload));
    }
}
