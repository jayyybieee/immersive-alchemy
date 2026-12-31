package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.jayyybieee.immersivealchemy.BrewingCauldron;
import net.minecraft.util.Mth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import java.util.Arrays;

/** Layered workstation bottle with a physical socket for a separate closure. */
final class BottleVisual {
    private static final SpriteRegion VIAL_ART = new SpriteRegion(3, 2, 9, 12);
    private static final SpriteRegion MOUTH_STRIP_ART = new SpriteRegion(6, 2, 3, 1);
    private static final SpriteRegion CORK_ART = new SpriteRegion(6, 6, 3, 3);
    private static final float ART_SIZE = 16;
    private static final float CORK_RIM_CLEARANCE = 0.0005f;
    private static final float HOVER_SIDE = 0.65f;
    private static final float HOVER_MOUTH_HEIGHT = 1.34f;
    private static final Shape APOTHECARY_VIAL = new Shape("apothecary_flask_glass", "apothecary_flask_liquid",
            0.285f, 0.38f);
    static final Closure CORK = new Closure("bronze_banded_cork", 0.095f, 0.080f, 0.010f, 0.040f);
    static final double CORK_REACH = 0.105;

    private BottleVisual() {}

    record Shape(String glass, String liquid, float width, float height) {
        float depth() { return height / VIAL_ART.height() / 2; }
    }
    // The art uses padded, power-of-two atlas textures. These bounds exclude the transparent padding.
    private record SpriteRegion(int x, int y, int width, int height) {}
    private record LiquidSurface(boolean[] pixels, float upX, float upY) {}
    record Closure(String texture, float width, float height, float tipInset, float insertion) {
        float depth() { return height / CORK_ART.height() / 2; }
        float tipToTop() { return height - tipInset; }
    }

    record Vial(Shape shape, Vec3 base, float angle, float lean) {
        Vial(Vec3 base, float angle, float lean) { this(APOTHECARY_VIAL, base, angle, lean); }

        Vec3 axis() {
            return StationAxes.side(angle - 5).scale(-Math.sin(lean)).add(0, Math.cos(lean), 0);
        }

        Vec3 mouth() { return base.add(axis().scale(shape.height())); }

        Vec3 entry() { return mouth().add(axis().scale(0.008)); }

        Vec3 seated(Closure cap) { return mouth().subtract(axis().scale(cap.insertion())); }

        Vec3 restingCork(double time) {
            return mouth().add(StationAxes.side(angle).scale(0.19))
                    .add(0, 0.16 + Math.sin(time * 0.14 + 1.6) * 0.013, 0);
        }

        Quaternionf rotation() {
            return new Quaternionf().rotationY((float)Math.toRadians(-angle + 5)).rotateZ(lean);
        }
    }

    static Vial hover(float angle, double time, long pourStarted) {
        double elapsed = Mth.clamp(time - pourStarted - BrewingCauldron.POUR_TICKS, 0, 20);
        double damping = BrewLiquid.smooth((float)elapsed / 4) * (1 - BrewLiquid.smooth((float)elapsed / 20));
        double rebound = Math.sin(elapsed * 0.44) * damping;
        double bob = Math.sin(time * 0.097) * 0.023 + Math.sin(time * 0.173 + 0.8) * 0.006;
        double side = HOVER_SIDE + 0.03 + Math.sin(time * 0.073) * 0.019;
        Vec3 center = new Vec3(0.5, HOVER_MOUTH_HEIGHT - APOTHECARY_VIAL.height() / 2
                + bob + 0.052 * rebound, 0.5)
                .add(StationAxes.side(angle).scale(side))
                .add(StationAxes.sideNormal(angle).scale(0.045 + Math.sin(time * 0.112) * 0.011));
        float lean = (float)(Math.sin(time * 0.088 + 0.8) * 0.063 + 0.14 * rebound);
        return centered(center, angle, lean);
    }

