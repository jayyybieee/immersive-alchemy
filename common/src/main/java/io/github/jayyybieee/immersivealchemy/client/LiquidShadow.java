package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Projects textured model faces onto the cauldron, adapted from Diegesis's MIT-licensed carry shadow. */
final class LiquidShadow implements VertexConsumer {
    private static final float SHEAR_X = -0.22f;
    private static final float SHEAR_Z = 0.30f;

    private final VertexConsumer output;
    private final PoseStack.Pose pose;
    private final CauldronSurface surface;
    private final float height, opacity;
    private final int light;
    // Clipping a convex quad against four edges can leave up to eight vertices.
    private final Point[] face = new Point[8];
    private final Point[] scratch = new Point[8];
    private int count, alpha;
    private float x, z, u, v;

    LiquidShadow(PoseStack.Pose pose, VertexConsumer output, CauldronSurface surface, float height, float gap, int light) {
        this.output = output;
        this.pose = pose;
        this.surface = surface;
        this.height = height;
        this.opacity = 0.50f * Math.max(0, 1 - Math.max(0, gap) * 0.8f);
        this.light = light;
    }

    private record Point(float x, float z, float u, float v, float alpha) {
        float coordinate(boolean alongX) { return alongX ? x : z; }

        Point interpolate(Point other, float t) {
            return new Point(BrewLiquid.lerp(x, other.x, t), BrewLiquid.lerp(z, other.z, t),
                    BrewLiquid.lerp(u, other.u, t), BrewLiquid.lerp(v, other.v, t),
                    BrewLiquid.lerp(alpha, other.alpha, t));
        }
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        this.x = (float) (x + y * SHEAR_X);
        this.z = (float) (z + y * SHEAR_Z);
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        this.alpha = alpha;
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        this.u = u;
        this.v = v;
        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) { return this; }

    @Override
    public VertexConsumer uv2(int u, int v) { return this; }

    @Override
    public VertexConsumer normal(float x, float y, float z) { return this; }

    @Override public void defaultColor(int red, int green, int blue, int alpha) { this.alpha = alpha; }
    @Override public void unsetDefaultColor() { this.alpha = 255; }

    @Override
    public void endVertex() {
        face[count++] = new Point(this.x, this.z, u, v, alpha);
        if (count == 4) {
            drawFace();
            count = 0;
        }
    }

    private void drawFace() {
        Point a = face[0], b = face[1], c = face[2];
        // Discard faces pointing away from the light before bending them onto the waves.
        if ((b.z - a.z) * (c.x - a.x) - (b.x - a.x) * (c.z - a.z) <= 0.000001f) return;
        int size = clip(face, scratch, 4, true, BrewLiquid.MIN, true);
        size = clip(scratch, face, size, true, BrewLiquid.MAX, false);
        size = clip(face, scratch, size, false, BrewLiquid.MIN, true);
        size = clip(scratch, face, size, false, BrewLiquid.MAX, false);
        if (size == 4) {
            for (int i = 0; i < size; i++) emit(face[i]);
            return;
        }
        for (int i = 1; i < size - 1; i++) {
            emit(face[0]);
            emit(face[i]);
            emit(face[i + 1]);
            emit(face[i + 1]);
        }
    }

    private static int clip(Point[] input, Point[] output, int size, boolean alongX, float edge, boolean minimum) {
        if (size == 0) return 0;
        int written = 0;
        Point previous = input[size - 1];
        for (int i = 0; i < size; i++) {
            Point next = input[i];
            float from = previous.coordinate(alongX) - edge;
            float to = next.coordinate(alongX) - edge;
            if ((from < 0 && to > 0) || (from > 0 && to < 0)) {
                output[written++] = previous.interpolate(next, from / (from - to));
            }
            if (minimum ? to >= 0 : to <= 0) output[written++] = next;
            previous = next;
        }
        return written;
    }

    private void emit(Point point) {
        float y = height + BrewLiquid.waveHeight(surface, point.x, point.z) + 0.006f;
        output.vertex(pose.pose(), point.x, y, point.z).color(0, 0, 0, Math.round(point.alpha * opacity))
                .uv(point.u, point.v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 1, 0).endVertex();
    }
}
