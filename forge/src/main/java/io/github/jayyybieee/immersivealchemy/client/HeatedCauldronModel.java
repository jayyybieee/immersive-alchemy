package io.github.jayyybieee.immersivealchemy.client;

import io.github.jayyybieee.immersivealchemy.ImmersiveAlchemy;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.IQuadTransformer;
import net.minecraftforge.client.model.data.ModelData;

import java.util.List;

/** Colors the actual opaque cauldron model. No overlapping transparent glow faces. */
@EventBusSubscriber(modid = ImmersiveAlchemy.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class HeatedCauldronModel extends BakedModelWrapper<BakedModel> {
    private static final IQuadTransformer WARM_IRON = quad -> CauldronHeat.warmVertices(quad.getVertices());

    private HeatedCauldronModel(BakedModel original) { super(original); }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        event.getModels().replaceAll((location, model) ->
                location.getNamespace().equals(ImmersiveAlchemy.MOD_ID)
                        && location.getPath().equals("brewing_cauldron")
                        && location instanceof ModelResourceLocation modelId && modelId.getVariant().contains("lit=true")
                        ? new HeatedCauldronModel(model) : model);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return WARM_IRON.process(super.getQuads(state, side, random));
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                    ModelData data, RenderType type) {
        return WARM_IRON.process(super.getQuads(state, side, random, data, type));
    }
}
