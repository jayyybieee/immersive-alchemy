package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.jayyybieee.immersivealchemy.BrewingCauldron;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import io.github.jayyybieee.styxlib.api.LiquidBounds;
import io.github.jayyybieee.styxlib.api.LiquidProperties;
import io.github.jayyybieee.styxlib.api.LiquidPigments;
import io.github.jayyybieee.styxlib.api.LiquidPattern;
import io.github.jayyybieee.styxlib.api.PourArc;
import io.github.jayyybieee.styxlib.api.LiquidMesh;

/** A small animated surface mesh for the cauldron and the liquid carried in tools. */
final class BrewLiquid {
    static final int WATER = 0x386aa6;
    static final int WART = 0xa13b77;
    static final int MELON = 0xd57338;
    static final int HEALING = BrewingCauldron.HEALING_COLOR;
    private static final int GRID = 24;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    static final float MIN = 2.05f / 16;
    static final float MAX = 13.95f / 16;

    static final LiquidBounds BOUNDS = new LiquidBounds(MAX - MIN, MAX - MIN);
    static final LiquidProperties PROPERTIES = new LiquidProperties(0.55, 5, 0.18,
            -120 * Math.log(0.986), 120 * Math.sqrt(0.19), 11, 0.075);

    private BrewLiquid() {}

    static void render(PoseStack pose, MultiBufferSource buffers, int light, float height, double time,
                       float phase, float progress, int stage, int resultColor, float heat, float opacity,
                       CauldronSurface surface, LiquidPigments pigments) {
        // Flat pigment cells supply the texture; their shared corners follow the liquid height field.
        TextureAtlasSprite sprite = sprite("block/white_concrete");
        VertexConsumer consumer = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        Vec3 view = new Vec3(Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector()).scale(-1).normalize();
        Vec3 half = view.add(new Vec3(-0.35, 0.85, 0.38).normalize()).normalize();
        boolean rippling = surface.rippling();
        float flatReflection = rippling ? 0 : reflection(UP, view, half);
        SurfaceCorner[] corners = rippling ? sampleCorners(surface, view, half) : null;
        PoseStack.Pose matrix = pose.last();
        float textureU = (sprite.getU0() + sprite.getU1()) / 2;
        float textureV = (sprite.getV0() + sprite.getV1()) / 2;
        float thickness = stage == 0 ? 0 : Math.clamp(0.25f + progress * 0.75f, 0, 1);
        for (int row = 0; row < GRID; row++) {
            for (int col = 0; col < GRID; col++) {
                double u = (col + 0.5) / GRID, v = (row + 0.5) / GRID;
                int color = colorAt(pigments, u, v, progress, stage, resultColor);
                // The patch field rotates in the same direction as floating objects.
                double patch = LiquidPattern.shade(u, v, phase);
                double offset = 0.5 / GRID;
                double waveShade = 0;
                if (rippling) {
                    double dx = surface.height(u + offset, v) - surface.height(u - offset, v);
                    double dz = surface.height(u, v + offset) - surface.height(u, v - offset);
                    waveShade = Math.clamp((dx + dz) * GRID * 1.2, -0.24, 0.32);
                }
                double shade = patch * (0.16 + 0.42 * thickness)
                        + waveShade + surface.wakeShade(u, v);
                shade = Math.rint(shade * 14) / 14;
                color = shade(color, shade);

                int rim = Math.min(Math.min(row, col), Math.min(GRID - 1 - row, GRID - 1 - col));
                if (rim == 0) color = blend(color, 0xe5effa, 0.075f);
                if (rim < 2 && heat > 0.3f) {
                    int beat = (int)Math.floor(time / 4 + LiquidPattern.hash(col, row) * 5);
                    if (LiquidPattern.hash(col + row * GRID, beat) < heat * (rim == 0 ? 0.09 : 0.025)) {
                        color = blend(color, 0xdce8eb, 0.065f);
                    }
                }
                int alpha = Math.round((175 + thickness * 64 + (rim == 0 ? 20 : 0)) * opacity);
                int cellColor = color;
                LiquidMesh.cell(col, row, GRID, GRID, (cu, cv) ->
                        cellVertex(consumer, matrix, light, textureU, textureV, cu, cv, height, cellColor, alpha,
                                corners, flatReflection));
            }
        }
    }

    private record SurfaceCorner(float height, Vec3 normal, float reflection) {}

    private static SurfaceCorner[] sampleCorners(CauldronSurface surface, Vec3 view, Vec3 half) {
        int stride = GRID + 1;
        SurfaceCorner[] corners = new SurfaceCorner[stride * stride];
        for (int row = 0; row <= GRID; row++) {
            double v = row / (double)GRID;
            for (int col = 0; col <= GRID; col++) {
                double u = col / (double)GRID;
                Vec3 normal = surface.normal(u, v);
                corners[row * stride + col] = new SurfaceCorner(surface.height(u, v), normal,
                        reflection(normal, view, half));
            }
        }
        return corners;
    }

