package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.LightTexture;

final class CauldronHeat {
    private static final int STRIDE = DefaultVertexFormat.BLOCK.getVertexSize() / Integer.BYTES;
    private static final int POSITION = blockOffset(DefaultVertexFormat.ELEMENT_POSITION) / Integer.BYTES;
    private static final int COLOR = blockOffset(DefaultVertexFormat.ELEMENT_COLOR) / Integer.BYTES;
    private static final int LIGHT = blockOffset(DefaultVertexFormat.ELEMENT_UV2) / Integer.BYTES;

    private static int blockOffset(VertexFormatElement element) {
        return DefaultVertexFormat.BLOCK.getOffset(DefaultVertexFormat.BLOCK.getElements().indexOf(element));
    }

    static void warmVertices(int[] vertices) {
        for (int corner = 0; corner < 4; corner++) {
            int offset = corner * STRIDE;
            float y = Float.intBitsToFloat(vertices[offset + POSITION + 1]);
            float heat = BrewLiquid.smooth(1 - y / 0.75f);
            if (heat <= 0) continue;
            int green = Math.round(255 - 29 * heat);
            int blue = Math.round(255 - 77 * heat);
            vertices[offset + COLOR] = 0xff0000ff | blue << 16 | green << 8;
            int existing = vertices[offset + LIGHT];
            int block = Math.max(LightTexture.block(existing), Math.round(9 + 4 * heat));
            vertices[offset + LIGHT] = LightTexture.pack(block, LightTexture.sky(existing));
        }
    }
}