    // One timeline drives the mouth, the rising fill and the falling cauldron surface.
    static final float CONTACT = 0.29f, FILLED = 0.50f, WITHDRAW = 0.74f;
    static final double CARRY_HEIGHT = 1.40;
    private static final float APPROACH_LEAN = 0.90f, DIP_LEAN = 1.94f, SCOOP_LEAN = 2.26f;
    private static final float CONTACT_DEPTH = 0.09f, SCOOP_DEPTH = 0.13f;
    private static final float MIN_MOUTH_HEIGHT = 0.38f;

    static float scoopFill(float progress) {
        return BrewLiquid.smooth((progress - CONTACT) / (FILLED - CONTACT));
    }

    static float scoopDrain(float progress) {
        // The level starts falling as the vial takes liquid, with enough left to cover its neck.
        return 0.20f * scoopFill(progress)
                + 0.80f * BrewLiquid.smooth((progress - FILLED) / (WITHDRAW - FILLED));
    }

    static float surfaceContact(float height) {
        double gap = CARRY_HEIGHT - height;
        return CONTACT * (float)(Math.acos(1 - 2 * gap / (gap + CONTACT_DEPTH)) / Math.PI);
    }

    private static Vec3 scoopCenter(double x, double z, float angle) {
        Vec3 side = StationAxes.side(angle - 5);
        // The entire flask, not just the mouth, has to fit through the iron rim.
        double mx = 0.265 * Math.abs(side.x) + 0.035 * Math.abs(side.z);
        double mz = 0.265 * Math.abs(side.z) + 0.035 * Math.abs(side.x);
        return new Vec3(Mth.clamp(x, BrewLiquid.MIN + mx, BrewLiquid.MAX - mx), 0,
                Mth.clamp(z, BrewLiquid.MIN + mz, BrewLiquid.MAX - mz));
    }

    private static Vial centered(Vec3 center, float angle, float lean) {
        Vial orientation = new Vial(Vec3.ZERO, angle, lean);
        return new Vial(center.subtract(orientation.axis().scale(APOTHECARY_VIAL.height() / 2)), angle, lean);
    }

    static Vial scoopPreview(double x, double z, float angle) {
        Vec3 center = aimedCenter(x, z, angle, DIP_LEAN);
        return centered(center.add(0, CARRY_HEIGHT - Math.cos(APPROACH_LEAN) * APOTHECARY_VIAL.height() / 2, 0),
                angle, APPROACH_LEAN);
    }

    private static Vec3 aimedCenter(double x, double z, float angle, float lean) {
        Vec3 offset = StationAxes.side(angle - 5).scale(Math.sin(lean) * APOTHECARY_VIAL.height() / 2);
        return scoopCenter(x + offset.x, z + offset.z, angle);
    }

    static Vial carry(Vec3 mouth, Vial preview, float approach) {
        float lean = BrewLiquid.lerp(0.20f, preview.lean(), approach);
        Vec3 tip = mouth.lerp(preview.mouth(), approach);
        Vial orientation = new Vial(Vec3.ZERO, preview.angle(), lean);
        return new Vial(tip.subtract(orientation.axis().scale(APOTHECARY_VIAL.height())), preview.angle(), lean);
    }