    private static void cellVertex(VertexConsumer consumer, PoseStack.Pose pose, int light, float textureU, float textureV,
                                   double u, double v, float height, int color, int alpha,
                                   SurfaceCorner[] corners, float flatReflection) {
        float x = lerp(MIN, MAX, (float)u), z = lerp(MIN, MAX, (float)v);
        Vec3 normal = UP;
        float reflection = flatReflection;
        if (corners != null) {
            int col = (int)Math.round(u * GRID), row = (int)Math.round(v * GRID);
            SurfaceCorner corner = corners[row * (GRID + 1) + col];
            height += corner.height();
            normal = corner.normal();
            reflection = corner.reflection();
        }
        int reflected = blend(color, 0xe3f1fa, reflection);
        vertex(consumer, pose, x, height, z, textureU, textureV, reflected, Math.min(255, alpha), light,
                (float)normal.x, (float)normal.y, (float)normal.z);
    }

    private static float reflection(Vec3 normal, Vec3 view, Vec3 half) {
        return (float)LiquidMesh.reflection(normal, view, half, 0.17, 0.21, 36);
    }

    private static int shade(int color, double amount) {
        double factor = 1 + Math.clamp(amount, -0.35, 0.32);
        int r = Math.clamp((int)Math.round((color >> 16 & 255) * factor), 0, 255);
        int g = Math.clamp((int)Math.round((color >> 8 & 255) * factor), 0, 255);
        int b = Math.clamp((int)Math.round((color & 255) * factor), 0, 255);
        return r << 16 | g << 8 | b;
    }
    static float levelHeight(int water) { return water == 0 ? 0.26f : (5.5f + 3 * water) / 16; }
    static double normalize(double coordinate) { return (coordinate - MIN) / (MAX - MIN); }

    static float waveHeight(CauldronSurface surface, float x, float z) {
        return surface.height(normalize(x), normalize(z));
    }
    static int colorAt(LiquidPigments pigments, double u, double v, float progress, int stage, int resultColor) {
        if (stage == 0) return WATER;
        float mixed = smooth((progress - 0.45f) / 0.55f);
        if (mixed >= 1) return resultColor;
        LiquidPigments.Sample sample = pigments.sample(u, v);
        int color = pigmentBlend(WATER, sample.color(), (float)(1 - Math.exp(-sample.concentration() * 5)));
        return pigmentBlend(color, resultColor, mixed);
    }
    /** Interpolate hue along the shorter arc while retaining pigment saturation. */
    static int pigmentBlend(int from, int to, float amount) {
        if (amount <= 0) return from;
        if (amount >= 1) return to;
        int ar = from >> 16 & 255, ag = from >> 8 & 255, ab = from & 255;
        int br = to >> 16 & 255, bg = to >> 8 & 255, bb = to & 255;
        int aMax = Math.max(ar, Math.max(ag, ab)), aMin = Math.min(ar, Math.min(ag, ab));
        int bMax = Math.max(br, Math.max(bg, bb)), bMin = Math.min(br, Math.min(bg, bb));
        float aHue = hue(ar, ag, ab, aMax, aMin), bHue = hue(br, bg, bb, bMax, bMin);
        float aSat = aMax == 0 ? 0 : (aMax - aMin) / (float)aMax;
        float bSat = bMax == 0 ? 0 : (bMax - bMin) / (float)bMax;
        if (aSat == 0) aHue = bHue;
        if (bSat == 0) bHue = aHue;
        float turn = (bHue - aHue + 1.5f) % 1 - 0.5f;
        float hue = (aHue + turn * amount + 1) % 1;
        return Mth.hsvToRgb(hue, lerp(aSat, bSat, amount), lerp(aMax, bMax, amount) / 255);
    }

