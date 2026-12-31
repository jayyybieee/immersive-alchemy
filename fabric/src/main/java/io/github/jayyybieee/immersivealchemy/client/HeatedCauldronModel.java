package io.github.jayyybieee.immersivealchemy.client;

import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

final class HeatedCauldronModel extends ForwardingBakedModel {
    HeatedCauldronModel(BakedModel original) {
        super(original);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return super.getQuads(state, side, random).stream().map(quad -> {
            int[] vertices = quad.getVertices().clone();
            CauldronHeat.warmVertices(vertices);
            return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade());
        }).toList();
    }
}