    static Vial scoop(double x, double z, float angle, float initialHeight, float remainingHeight, float progress, Vial hover) {
        float height = BrewLiquid.lerp(initialHeight, remainingHeight, scoopDrain(Math.min(progress, FILLED)));
        if (progress <= 0) return scoopPreview(x, z, angle);
        Vec3 direction = StationAxes.side(angle - 5).scale(-1);
        float entry = Math.min(1, progress / CONTACT);
        float sweep = BrewLiquid.smooth((progress - CONTACT) / (FILLED - CONTACT));
        float scoopLean = BrewLiquid.lerp(DIP_LEAN, SCOOP_LEAN, sweep);
        Vec3 center = aimedCenter(x + direction.x * 0.10 * sweep, z + direction.z * 0.10 * sweep, angle, scoopLean);
        // Tip the opening down into the brew, then sweep it gently through the surface.
        float depth = BrewLiquid.lerp(CONTACT_DEPTH, SCOOP_DEPTH, sweep);
        double submergedMouth = Math.max(MIN_MOUTH_HEIGHT, height - depth);
        Vec3 dipped = new Vec3(center.x, submergedMouth - Math.cos(scoopLean) * APOTHECARY_VIAL.height() / 2, center.z);
        if (progress <= FILLED) {
            float tip = (float)((1 - Math.cos(entry * Math.PI)) / 2);
            float lean = BrewLiquid.lerp(APPROACH_LEAN, scoopLean, tip);
            double mouthY = CARRY_HEIGHT + (submergedMouth - CARRY_HEIGHT) * tip;
            return centered(new Vec3(center.x, mouthY - Math.cos(lean) * APOTHECARY_VIAL.height() / 2, center.z), angle, lean);
        }
        // Clear the rim before carrying the filled vial sideways to its corking position.
        float rise = BrewLiquid.smooth((progress - FILLED) / (WITHDRAW - FILLED));

        // Freeze the starting depth at the end of the fill; the drain continues during withdrawal.
        Vec3 clear = new Vec3(center.x, 1.30, center.z);
        Vec3 raised = dipped.lerp(clear, rise);
        float roll = BrewLiquid.smooth((rise - 0.30f) / 0.70f);
        float travel = BrewLiquid.smooth((progress - WITHDRAW) / (1 - WITHDRAW));
        float arc = 4 * travel * (1 - travel);
        Vec3 hoverCenter = hover.base().add(hover.axis().scale(hover.shape().height() / 2));
        return centered(raised.lerp(hoverCenter, travel).add(0, 0.067 * arc, 0), angle,
                BrewLiquid.lerp(BrewLiquid.lerp(SCOOP_LEAN, 0, roll), hover.lean(), travel) - 0.12f * arc);
    }
    static void bottle(PoseStack pose, MultiBufferSource buffers, int light, Vial vial, float fill, int color) {
        Vec3 base = vial.base();
        Shape shape = vial.shape();
        pose.pushPose();
        pose.translate(base.x, base.y, base.z);
        pose.mulPose(vial.rotation());
        PoseStack.Pose transform = pose.last();

        if (fill > 0.001f) {
            VertexConsumer liquid = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
            TextureAtlasSprite pigment = sprite(shape.liquid());
            int tint = 0xff000000 | color;
            boolean[] wetPixels = fill < 1 ? partialFill(pigment, shape, vial.lean(), fill) : null;
            LiquidSurface surface = new LiquidSurface(wetPixels, (float)Math.sin(vial.lean()), (float)Math.cos(vial.lean()));
            // Leave a small gap so the glass and liquid faces never share a depth.
            float depth = shape.depth() - 0.0005f;
            extrudedSprite(liquid, transform, light, tint, pigment, VIAL_ART,
                    shape.width(), shape.height(), depth, surface);
        }
        VertexConsumer glass = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        extrudedSprite(glass, transform, light, 0xffffffff, sprite(shape.glass()), VIAL_ART,
                shape.width(), shape.height(), shape.depth(), null);
        spriteFaces(glass, transform, light, 0xffffffff, sprite("apothecary_flask_reflections"), VIAL_ART,
                -shape.width() / 2, 0, shape.width() / 2, shape.height(), shape.depth());
        float stripHeight = shape.height() * MOUTH_STRIP_ART.height() / VIAL_ART.height();
        float stripWidth = shape.width() * MOUTH_STRIP_ART.width() / VIAL_ART.width();
        float stripBack = -shape.depth();
        float stripFront = CORK.depth() - CORK_RIM_CLEARANCE;
        pose.translate(0, shape.height() - stripHeight, (stripFront + stripBack) / 2);
        extrudedSprite(glass, pose.last(), light, 0xffffffff, sprite("apothecary_flask_mouth_strip"), MOUTH_STRIP_ART,
                stripWidth, stripHeight, (stripFront - stripBack) / 2, null);
        pose.popPose();
    }

