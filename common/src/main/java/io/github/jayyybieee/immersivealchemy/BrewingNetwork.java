package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class BrewingNetwork {
    public static void sendToServer(CustomPacketPayload payload) {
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
        if (player.isSpectator() || !player.canInteractWithBlock(pos, 0) || !player.serverLevel().hasChunkAt(pos)) return;
        switch (payload) {
            case Stir stir -> {
                if (player.serverLevel().getBlockEntity(pos) instanceof BrewingCauldron brew)
                    brew.stir(stir.x(), stir.z(), stir.advance());
            }
            case Use use -> {
                BrewingAction action = BrewingAction.fromId(use.action());
                if (action != null)
                    BrewingCauldronBlock.useFromInventory(player, pos, action, use.dropX(), use.dropZ(), use.landX(), use.landZ());
            }
            case Seal seal -> BrewingCauldronBlock.sealBottle(player, pos, seal.filledAt());
            case Fill fill -> BrewingCauldronBlock.fillBottle(player, pos, fill.angle(), fill.x(), fill.z(), fill.essence());
            case Purify purify -> BrewingCauldronBlock.purifyBottle(player, purify);
        }
    }

    sealed interface StationAction extends CustomPacketPayload permits Stir, Use, Seal, Fill, Purify {
        BlockPos pos();
    }

    public record Focus(BlockPos pos, List<GrimoireDiscoveries.Discovery> discoveries, List<String> ingredients, List<GrimoireDiscoveries.IngredientDiscovery> researched) implements CustomPacketPayload {
        public static final Type<Focus> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveAlchemy.MOD_ID, "focus"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Focus> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Focus::pos, GrimoireDiscoveries.Discovery.CODEC.apply(ByteBufCodecs.list()), Focus::discoveries, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Focus::ingredients, GrimoireDiscoveries.IngredientDiscovery.CODEC.apply(ByteBufCodecs.list()), Focus::researched, Focus::new);
        @Override public Type<Focus> type() { return TYPE; }
    }

    public record Journal(List<GrimoireDiscoveries.Discovery> discoveries, List<GrimoireDiscoveries.IngredientDiscovery> researched) implements CustomPacketPayload {
        public static final Type<Journal> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveAlchemy.MOD_ID, "journal"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Journal> CODEC = StreamCodec.composite(
                GrimoireDiscoveries.Discovery.CODEC.apply(ByteBufCodecs.list()), Journal::discoveries, GrimoireDiscoveries.IngredientDiscovery.CODEC.apply(ByteBufCodecs.list()), Journal::researched, Journal::new);
        @Override public Type<Journal> type() { return TYPE; }
    }

    public record RecipeEdit(String key, GrimoireDiscoveries.RecipeNotes notes) implements CustomPacketPayload {
        public static final Type<RecipeEdit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveAlchemy.MOD_ID, "recipe_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RecipeEdit> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, RecipeEdit::key, GrimoireDiscoveries.RecipeNotes.CODEC, RecipeEdit::notes, RecipeEdit::new);
        @Override public Type<RecipeEdit> type() { return TYPE; }
    }

    public record Stir(BlockPos pos, int x, int z, boolean advance) implements StationAction {
        public static final Type<Stir> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveAlchemy.MOD_ID, "stir"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stir> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Stir::pos, ByteBufCodecs.VAR_INT, Stir::x, ByteBufCodecs.VAR_INT, Stir::z,
                ByteBufCodecs.BOOL, Stir::advance, Stir::new);
        @Override public Type<Stir> type() { return TYPE; }
    }

    public record Use(BlockPos pos, String action, int dropX, int dropZ, int landX, int landZ) implements StationAction {
        public static final Type<Use> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveAlchemy.MOD_ID, "use"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Use::pos, ByteBufCodecs.STRING_UTF8, Use::action, ByteBufCodecs.VAR_INT, Use::dropX,
                ByteBufCodecs.VAR_INT, Use::dropZ, ByteBufCodecs.VAR_INT, Use::landX, ByteBufCodecs.VAR_INT, Use::landZ, Use::new);
        @Override public Type<Use> type() { return TYPE; }
    }

    public record Seal(BlockPos pos, long filledAt) implements StationAction {
        public static final Type<Seal> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveAlchemy.MOD_ID, "seal"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Seal> CODEC =
                StreamCodec.composite(BlockPos.STREAM_CODEC, Seal::pos, ByteBufCodecs.VAR_LONG, Seal::filledAt, Seal::new);
        @Override public Type<Seal> type() { return TYPE; }
    }

    public record Fill(BlockPos pos, int angle, int x, int z, String essence) implements StationAction {
        public static final Type<Fill> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveAlchemy.MOD_ID, "fill"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Fill> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Fill::pos, ByteBufCodecs.VAR_INT, Fill::angle,
                ByteBufCodecs.VAR_INT, Fill::x, ByteBufCodecs.VAR_INT, Fill::z, ByteBufCodecs.stringUtf8(256), Fill::essence, Fill::new);
        @Override public Type<Fill> type() { return TYPE; }
    }

    public record Purify(BlockPos pos, long filledAt, ResourceLocation effect) implements StationAction {
        public static final Type<Purify> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveAlchemy.MOD_ID, "purify"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Purify> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Purify::pos, ByteBufCodecs.VAR_LONG, Purify::filledAt,
                ResourceLocation.STREAM_CODEC, Purify::effect, Purify::new);
        @Override public Type<Purify> type() { return TYPE; }
    }
}
