package io.github.jayyybieee.immersivealchemy.client;

import io.github.jayyybieee.immersivealchemy.ImmersiveAlchemy;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = ImmersiveAlchemy.MOD_ID, value = Dist.CLIENT)
public final class AlchemyClient {
    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new IngredientReactions());
        event.registerReloadListener(new PotionReactions());
        event.registerReloadListener(new PotionReactions(true));
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ImmersiveAlchemy.BREW.get(), BrewingCauldronRenderer::new);
    }

    @SubscribeEvent
    public static void extractColor(RegisterColorHandlersEvent.Item event) {
        event.register(BrewingCauldronRenderer::extractColor, ImmersiveAlchemy.EXTRACT.get());
    }

    @SubscribeEvent
    public static void focusFov(ViewportEvent.ComputeFov event) {
        StirringFocus focus = StirringFocus.cameraFocus();
        if (focus != null) event.setFOV(focus.focusFov(event.getFOV()));
    }

    @SubscribeEvent
    public static void hideHand(RenderHandEvent event) {
        if (StirringFocus.current() != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void renderWorld(RenderLevelStageEvent event) {
        if (ShaderCompatibility.shadowPass()) return;
        var stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY || stage == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            BrewingCauldronRenderer.clearEffects();
            StirringFocus focus = StirringFocus.current();
            if (focus != null) {
                focus.captureRenderMatrices(event.getCamera().getPosition(), event.getModelViewMatrix(), event.getProjectionMatrix());
                if (stage == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) focus.updateDraggedIngredient();
            }
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            BrewingCauldronRenderer.renderDraggedIngredient(event.getCamera(), event.getPoseStack(),
                    event.getPartialTick().getGameTimeDeltaPartialTick(false));
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            BrewingCauldronRenderer.renderLateEffects(event.getCamera(), event.getModelViewMatrix());
        }
    }

    @SubscribeEvent
    public static void hideVanillaHotbar(RenderGuiLayerEvent.Pre event) {
        if (StirringFocus.current() != null && (event.getName().equals(VanillaGuiLayers.HOTBAR)
                || event.getName().equals(VanillaGuiLayers.CROSSHAIR)
                || event.getName().equals(VanillaGuiLayers.EXPERIENCE_BAR)
                || event.getName().equals(VanillaGuiLayers.EXPERIENCE_LEVEL)
                || event.getName().equals(VanillaGuiLayers.SELECTED_ITEM_NAME))) event.setCanceled(true);
    }
}
