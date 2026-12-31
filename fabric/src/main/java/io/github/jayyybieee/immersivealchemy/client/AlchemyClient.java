package io.github.jayyybieee.immersivealchemy.client;

import io.github.jayyybieee.immersivealchemy.AlchemyReloadListener;
import io.github.jayyybieee.immersivealchemy.BrewingNetwork;
import io.github.jayyybieee.immersivealchemy.ImmersiveAlchemy;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.server.packs.PackType;

public final class AlchemyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(BrewingNetwork.Focus.TYPE, (payload, context) ->
                StirringFocus.open(payload.pos(), payload.discoveries(), payload.ingredients(), payload.researched()));
        ClientPlayNetworking.registerGlobalReceiver(BrewingNetwork.Journal.TYPE, (payload, context) ->
                StirringFocus.updateDiscoveries(payload.discoveries(), payload.researched()));
        BlockEntityRenderers.register(ImmersiveAlchemy.BREW.get(), BrewingCauldronRenderer::new);
        ColorProviderRegistry.ITEM.register(BrewingCauldronRenderer::extractColor, ImmersiveAlchemy.EXTRACT.get());

        var resources = ResourceManagerHelper.get(PackType.CLIENT_RESOURCES);
        resources.registerReloadListener(new AlchemyReloadListener(ImmersiveAlchemy.id("ingredient_reactions"), new IngredientReactions()));
        resources.registerReloadListener(new AlchemyReloadListener(ImmersiveAlchemy.id("potion_reactions"), new PotionReactions()));
        resources.registerReloadListener(new AlchemyReloadListener(ImmersiveAlchemy.id("effect_reactions"), new PotionReactions(true)));

        ModelLoadingPlugin.register(plugin -> plugin.modifyModelAfterBake().register((model, context) -> {
            var id = context.topLevelId();
            if (model != null && id != null && id.id().equals(ImmersiveAlchemy.id("brewing_cauldron"))
                    && id.variant().contains("lit=true")) {
                return new HeatedCauldronModel(model);
            }
            return model;
        }));

        WorldRenderEvents.BEFORE_ENTITIES.register(context -> {
            if (ShaderCompatibility.shadowPass()) return;
            BrewingCauldronRenderer.clearEffects();
            StirringFocus focus = StirringFocus.current();
            if (focus != null) {
                focus.captureRenderMatrices(context.camera().getPosition(), context.positionMatrix(), context.projectionMatrix());
                focus.updateDraggedIngredient();
            }
        });
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(context -> {
            if (ShaderCompatibility.shadowPass()) return;
            BrewingCauldronRenderer.renderDraggedIngredient(context.camera(), context.matrixStack(),
                    context.tickCounter().getGameTimeDeltaPartialTick(false));
        });
        WorldRenderEvents.END.register(context -> {
            if (!ShaderCompatibility.shadowPass())
                BrewingCauldronRenderer.renderLateEffects(context.camera(), context.positionMatrix());
        });
    }
}
