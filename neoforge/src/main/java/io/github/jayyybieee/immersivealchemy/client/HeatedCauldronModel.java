package io.github.jayyybieee.immersivealchemy.client;

import io.github.jayyybieee.immersivealchemy.ImmersiveAlchemy;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.List;

/** Colors the actual opaque cauldron model. No overlapping transparent glow faces. */
@EventBusSubscriber(modid = ImmersiveAlchemy.MOD_ID, value = Dist.CLIENT)
public final class HeatedCauldronModel extends BakedModelWrapper<BakedModel> {
    private static final IQuadTransformer WARM_IRON = quad -> CauldronHeat.warmVertices(quad.getVertices());

    private HeatedCauldronModel(BakedModel original) { super(original); }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        event.getModels().replaceAll((location, model) ->
                location.id().getNamespace().equals(ImmersiveAlchemy.MOD_ID)
                        && location.id().getPath().equals("brewing_cauldron")
                        && location.variant().contains("lit=true")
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
