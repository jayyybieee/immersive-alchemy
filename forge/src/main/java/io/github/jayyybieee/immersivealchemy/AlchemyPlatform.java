package io.github.jayyybieee.immersivealchemy;

import io.github.jayyybieee.immersivealchemy.client.StirringFocus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.BiConsumer;
import java.util.function.Function;

final class AlchemyPlatform {
    private static final class Transport {
        private static final String PROTOCOL = "1";
        private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(ImmersiveAlchemy.MOD_ID, "brewing"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    }

    static void copyEffectCures(MobEffectInstance source, MobEffectInstance target) {
        target.setCurativeItems(source.getCurativeItems().stream().map(net.minecraft.world.item.ItemStack::copy)
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new)));
    }

    static CompoundTag playerData(ServerPlayer player) {
        return player.getPersistentData();
    }

    static void sendToServer(BrewingNetwork.Packet payload) {
        Transport.CHANNEL.sendToServer(payload);
    }

    static void sendToPlayer(ServerPlayer player, BrewingNetwork.Packet payload) {
        Transport.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }

    static void registerPackets() {
        register(0, BrewingNetwork.Focus.class, NetworkDirection.PLAY_TO_CLIENT, (packet, out) -> {
            out.writeBlockPos(packet.pos());
            out.writeCollection(packet.discoveries(), (buf, entry) -> entry.encode(buf));
            out.writeCollection(packet.ingredients(), FriendlyByteBuf::writeUtf);
            out.writeCollection(packet.researched(), (buf, entry) -> entry.encode(buf));
        }, in -> new BrewingNetwork.Focus(in.readBlockPos(), in.readList(GrimoireDiscoveries.Discovery::decode),
                in.readList(FriendlyByteBuf::readUtf), in.readList(GrimoireDiscoveries.IngredientDiscovery::decode)),
                (packet, context) -> ClientPackets.open(packet));
        register(1, BrewingNetwork.Journal.class, NetworkDirection.PLAY_TO_CLIENT, (packet, out) -> {
            out.writeCollection(packet.discoveries(), (buf, entry) -> entry.encode(buf));
            out.writeCollection(packet.researched(), (buf, entry) -> entry.encode(buf));
        }, in -> new BrewingNetwork.Journal(in.readList(GrimoireDiscoveries.Discovery::decode),
                in.readList(GrimoireDiscoveries.IngredientDiscovery::decode)), (packet, context) -> ClientPackets.update(packet));
        register(2, BrewingNetwork.RecipeEdit.class, NetworkDirection.PLAY_TO_SERVER, (packet, out) -> {
            out.writeUtf(packet.key(), 2048);
            out.writeUtf(packet.notes().name(), 40);
            out.writeBoolean(packet.notes().bookmarked());
        }, in -> new BrewingNetwork.RecipeEdit(in.readUtf(2048), new GrimoireDiscoveries.RecipeNotes(in.readUtf(40), in.readBoolean())),
                (packet, context) -> {
                    if (context.getSender() != null) BrewingNetwork.editRecipe(context.getSender(), packet);
                });
        station(3, BrewingNetwork.Stir.class, (packet, out) -> {
            out.writeBlockPos(packet.pos());
            out.writeVarInt(packet.x());
            out.writeVarInt(packet.z());
            out.writeBoolean(packet.advance());
        }, in -> new BrewingNetwork.Stir(in.readBlockPos(), in.readVarInt(), in.readVarInt(), in.readBoolean()));
        station(4, BrewingNetwork.Use.class, (packet, out) -> {
            out.writeBlockPos(packet.pos());
            out.writeUtf(packet.action());
            out.writeVarInt(packet.dropX());
            out.writeVarInt(packet.dropZ());
            out.writeVarInt(packet.landX());
            out.writeVarInt(packet.landZ());
        }, in -> new BrewingNetwork.Use(in.readBlockPos(), in.readUtf(), in.readVarInt(), in.readVarInt(), in.readVarInt(), in.readVarInt()));
        station(5, BrewingNetwork.Seal.class, (packet, out) -> {
            out.writeBlockPos(packet.pos());
            out.writeVarLong(packet.filledAt());
        }, in -> new BrewingNetwork.Seal(in.readBlockPos(), in.readVarLong()));
        station(6, BrewingNetwork.Fill.class, (packet, out) -> {
            out.writeBlockPos(packet.pos());
            out.writeVarInt(packet.angle());
            out.writeVarInt(packet.x());
            out.writeVarInt(packet.z());
            out.writeUtf(packet.essence(), 256);
        }, in -> new BrewingNetwork.Fill(in.readBlockPos(), in.readVarInt(), in.readVarInt(), in.readVarInt(), in.readUtf(256)));
        station(7, BrewingNetwork.Purify.class, (packet, out) -> {
            out.writeBlockPos(packet.pos());
            out.writeVarLong(packet.filledAt());
            out.writeResourceLocation(packet.effect());
        }, in -> new BrewingNetwork.Purify(in.readBlockPos(), in.readVarLong(), in.readResourceLocation()));
    }

    private static <T extends BrewingNetwork.StationAction> void station(int id, Class<T> type,
            BiConsumer<T, FriendlyByteBuf> encode, Function<FriendlyByteBuf, T> decode) {
        register(id, type, NetworkDirection.PLAY_TO_SERVER, encode, decode, (packet, context) -> {
            if (context.getSender() != null) BrewingNetwork.handleStationAction(context.getSender(), packet);
        });
    }

    private static <T extends BrewingNetwork.Packet> void register(int id, Class<T> type, NetworkDirection direction,
            BiConsumer<T, FriendlyByteBuf> encode, Function<FriendlyByteBuf, T> decode, BiConsumer<T, NetworkEvent.Context> receive) {
        Transport.CHANNEL.messageBuilder(type, id, direction).encoder(encode).decoder(decode)
                .consumerMainThread((packet, context) -> receive.accept(packet, context.get())).add();
    }

    private static final class ClientPackets {
        static void open(BrewingNetwork.Focus packet) {
            StirringFocus.open(packet.pos(), packet.discoveries(), packet.ingredients(), packet.researched());
        }

        static void update(BrewingNetwork.Journal packet) {
            StirringFocus.updateDiscoveries(packet.discoveries(), packet.researched());
        }
    }
}
