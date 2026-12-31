package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;

/** Extrudes the opaque pixels from a cropped region of the ingredient's actual item sprite. */
final class FragmentSprite {
    record Region(int x0, int y0, int x1, int y1) {
        int width() { return x1 - x0; }
        int height() { return y1 - y0; }
        Region[] split() {
            if (width() >= height() && width() >= 3) {
                int mid = (x0 + x1) / 2;
                return new Region[]{new Region(x0, y0, mid, y1), new Region(mid, y0, x1, y1)};
            }
            if (height() >= 3) {
                int mid = (y0 + y1) / 2;
                return new Region[]{new Region(x0, y0, x1, mid), new Region(x0, mid, x1, y1)};
            }
            return null;
        }
    }

    private FragmentSprite() {}

    static void render(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, Region region, float scale, int light) {
        VertexConsumer c = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose p = pose.last();
        float pixel = scale / Math.max(region.width(), region.height());
        float depth = Math.max(0.003f, pixel * 0.22f);
        for (int y = region.y0; y < region.y1; y++) {
            for (int x = region.x0; x < region.x1; x++) {
                if (!solid(sprite, region, x, y)) continue;
                float x0 = (x - (region.x0 + region.x1) * 0.5f) * pixel, x1 = x0 + pixel;
                float z0 = (y - (region.y0 + region.y1) * 0.5f) * pixel, z1 = z0 + pixel;
                float u0 = sprite.getU((x + 0.015f) / 16), u1 = sprite.getU((x + 0.985f) / 16);
                float v0 = sprite.getV((y + 0.015f) / 16), v1 = sprite.getV((y + 0.985f) / 16);
                face(c,p,light,u0,u1,v0,v1,0,1,0, x0,depth,z1,x1,depth,z1,x1,depth,z0,x0,depth,z0,255);
                face(c,p,light,u0,u1,v0,v1,0,-1,0, x0,-depth,z0,x1,-depth,z0,x1,-depth,z1,x0,-depth,z1,185);
                float u = (u0+u1)/2, v = (v0+v1)/2;
                if (!solid(sprite,region,x-1,y))
                    face(c,p,light,u,u,v,v,-1,0,0, x0,-depth,z0,x0,-depth,z1,x0,depth,z1,x0,depth,z0,202);
                if (!solid(sprite,region,x+1,y))
                    face(c,p,light,u,u,v,v,1,0,0, x1,-depth,z1,x1,-depth,z0,x1,depth,z0,x1,depth,z1,202);
                if (!solid(sprite,region,x,y-1))
                    face(c,p,light,u,u,v,v,0,0,-1, x1,-depth,z0,x0,-depth,z0,x0,depth,z0,x1,depth,z0,195);
                if (!solid(sprite,region,x,y+1))
                    face(c,p,light,u,u,v,v,0,0,1, x0,-depth,z1,x1,-depth,z1,x1,depth,z1,x0,depth,z1,195);
            }
        }
    }

    private static boolean solid(TextureAtlasSprite sprite, Region region, int x, int y) {
        if (x < region.x0 || x >= region.x1 || y < region.y0 || y >= region.y1) return false;
        var texture = sprite.contents();
        int sx = Math.min(texture.width() - 1, (int)((x + 0.5f) * texture.width() / 16));
        int sy = Math.min(texture.height() - 1, (int)((y + 0.5f) * texture.height() / 16));
        return !texture.isTransparent(0, sx, sy);
    }

    private static void face(VertexConsumer c, PoseStack.Pose p, int light, float u0, float u1, float v0, float v1,
                             float nx,float ny,float nz,float ax,float ay,float az,float bx,float by,float bz,
                             float cx,float cy,float cz,float dx,float dy,float dz,int shade) {
        vertex(c,p,light,ax,ay,az,u0,v1,nx,ny,nz,shade);
        vertex(c,p,light,bx,by,bz,u1,v1,nx,ny,nz,shade);
        vertex(c,p,light,cx,cy,cz,u1,v0,nx,ny,nz,shade);
        vertex(c,p,light,dx,dy,dz,u0,v0,nx,ny,nz,shade);
    }

    private static void vertex(VertexConsumer c, PoseStack.Pose p, int light, float x,float y,float z,
                               float u,float v,float nx,float ny,float nz,int shade) {
        c.vertex(p.pose(),x,y,z).color(shade,shade,shade,255).uv(u,v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(p.normal(),nx,ny,nz).endVertex();
    }
}
