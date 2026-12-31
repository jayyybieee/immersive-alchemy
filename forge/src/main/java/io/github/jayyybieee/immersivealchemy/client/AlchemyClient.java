package io.github.jayyybieee.immersivealchemy.client;

import io.github.jayyybieee.immersivealchemy.ImmersiveAlchemy;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;

@EventBusSubscriber(modid = ImmersiveAlchemy.MOD_ID, value = Dist.CLIENT)
public final class AlchemyClient {
    @EventBusSubscriber(modid = ImmersiveAlchemy.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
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
                focus.captureRenderMatrices(event.getCamera().getPosition(), event.getPoseStack().last().pose(), event.getProjectionMatrix());
                if (stage == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) focus.updateDraggedIngredient();
            }
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            BrewingCauldronRenderer.renderDraggedIngredient(event.getCamera(), event.getPoseStack(),
                    event.getPartialTick());
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            BrewingCauldronRenderer.renderLateEffects(event.getCamera(), event.getPoseStack().last().pose());
        }
    }

    @SubscribeEvent
    public static void hideVanillaHotbar(RenderGuiOverlayEvent.Pre event) {
        if (StirringFocus.current() != null && (event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())
                || event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())
                || event.getOverlay().id().equals(VanillaGuiOverlay.EXPERIENCE_BAR.id())
                || event.getOverlay().id().equals(VanillaGuiOverlay.ITEM_NAME.id()))) event.setCanceled(true);
    }
}