    static void closure(PoseStack pose, MultiBufferSource buffers, int light, Vial vial, Closure cap, Vec3 tip, float scale) {
        pose.pushPose();
        pose.translate(tip.x, tip.y, tip.z);
        pose.mulPose(vial.rotation());
        pose.scale(scale, scale, scale);
        // Cover the flush rim from behind while keeping the cork's front face in place.
        float corkBack = -vial.shape().depth() - CORK_RIM_CLEARANCE;
        float corkFront = cap.depth();
        pose.translate(0, -cap.tipInset(), (corkFront + corkBack) / 2);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        extrudedSprite(consumer, pose.last(), light, 0xffffffff, sprite(cap.texture()), CORK_ART,
                cap.width(), cap.height(), (corkFront - corkBack) / 2, null);
        pose.popPose();
    }

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(new ResourceLocation("immersive_alchemy", "item/" + name));
    }

    private static boolean[] partialFill(TextureAtlasSprite pigment, Shape shape, float lean, float fill) {
        SpriteRegion art = VIAL_ART;
        float pixelWidth = shape.width() / art.width(), pixelHeight = shape.height() / art.height();
        double[] levels = new double[art.width() * art.height()];
        double[] projected = new double[levels.length];
        Arrays.fill(projected, Double.POSITIVE_INFINITY);
        double sin = Math.sin(lean), cos = Math.cos(lean);
        int count = 0;
        // Fill the lowest pixels in world space so the liquid pools while the bottle tilts.
        for (int row = 0; row < art.height(); row++) {
            double y = shape.height() - (row + 0.5) * pixelHeight;
            for (int col = 0; col < art.width(); col++) {
                if (!occupied(pigment, art, null, col, row)) continue;
                double x = -shape.width() / 2 + (col + 0.5) * pixelWidth;
                projected[row * art.width() + col] = levels[count++] = x * sin + y * cos;
            }
        }
        boolean[] wetPixels = new boolean[projected.length];
        if (count > 0) {
            Arrays.sort(levels, 0, count);
            double meniscus = levels[(int)Math.ceil(fill * count) - 1];
            for (int i = 0; i < wetPixels.length; i++) wetPixels[i] = projected[i] <= meniscus;
        }
        return wetPixels;
    }

    private static void extrudedSprite(VertexConsumer consumer, PoseStack.Pose pose, int light, int tint,
                                       TextureAtlasSprite sprite, SpriteRegion art,
                                       float width, float height, float depth, LiquidSurface liquid) {
        boolean[] mask = liquid == null ? null : liquid.pixels();
        if (liquid == null)
            spriteFaces(consumer, pose, light, tint, sprite, art, -width / 2, 0, width / 2, height, depth);
        float pixelWidth = width / art.width(), pixelHeight = height / art.height();
        for (int row = 0; row < art.height(); row++) {
            float top = height - row * pixelHeight, bottom = height - (row + 1) * pixelHeight;
            for (int col = 0; col < art.width(); col++) {
                if (!occupied(sprite, art, mask, col, row)) continue;
                float left = -width / 2 + col * pixelWidth, right = -width / 2 + (col + 1) * pixelWidth;
                boolean leftEdge = !occupied(sprite, art, mask, col - 1, row);
                boolean rightEdge = !occupied(sprite, art, mask, col + 1, row);
                boolean topEdge = !occupied(sprite, art, mask, col, row - 1);
                boolean bottomEdge = !occupied(sprite, art, mask, col, row + 1);
                float upX = liquid == null ? 0 : liquid.upX(), upY = liquid == null ? 0 : liquid.upY();
                if (liquid != null) {
                    // The brighter band follows the exposed surface as the bottle tips.
                    float across = Math.max(leftEdge ? -upX : 0, rightEdge ? upX : 0);
                    float along = Math.max(topEdge ? upY : 0, bottomEdge ? -upY : 0);
                    int faceTint = liquidHighlight(tint, 0.18f * Math.max(across, along));
                    spriteFaces(consumer, pose, light, faceTint, sprite,
                            new SpriteRegion(art.x() + col, art.y() + row, 1, 1),
                            left, bottom, right, top, depth);
                }
                float u = sprite.getU((art.x() + col + 0.5f) / ART_SIZE);
                float v = sprite.getV((art.y() + row + 0.5f) / ART_SIZE);
                if (leftEdge)
                    edge(consumer, pose, light, liquidHighlight(tint, -0.30f * upX), u, v, depth, left, top, left, bottom);
                if (rightEdge)
                    edge(consumer, pose, light, liquidHighlight(tint, 0.30f * upX), u, v, depth, right, bottom, right, top);
                if (topEdge)
                    edge(consumer, pose, light, liquidHighlight(tint, 0.30f * upY), u, v, depth, right, top, left, top);
                if (bottomEdge)
                    edge(consumer, pose, light, liquidHighlight(tint, -0.30f * upY), u, v, depth, left, bottom, right, bottom);
            }
        }
    }

    static int liquidHighlight(int tint, float amount) {
        return amount > 0 ? 0xff000000 | BrewLiquid.blend(tint, 0xffffff, amount) : tint;
    }

    private static boolean occupied(TextureAtlasSprite sprite, SpriteRegion art, boolean[] mask, int col, int row) {
        if (col < 0 || col >= art.width() || row < 0 || row >= art.height()) return false;
        if (mask != null) return mask[row * art.width() + col];
        var image = sprite.contents();
        int x = (int)((art.x() + col + 0.5f) / ART_SIZE * image.width());
        int y = (int)((art.y() + row + 0.5f) / ART_SIZE * image.height());
        return !image.isTransparent(0, x, y);
    }

    private static void edge(VertexConsumer consumer, PoseStack.Pose pose, int light, int tint,
                             float u, float v, float depth, float ax, float ay, float bx, float by) {
        float nx = Math.signum(by - ay), ny = Math.signum(ax - bx);
        vertex(consumer, pose, light, tint, ax, ay, -depth, u, v, nx, ny, 0);
        vertex(consumer, pose, light, tint, bx, by, -depth, u, v, nx, ny, 0);
        vertex(consumer, pose, light, tint, bx, by, depth, u, v, nx, ny, 0);
        vertex(consumer, pose, light, tint, ax, ay, depth, u, v, nx, ny, 0);
    }

    private static void spriteFaces(VertexConsumer consumer, PoseStack.Pose pose, int light, int tint,
                                    TextureAtlasSprite sprite, SpriteRegion art,
                                    float left, float bottom, float right, float top, float depth) {
        float u0 = sprite.getU(art.x() / ART_SIZE), u1 = sprite.getU((art.x() + art.width()) / ART_SIZE);
        float v0 = sprite.getV(art.y() / ART_SIZE), v1 = sprite.getV((art.y() + art.height()) / ART_SIZE);
        vertex(consumer, pose, light, tint, left, bottom, depth, u0, v1, 0, 0, 1);
        vertex(consumer, pose, light, tint, right, bottom, depth, u1, v1, 0, 0, 1);
        vertex(consumer, pose, light, tint, right, top, depth, u1, v0, 0, 0, 1);
        vertex(consumer, pose, light, tint, left, top, depth, u0, v0, 0, 0, 1);
        vertex(consumer, pose, light, tint, right, bottom, -depth, u1, v1, 0, 0, -1);
        vertex(consumer, pose, light, tint, left, bottom, -depth, u0, v1, 0, 0, -1);
        vertex(consumer, pose, light, tint, left, top, -depth, u0, v0, 0, 0, -1);
        vertex(consumer, pose, light, tint, right, top, -depth, u1, v0, 0, 0, -1);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, int light, int tint,
                               float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        consumer.vertex(pose.pose(), x, y, z).color(tint >> 16 & 255, tint >> 8 & 255, tint & 255, tint >>> 24)
                .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), nx, ny, nz).endVertex();
    }
}