    private static float hue(int r, int g, int b, int max, int min) {
        float chroma = max - min;
        if (chroma == 0) return 0;
        float sector = max == r ? (g - b) / chroma : max == g ? 2 + (b - r) / chroma : 4 + (r - g) / chroma;
        return (sector / 6 + 1) % 1;
    }
    static TextureAtlasSprite sprite(String path) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace(path));
    }

    static void stream(PoseStack pose, MultiBufferSource buffers, int light, Vec3 source, Vec3 destination,
                       float radius, double time, int resultColor) {
        stream(pose, buffers, light, source, destination, radius, time, resultColor, 0, 1, t -> 1);
    }

    static void stream(PoseStack pose, MultiBufferSource buffers, int light, Vec3 source, Vec3 destination,
                       float radius, double time, int resultColor, float tail, float head,
                       java.util.function.DoubleUnaryOperator flow) {
        PourArc arc = new PourArc(source, destination, radius);
        TextureAtlasSprite sprite = sprite("block/white_concrete");
        VertexConsumer consumer = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        float u = (sprite.getU0() + sprite.getU1()) * 0.5f, v = (sprite.getV0() + sprite.getV1()) * 0.5f;
        LiquidMesh.stream(10, 8, (t, side) -> {
            double along = tail + (head - tail) * t;
            streamVertex(consumer, pose.last(), light, arc, along, side, time, u, v, resultColor,
                    flow.applyAsDouble(along));
        });
    }

    private static void streamVertex(VertexConsumer consumer, PoseStack.Pose pose, int light, PourArc arc,
                                     double t, double side, double time, float u, float v, int resultColor,
                                     double flow) {
        Vec3 normal = arc.normal(t, side);
        double pulse = 1 + Math.sin(t * 15 - time * 0.60) * 0.065 * Math.sin(t * Math.PI);
        Vec3 point = arc.point(t).add(normal.scale(arc.radius(t) * pulse * flow));
        int color = blend(resultColor, 0xffffff, (float)(0.06 + 0.10 * Math.max(0, normal.x)));
        vertex(consumer, pose, (float)point.x, (float)point.y, (float)point.z, u, v, color, 230, light,
                (float)normal.x, (float)normal.y, (float)normal.z);
    }

    static void box(PoseStack pose, MultiBufferSource buffers, int light, TextureAtlasSprite texture, int color, int alpha,
                    float x0, float y0, float z0, float x1, float y1, float z1) {
        VertexConsumer c = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose p = pose.last();
        float u0 = texture.getU0(), u1 = texture.getU1(), v0 = texture.getV0(), v1 = texture.getV1();
        quad(c,p,color,alpha,light,u0,u1,v0,v1, 0,1,0, x0,y1,z1,x1,y1,z1,x1,y1,z0,x0,y1,z0);
        quad(c,p,color,alpha,light,u0,u1,v0,v1, 0,-1,0, x0,y0,z0,x1,y0,z0,x1,y0,z1,x0,y0,z1);
        quad(c,p,color,alpha,light,u0,u1,v0,v1, 0,0,1, x0,y0,z1,x1,y0,z1,x1,y1,z1,x0,y1,z1);
        quad(c,p,color,alpha,light,u0,u1,v0,v1, 0,0,-1, x1,y0,z0,x0,y0,z0,x0,y1,z0,x1,y1,z0);
        quad(c,p,color,alpha,light,u0,u1,v0,v1, 1,0,0, x1,y0,z1,x1,y0,z0,x1,y1,z0,x1,y1,z1);
        quad(c,p,color,alpha,light,u0,u1,v0,v1, -1,0,0, x0,y0,z0,x0,y0,z1,x0,y1,z1,x0,y1,z0);
    }

    private static void quad(VertexConsumer c, PoseStack.Pose p, int color, int alpha, int light,
                             float u0, float u1, float v0, float v1, float nx, float ny, float nz, float... xyz) {
        vertex(c,p,xyz[0],xyz[1],xyz[2],u0,v1,color,alpha,light,nx,ny,nz);
        vertex(c,p,xyz[3],xyz[4],xyz[5],u1,v1,color,alpha,light,nx,ny,nz);
        vertex(c,p,xyz[6],xyz[7],xyz[8],u1,v0,color,alpha,light,nx,ny,nz);
        vertex(c,p,xyz[9],xyz[10],xyz[11],u0,v0,color,alpha,light,nx,ny,nz);
    }

    private static void vertex(VertexConsumer c, PoseStack.Pose p, float x, float y, float z, float u, float v,
                               int color, int alpha, int light, float nx, float ny, float nz) {
        c.addVertex(p,x,y,z).setColor((color >> 16) & 255, (color >> 8) & 255, color & 255, alpha)
                .setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p,nx,ny,nz);
    }

    static float smooth(float value) {
        float t = Math.clamp(value,0,1);
        return t*t*(3-2*t);
    }

    static float lerp(float a, float b, float amount) { return a + (b-a)*amount; }

    static int blend(int from, int to, float amount) {
        int r = Math.round(lerp((from >> 16) & 255, (to >> 16) & 255, amount));
        int g = Math.round(lerp((from >> 8) & 255, (to >> 8) & 255, amount));
        int b = Math.round(lerp(from & 255, to & 255, amount));
        return r << 16 | g << 8 | b;
    }
}
