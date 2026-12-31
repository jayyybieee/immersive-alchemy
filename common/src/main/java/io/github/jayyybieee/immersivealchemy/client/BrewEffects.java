package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import io.github.jayyybieee.immersivealchemy.BrewingCauldron;
import io.github.jayyybieee.styxlib.api.ParticleRenderer;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Small, cauldron-local glints and liquid-colored droplets at world scale. */
final class BrewEffects {
    private static final ResourceLocation GLINT = ResourceLocation.fromNamespaceAndPath("immersive_alchemy", "textures/misc/cauldron_glint.png");
    private static final ResourceLocation REACTION_GLINT = ResourceLocation.fromNamespaceAndPath("immersive_alchemy", "textures/misc/reaction_glint.png");
    private static final ResourceLocation DROPLET = ResourceLocation.fromNamespaceAndPath("immersive_alchemy", "textures/misc/cauldron_droplet.png");

    private static final ResourceLocation[] WISPS = vaporFrames("steam_wisp");
    private static final ResourceLocation[] CLOUDS = vaporFrames("reaction_cloud");


    private BrewEffects() {}

    private static ResourceLocation[] vaporFrames(String name) {
        ResourceLocation[] frames = new ResourceLocation[4];
        for (int frame = 0; frame < frames.length; frame++) {
            frames[frame] = ResourceLocation.fromNamespaceAndPath("immersive_alchemy",
                    "textures/misc/" + name + "_" + frame + ".png");
        }
        return frames;
    }

    private static VertexConsumer vapor(MultiBufferSource buffers, float progress, boolean cloud) {
        ResourceLocation[] frames = cloud ? CLOUDS : WISPS;
        int frame = Math.clamp((int)(progress * frames.length), 0, frames.length - 1);
        return buffers.getBuffer(RenderType.entityNoOutline(frames[frame]));
    }

    static void fire(PoseStack pose, MultiBufferSource buffers, long seed, double time) {
        VertexConsumer embers = buffers.getBuffer(RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite solid = BrewLiquid.sprite("block/white_concrete");
        float u = (solid.getU0() + solid.getU1()) / 2;
        float v = (solid.getV0() + solid.getV1()) / 2;
        // Keep the coal bed below the bowl and inside the four feet.
        for (int i = 0; i < 15; i++) {
            double angle = i * 2.39996;
            float radius = 0.29f * (float)Math.sqrt((i + 0.5) / 15);
            float x = 0.5f + (float)Math.cos(angle) * radius;
            float z = 0.5f + (float)Math.sin(angle) * radius;
            float size = 0.028f + (float)unit(seed + i * 23L) * 0.024f;
            float pulse = 0.5f + 0.5f * (float)Math.sin(time * (0.09 + unit(seed + i * 71L) * 0.09) + i * 1.7);
            float glow = pulse * (1 - radius * 1.9f);
            int color = BrewLiquid.blend(0x502419, 0xffa044, glow);
            int alpha = (int)(155 + glow * 100);
            fireVertex(embers, pose.last(), x-size, 0.012f, z+size, u, v, color, alpha);
            fireVertex(embers, pose.last(), x+size, 0.012f, z+size, u, v, color, alpha);
            fireVertex(embers, pose.last(), x+size, 0.012f, z-size, u, v, color, alpha);
            fireVertex(embers, pose.last(), x-size, 0.012f, z-size, u, v, color, alpha);
        }

        VertexConsumer flame = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite first = BrewLiquid.sprite("block/fire_0");
        TextureAtlasSprite second = BrewLiquid.sprite("block/fire_1");
        for (int i = 0; i < 3; i++) {
            double angle = i * Math.PI * 2 / 3 + unit(seed) * Math.PI * 2;
            float cx = 0.5f + (float)Math.cos(angle) * 0.106f;
            float cz = 0.5f + (float)Math.sin(angle) * 0.106f;
            int id = i + 4;
            float pulse = flamePulse(seed, time, id, 11 + unit(seed + id * 53L) * 21,
                    unit(seed + id * 37L + 1));
            float width = 0.072f + pulse * 0.035f;
            float height = 0.095f + pulse * 0.078f;
            float sway = (float)Math.sin(time * 0.32 + i * 2.3) * 0.022f;
            int tint = BrewLiquid.blend(0xffa756, 0xffe3a1, pulse);
            for (int cross = 0; cross < 2; cross++) {
                double face = angle + cross * Math.PI / 2;
                float dx = (float)Math.cos(face) * width;
                float dz = (float)Math.sin(face) * width;
                TextureAtlasSprite sprite = (i + cross) % 2 == 0 ? first : second;
                fireVertex(flame, pose.last(), cx - dx, 0.015f, cz - dz, sprite.getU0(), sprite.getV1(), tint, 255);
                fireVertex(flame, pose.last(), cx + dx, 0.015f, cz + dz, sprite.getU1(), sprite.getV1(), tint, 255);
                fireVertex(flame, pose.last(), cx + dx * 0.56f + sway, height, cz + dz * 0.56f, sprite.getU1(), sprite.getV0(), tint, 255);
                fireVertex(flame, pose.last(), cx - dx * 0.56f + sway, height, cz - dz * 0.56f, sprite.getU0(), sprite.getV0(), tint, 255);
            }
        }

        // Stagger the four tongues so a flare travels across each opening.
        for (int face = 0; face < 4; face++) {
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(face * 90));
            double period = 11 + unit(seed + face * 53L) * 7;
            double phase = unit(seed + face * 37L + 1);
            float direction = unit(seed + face * 113L + 9) < 0.5 ? -1 : 1;
            for (int tongue = 0; tongue < 4; tongue++) {
                int id = 8 + face * 4 + tongue;
                float strength = flamePulse(seed, time, id, period, phase + tongue * 0.25);
                float lift = (float)Math.sqrt(strength);
                boolean inner = tongue == 1 || tongue == 2;
                float lane = direction * (tongue - 1.5f);
                float center = lane * 0.090f + (float)(unit(seed + id * 43L + 7) - 0.5) * 0.024f;
                float width = inner ? 0.046f + lift * 0.031f : 0.035f + lift * 0.023f;
                float height = inner ? 0.214f + lift * 0.31f : 0.162f + lift * 0.23f;
                float sway = (float)Math.sin(time * (0.22 + unit(seed + id * 59L) * 0.21) + id * 2.13) * 0.043f;
                float curl = Math.signum(lane) * lift * 0.077f;
                TextureAtlasSprite sprite = (face + tongue) % 2 == 0 ? first : second;
                int tint = BrewLiquid.blend(inner ? 0xffa954 : 0xf58a43, 0xffda95, lift);
                flameRibbon(flame, pose.last(), sprite, center, width, height, sway, curl, lift, tint);
            }
            pose.popPose();
        }

        // A few embers escape the taller tongues and drift away from the cauldron's sides.
        embers = buffers.getBuffer(RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS));
        for (int i = 0; i < 3; i++) {
            double period = 24 + i * 9;
            double clock = time + unit(seed + 91 + i) * period;
            double age = clock % period;
            if (age >= 17) continue;
            long key = seed + (long)(clock / period) * 97 + i * 193L;
            double direction = Math.floor(unit(key) * 4) * Math.PI / 2;
            float t = (float)(age / 17);
            float escape = BrewLiquid.smooth(t / 0.40f);
            float rise = Math.max(0, (t - 0.40f) / 0.60f);
            float radius = BrewLiquid.lerp(0.32f, 0.544f, escape) + rise * 0.11f;
            float sideways = (float)(unit(key + 1) - 0.5) * 0.24f + (float)Math.sin(t * 3 + i) * 0.035f;
            float x = 0.5f + (float)Math.cos(direction) * radius - (float)Math.sin(direction) * sideways;
            float z = 0.5f + (float)Math.sin(direction) * radius + (float)Math.cos(direction) * sideways;
            float y = BrewLiquid.lerp(0.065f, 0.148f, escape) + rise * 0.24f;
            billboard(pose, embers, x, y, z, 0.012f * (1 - 0.55f * t),
                    BrewLiquid.blend(0xffdf8a, 0xff762b, t), (int)(220 * Math.sin(t * Math.PI)), LightTexture.FULL_BRIGHT, u, v);
        }
    }

    /** Each tongue has its own changing amplitude, rhythm and flicker. */
    private static float flamePulse(long seed, double time, int id, double period, double offset) {
        double phase = time / period + offset;
        long cycle = (long)Math.floor(phase);
        double local = phase - cycle;
        double amplitude = 0.40 + unit(seed + id * 919L + cycle * 1277L) * 0.60;
        double swell = Math.pow(Math.sin(local * Math.PI), 1.25);
        double flicker = 0.80 + 0.20 * Math.sin(time * 0.65 + id * 1.7);
        return (float)(amplitude * swell * flicker);
    }
    private static void flameRibbon(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite,
                                    float center, float width, float height, float sway, float curl, float lift, int tint) {
        float baseY = 0.015f;
        // The bend is already outside the block at y=0.151, below the 3/16-block underside.
        float bendY = 0.151f;
        float bendZ = 0.525f;
        float bendV = BrewLiquid.lerp(sprite.getV1(), sprite.getV0(), (bendY - baseY) / (height - baseY));
        float bendX = center + sway * 0.22f;
        // Bow away from the iron before curling back toward the wall at the tip.
        float midY = BrewLiquid.lerp(bendY, height, 0.52f);
        float midX = center + sway * 0.68f + curl * 0.48f;
        float midZ = 0.554f + lift * 0.062f;
        float midV = BrewLiquid.lerp(bendV, sprite.getV0(), 0.52f);
        int tipTint = BrewLiquid.blend(tint, 0xff6b35, 0.38f);
        flameEdge(consumer, pose, sprite, center, width, baseY, 0.28f, sprite.getV1(), tint, false);
        flameEdge(consumer, pose, sprite, bendX, width * 0.88f, bendY, bendZ, bendV, tint, true);
        flameEdge(consumer, pose, sprite, bendX, width * 0.88f, bendY, bendZ, bendV, tint, false);
        flameEdge(consumer, pose, sprite, midX, width * 0.62f, midY, midZ, midV, tint, true);
        flameEdge(consumer, pose, sprite, midX, width * 0.62f, midY, midZ, midV, tint, false);
        flameEdge(consumer, pose, sprite, center + sway + curl, width * 0.30f, height, 0.517f, sprite.getV0(), tipTint, true);
    }

    private static void flameEdge(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite,
                                  float x, float width, float y, float z, float v, int tint, boolean upper) {
        float span = upper ? -width : width;
        fireVertex(consumer, pose, x - span, y, z, upper ? sprite.getU1() : sprite.getU0(), v, tint, 255);
        fireVertex(consumer, pose, x + span, y, z, upper ? sprite.getU0() : sprite.getU1(), v, tint, 255);
    }

    private static void fireVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z,
                                   float u, float v, int color, int alpha) {
        vertex(consumer, pose, x, y, z, u, v, color, alpha, LightTexture.FULL_BRIGHT);
    }
    /** A sparse simmer: deep bubbles ascend, smaller bubbles form around the rim and pop into waves. */
    static final class Boiling {
        private final Random random;
        private final List<Bubble> bubbles = new ArrayList<>();
        private double previousTime = Double.NaN;
        private double edgeClock, coreClock;

        Boiling(long seed) { random = new Random(seed ^ 0xE2C57313L); }

        void update(double time, float heat, boolean cooking) {
            double dt = Double.isNaN(previousTime) ? 0 : Math.clamp((time - previousTime) / 20, 0, 0.15);
            previousTime = time;
            Iterator<Bubble> iterator = bubbles.iterator();
            while (iterator.hasNext()) {
                Bubble bubble = iterator.next();
                bubble.age += (float)dt;
                if (bubble.age >= bubble.rise + bubble.life) {
                    iterator.remove();
                }
            }
            float simmer = BrewLiquid.smooth((heat - 0.30f) / 0.70f);
            if (simmer < 0.01f) return;

            edgeClock += dt * simmer * (cooking ? 1.35 : 0.85);
            coreClock += dt * simmer * (cooking ? 6.0 : 3.7);
            if (edgeClock >= 1) {
                edgeClock -= 1;
                if (bubbles.size() < 10) spawn(true);
            }
            if (coreClock >= 1) {
                coreClock -= 1;
                if (bubbles.size() < 10) spawn(false);
            }
        }

        private void spawn(boolean edge) {
            float x = 0.31f + random.nextFloat() * 0.38f;
            float z = 0.31f + random.nextFloat() * 0.38f;
            if (edge) {
                float offset = 0.16f + random.nextFloat() * 0.055f;
                switch (random.nextInt(4)) {
                    case 0 -> x = offset;
                    case 1 -> x = 1 - offset;
                    case 2 -> z = offset;
                    default -> z = 1 - offset;
                }
            }
            bubbles.add(new Bubble(x, z, edge, edge ? 0 : 0.28f + random.nextFloat() * 0.36f,
                    0.28f + random.nextFloat() * 0.22f,
                    (edge ? 0.017f : 0.025f) + random.nextFloat() * 0.012f));
        }

        void renderBubbles(PoseStack pose, MultiBufferSource buffers, float height, int color, int light, CauldronSurface surface) {
            VertexConsumer outlines = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            TextureAtlasSprite solid = BrewLiquid.sprite("block/white_concrete");
            float u = (solid.getU0() + solid.getU1()) / 2, v = (solid.getV0() + solid.getV1()) / 2;
            int tint = boilingTint(color);
            for (Bubble bubble : bubbles) {
                float level = height + BrewLiquid.waveHeight(surface, bubble.x, bubble.z);
                if (bubble.age < bubble.rise) {
                    float t = bubble.age / bubble.rise;
                    float y = level - (1 - t) * 0.125f;
                    pixelBubble(pose, outlines, bubble.x, y, bubble.z, bubble.radius * (0.65f + t * 0.25f),
                            tint, (int)(30 + 100 * t), light, 0, u, v);
                } else {
                    float t = (bubble.age - bubble.rise) / bubble.life;
                    float size = bubble.radius * (0.85f + 0.55f * t);
                    int frame = t < 0.63f ? 0 : t < 0.83f ? 1 : 2;
                    int alpha = (int)(185 * (t < 0.12f ? 0.35f + 0.65f * t / 0.12f : 1 - Math.max(0, t - 0.65f) / 0.35f));
                    pixelBubble(pose, outlines, bubble.x, level + size * 0.29f, bubble.z, size,
                            tint, alpha, light, frame, u, v);
                }
            }
        }

        private static final class Bubble {
            final float x, z, rise, life, radius;
            final boolean edge;
            float age;
            Bubble(float x, float z, boolean edge, float rise, float life, float radius) {
                this.x = x; this.z = z; this.edge = edge; this.rise = rise; this.life = life; this.radius = radius;
            }
        }

    }
    // Original stepped outlines: a glancing highlight, open center, then a broken rim and two flecks.
    private static final String[][] BUBBLE_FRAMES = {
            {"..+++..", ".#...+.", "##....+", "+.....+", ".+...+.", "..+++..", "......."},
            {".......", "..#+...", ".+...+.", "+.....+", ".......", "..+.+..", "......."},
            {".......", ".+...+.", ".......", ".......", "+.....+", ".......", "......." }
    };

    static int boilingTint(int liquidColor) {
        return BrewLiquid.blend(liquidColor, 0xffffff, 0.24f);
    }

    private static void pixelBubble(PoseStack pose, VertexConsumer buffer, float x, float y, float z,
                                    float radius, int tint, int alpha, int light, int frame, float u, float v) {
        pixelSprite(pose, buffer, x, y, z, radius, tint, alpha, light, BUBBLE_FRAMES[frame], 0, u, v);
    }

    private static final String[] SNOWFLAKE = {
            "..+.+..", "...#...", "+..#..+", ".#####.", "+..#..+", "...#...", "..+.+.."
    };

    private static void pixelSprite(PoseStack pose, VertexConsumer buffer, float x, float y, float z,
                                    float radius, int tint, int alpha, int light, String[] pixels, float roll, float u, float v) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        if (roll != 0) pose.mulPose(Axis.ZP.rotation(roll));
        float pixel = 2 * radius / 7;
        for (int row = 0; row < pixels.length; row++) {
            for (int col = 0; col < pixels[row].length(); col++) {
                char mark = pixels[row].charAt(col);
                if (mark == '.') continue;
                int shade = mark == '#' ? BrewLiquid.blend(tint, 0xffffff, 0.6f) : tint;
                int opacity = mark == '#' ? alpha : (int)(alpha * 0.73f);
                float left = -radius + col * pixel;
                float top = radius - row * pixel;
                vertex(buffer, pose.last(), left, top-pixel, u, v, shade, opacity, light);
                vertex(buffer, pose.last(), left+pixel, top-pixel, u, v, shade, opacity, light);
                vertex(buffer, pose.last(), left+pixel, top, u, v, shade, opacity, light);
                vertex(buffer, pose.last(), left, top, u, v, shade, opacity, light);
            }
        }
        pose.popPose();
    }
    /** A colored contact burst, followed by an expanding airborne cloud and magical detonation. */
    static void ingredientReaction(PoseStack pose, MultiBufferSource buffers, long seed, float x, float y, float z,
                                   double age, IngredientReactions.Reaction profile, boolean heated, int light) {
        age /= profile.duration();
        if (age < 0 || age >= 34) return;
        var smoke = profile.smoke();
        var stars = profile.sparkles();
        var fizz = profile.fizz();
        var fireworks = profile.fireworks();
        float spread = profile.surfaceSpread();
        boolean frost = profile.landingStyle() == IngredientReactions.LandingStyle.FROST;

        int tint = smoke.color();
        int pale = BrewLiquid.blend(tint, 0xfff4e8, 0.55f);
        float phase = (float)(unit(seed + 29) * Math.PI * 2);

        // A rolling cloud opens across the basin from the point of impact.
        for (int i = 0; i < smoke.surfaceCount(); i++) {
            Vec3 point = reactionSurfacePoint(seed, i, smoke.surfaceCount(), x, z, spread);
            double delayed = age - reactionDelay(point, x, z) - (i == 0 ? 0 : unit(seed + i * 43L) * 0.8);
            if (delayed < 0) continue;
            float t = (float)(delayed / (19 + unit(seed + i) * 4));
            if (t >= 1) continue;
            float opening = BrewLiquid.smooth(t / 0.13f);
            float fade = opening * (1 - BrewLiquid.smooth((t - 0.27f) / 0.73f));
            double angle = reactionDirection(point, x, z, i * 2.39996 + phase);
            float reach = opening * 0.025f + t * 0.045f;
            float px = (float)point.x + (float)Math.cos(angle) * reach;
            float pz = (float)point.z + (float)Math.sin(angle) * reach;
            float py = y + 0.04f + (float)Math.sqrt(t) * (heated ? 0.47f : 0.40f) + (float)unit(seed + i * 37) * t * 0.12f;
            if (frost) py = y + 0.027f + t * 0.13f;
            float size = (0.045f + opening * 0.13f + t * 0.09f) * smoke.size() * (0.75f + (float)unit(seed + i * 53) * 0.5f);
            vaporBillboard(pose, vapor(buffers, t, true), px, py, pz, size * 1.18f, size * 0.90f,
                    (float)(Math.sin(angle + t * 2) * 22), i % 3 == 0 ? pale : tint, (int)(fade * 204), light);
        }

        // A distinct cloud expands in the air above the cauldron shortly after impact.
        float airX = x;
        float airZ = z;
        float airY = y + profile.airHeight() * (heated ? 1 : 0.86f);
        for (int i = 0; i < smoke.airCount(); i++) {
            double elapsed = age - 5.5 - unit(seed + i * 149L) * 3.5;
            if (elapsed < 0) continue;
            float t = (float)(elapsed / (21 + unit(seed + 140 + i) * 4));
            if (t >= 1) continue;
            float bloom = BrewLiquid.smooth(t / 0.24f);
            float fade = bloom * (1 - BrewLiquid.smooth((t - 0.24f) / 0.76f));
            double angle = i * 2.39996 + phase;
            float reach = 0.035f + bloom * (0.16f + (float)unit(seed + i * 21 + 90) * 0.14f);
            float py = airY + t * 0.30f + (float)Math.sin(i * 2.15) * 0.045f * bloom;
            float cloudSize = (0.065f + bloom * 0.115f + t * 0.075f) * smoke.size();
            vaporBillboard(pose, vapor(buffers, t, true), airX + (float)Math.cos(angle) * reach, py,
                    airZ + (float)Math.sin(angle) * reach, cloudSize * 1.15f, cloudSize,
                    (float)Math.sin(angle + t * 2) * 19, i % 3 == 0 ? tint : pale, (int)(fade * 178), light);
        }

        switch (profile.landingStyle()) {
            case FROST -> reactionFrost(pose, buffers, seed, x, y, z, age, stars, spread, light);
            case HALO -> reactionHalo(pose, buffers, seed, x, y, z, age, stars, profile.airHeight());
            default -> reactionStars(pose, buffers, seed, x, y, z, age, stars, spread, phase, airY);
        }

        // Bright, fast-moving sparks arc outward and leave a short pixel trail.
        fireworkSparks(pose, buffers, seed, x, y + 0.04f, z, age, fireworks.surfaceCount(), fireworks, spread);
        fireworkSparks(pose, buffers, seed ^ 0x729f, airX, airY, airZ, age - 5,
                fireworks.airCount(), fireworks, 0);
        reactionFlames(pose, buffers, seed, x, y, z, age, profile.flames(), spread,
                profile.landingStyle() == IngredientReactions.LandingStyle.QUENCH, light);

        // Bubbles race across the bowl, swell and pop in staggered waves.
        TextureAtlasSprite solid = BrewLiquid.sprite("block/white_concrete");
        VertexConsumer bubbles = buffers.getBuffer(RenderType.entityNoOutline(InventoryMenu.BLOCK_ATLAS));
        float u = (solid.getU0() + solid.getU1()) / 2, v = (solid.getV0() + solid.getV1()) / 2;
        for (int i = 0; i < fizz.count(); i++) {
            Vec3 point = reactionSurfacePoint(seed ^ 0x77c3, i, fizz.count(), x, z, spread);
            double elapsed = age - reactionDelay(point, x, z) - (i == 0 ? 0 : unit(seed + i * 101L) * 1.6);
            if (elapsed < 0 || elapsed >= 12) continue;
            float t = (float)(elapsed / 12);
            int frame = t < 0.65f ? 0 : t < 0.85f ? 1 : 2;
            float size = (0.027f + t * 0.034f) * fizz.size() * (0.72f + (float)unit(seed + i * 67L) * 0.55f);
            float alpha = BrewLiquid.smooth(t / 0.16f) * (1 - BrewLiquid.smooth((t - 0.75f) / 0.25f));
            pixelBubble(pose, bubbles, (float)point.x, y + 0.015f + size * 0.5f + t * 0.075f, (float)point.z,
                    size, fizz.color(), (int)(245 * alpha), LightTexture.FULL_BRIGHT, frame, u, v);
        }
    }

    private static void reactionStars(PoseStack pose, MultiBufferSource buffers, long seed, float x, float y, float z,
                                      double age, IngredientReactions.Emitter stars, float spread, float phase, float airY) {
        int magic = stars.color();
        // Stars erupt across the surface and shimmer as they rise.
        for (int i = 0; i < stars.surfaceCount(); i++) {
            Vec3 point = reactionSurfacePoint(seed ^ 0x51ab, i, stars.surfaceCount(), x, z, spread);
            double elapsed = age - reactionDelay(point, x, z) - (i == 0 ? 0 : unit(seed + i * 83L) * 0.7);
            if (elapsed < 0) continue;
            float t = (float)(elapsed / (14 + unit(seed + i + 41) * 5));
            if (t >= 1) continue;
            double angle = reactionDirection(point, x, z, phase + i * 2.39996);
            float reach = (float)Math.sin(t * Math.PI / 2) * (0.035f + (float)unit(seed + i * 13) * 0.08f);
            float height = 0.045f + (float)Math.sin(t * Math.PI / 2) * (0.34f + (float)unit(seed + i * 19) * 0.40f);
            float fade = BrewLiquid.smooth(t / 0.12f) * (1 - BrewLiquid.smooth((t - 0.50f) / 0.50f));
            float flicker = 0.72f + 0.28f * (float)Math.sin(t * 22 + i * 1.7);
            float size = (0.036f + (float)unit(seed + i * 11) * 0.041f) * (0.7f + fade * 0.55f) * stars.size();
            billboard(pose, sparkle(buffers, i), (float)point.x + (float)Math.cos(angle) * reach, y + height,
                    (float)point.z + (float)Math.sin(angle) * reach, size,
                    i % 4 == 0 ? BrewLiquid.blend(magic, 0xffffff, 0.45f) : magic, (int)(fade * flicker * 245), LightTexture.FULL_BRIGHT);
        }

        // Above the pot, an expanding halo of stars erupts around the airborne smoke.
        for (int i = 0; i < stars.airCount(); i++) {
            double elapsed = age - 6 - (i % 3) * 0.5;
            if (elapsed < 0) continue;
            float t = (float)(elapsed / (15 + unit(seed + i * 71) * 7));
            if (t >= 1) continue;
            double angle = phase + i * Math.PI * 2 / Math.max(1, stars.airCount()) + t * 0.75;
            float expand = (float)Math.sin(t * Math.PI / 2);
            float reach = 0.06f + expand * (0.28f + (float)unit(seed + i * 31 + 111) * 0.18f);
            float rise = 0.035f + expand * (0.10f + (float)unit(seed + i * 17 + 73) * 0.33f) - t * t * 0.10f;
            float envelope = (float)Math.sin(t * Math.PI);
            float twinkle = 0.75f + 0.25f * (float)Math.sin(t * 16 + i * 2.7);
            float size = (0.035f + (float)unit(seed + i * 79) * 0.038f) * (1 - t * 0.38f) * stars.size();
            billboard(pose, sparkle(buffers, i + 1), x + (float)Math.cos(angle) * reach, airY + rise,
                    z + (float)Math.sin(angle) * reach, size,
                    i % 3 == 0 ? BrewLiquid.blend(magic, 0xffffff, 0.45f) : magic, (int)(250 * envelope * twinkle), LightTexture.FULL_BRIGHT);
        }

    }
    private static void reactionFrost(PoseStack pose, MultiBufferSource buffers, long seed, float x, float y, float z,
                                      double age, IngredientReactions.Emitter snow, float spread, int light) {
        float thaw = (float)age / 17;
        if (thaw < 1) {
            float growth = BrewLiquid.smooth(thaw / 0.6f);
            reactionRing(pose, buffers, x, y + 0.022f, z, 0.025f + growth * 0.33f * spread,
                    0.024f * (1 - thaw), snow.color(), (int)(160 * Math.sin(thaw * Math.PI)), true, light);
        }
        int count = snow.surfaceCount() + snow.airCount();
        if (count == 0) return;
        TextureAtlasSprite solid = BrewLiquid.sprite("block/white_concrete");
        float u = (solid.getU0() + solid.getU1()) * 0.5f, v = (solid.getV0() + solid.getV1()) * 0.5f;
        VertexConsumer flakes = buffers.getBuffer(RenderType.entityNoOutline(InventoryMenu.BLOCK_ATLAS));
        for (int i = 0; i < count; i++) {
            boolean airborne = i >= snow.surfaceCount();
            float t = (float)(age - unit(seed + i * 53L) * 4) / (airborne ? 25 : 16);
            if (t <= 0 || t >= 1) continue;
            double angle = i * 2.39996 + unit(seed) * Math.PI * 2;
            float reach = (0.025f + t * 0.43f * spread) * (0.55f + (float)unit(seed + i * 19L) * 0.45f);
            float px = (float)(x + Math.cos(angle) * reach + Math.sin(t * 7 + i) * 0.018 * t);
            float pz = (float)(z + Math.sin(angle) * reach);
            if (!withinLiquid(px, pz)) continue;
            float height = 0.03f + 4 * t * (1 - t) * (airborne ? 0.37f : 0.12f)
                    * (0.6f + (float)unit(seed + i * 31L) * 0.4f);
            float size = (0.014f + (float)unit(seed + i * 17L) * 0.018f) * snow.size() * (1 - 0.55f * t);
            int alpha = (int)(245 * BrewLiquid.smooth(t / 0.10f) * (1 - BrewLiquid.smooth((t - 0.60f) / 0.40f)));
            if (airborne || i % 3 == 0) {
                pixelSprite(pose, flakes, px, y + height, pz, size, snow.color(), alpha, light,
                        SNOWFLAKE, (float)angle + t, u, v);
            } else {
                billboard(pose, flakes, px, y + height, pz, size * 0.38f, snow.color(), alpha, light, u, v);
            }
        }
    }

    private static void reactionHalo(PoseStack pose, MultiBufferSource buffers, long seed, float x, float y, float z,
                                     double age, IngredientReactions.Emitter stars, float height) {
        float t = (float)age / 33;
        float lift = BrewLiquid.smooth(t);
        float cx = BrewLiquid.lerp(x, 0.5f, lift * 0.7f), cz = BrewLiquid.lerp(z, 0.5f, lift * 0.7f);
        float cy = y + 0.035f + height * lift;
        float radius = 0.055f + lift * 0.27f;
        float fade = BrewLiquid.smooth(t / 0.20f) * (1 - BrewLiquid.smooth((t - 0.51f) / 0.49f));
        int ivory = BrewLiquid.blend(stars.color(), 0xffffff, 0.68f);
        reactionRing(pose, buffers, cx, cy, cz, radius, 0.023f, stars.color(), (int)(fade * 48), false, LightTexture.FULL_BRIGHT);
        reactionRing(pose, buffers, cx, cy + 0.001f, cz, radius, 0.005f, ivory, (int)(fade * 158), false, LightTexture.FULL_BRIGHT);

        float phase = (float)(unit(seed) * Math.PI * 2);
        VertexConsumer glints = buffers.getBuffer(RenderType.entityTranslucentEmissive(GLINT));
        for (int i = 0; i < stars.airCount(); i++) {
            double angle = phase + i * Math.PI * 2 / stars.airCount() + t * 1.35;
            float shimmer = (float)Math.pow(0.5 + 0.5 * Math.sin(t * 14 + i * 2.4), 2);
            float size = (0.014f + shimmer * 0.017f) * stars.size();
            vaporBillboard(pose, glints, cx + (float)Math.cos(angle) * radius, cy + 0.005f,
                    cz + (float)Math.sin(angle) * radius, size, size * 1.7f, 0, ivory,
                    (int)(fade * (85 + shimmer * 165)), LightTexture.FULL_BRIGHT);
        }
        for (int i = 0; i < stars.surfaceCount(); i++) {
            float rise = (float)(age - unit(seed + i * 71L) * 9) / 24;
            if (rise <= 0 || rise >= 1) continue;
            double angle = phase + i * 2.39996 + rise * 2;
            float reach = (0.09f + (float)unit(seed + i * 43L) * 0.09f) * (1 - rise * 0.67f);
            float size = (0.014f + (float)unit(seed + i * 23L) * 0.017f) * stars.size();
            billboard(pose, sparkle(buffers, i), cx + (float)Math.cos(angle) * reach,
                    y + 0.04f + rise * height * 0.91f, cz + (float)Math.sin(angle) * reach, size,
                    i % 3 == 0 ? stars.color() : ivory, (int)(205 * Math.sin(rise * Math.PI)), LightTexture.FULL_BRIGHT);
        }
    }

    private static void reactionRing(PoseStack pose, MultiBufferSource buffers, float x, float y, float z,
                                     float radius, float width, int color, int alpha, boolean surface, int light) {
        if (alpha == 0) return;
        TextureAtlasSprite solid = BrewLiquid.sprite("block/white_concrete");
        float u = (solid.getU0() + solid.getU1()) * 0.5f, v = (solid.getV0() + solid.getV1()) * 0.5f;
        VertexConsumer ring = buffers.getBuffer(surface ? RenderType.entityNoOutline(InventoryMenu.BLOCK_ATLAS)
                : RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS));
        float inner = Math.max(0, radius - width), outer = radius + width;
        int segments = 32;
        for (int i = 0; i < segments; i++) {
            if (surface && i % 5 == 3) continue;
            double a = i * Math.PI * 2 / segments, b = (i + 1) * Math.PI * 2 / segments;
            float ax = (float)Math.cos(a), az = (float)Math.sin(a), bx = (float)Math.cos(b), bz = (float)Math.sin(b);
            if (surface && (!withinLiquid(x + outer * ax, z + outer * az)
                    || !withinLiquid(x + outer * bx, z + outer * bz))) continue;
            vertex(ring, pose.last(), x + inner * ax, y, z + inner * az, u, v, color, alpha, light);
            vertex(ring, pose.last(), x + inner * bx, y, z + inner * bz, u, v, color, alpha, light);
            vertex(ring, pose.last(), x + outer * bx, y, z + outer * bz, u, v, color, alpha, light);
            vertex(ring, pose.last(), x + outer * ax, y, z + outer * az, u, v, color, alpha, light);
        }
    }

    private static boolean withinLiquid(float x, float z) {
        return x >= BrewLiquid.MIN && x <= BrewLiquid.MAX && z >= BrewLiquid.MIN && z <= BrewLiquid.MAX;
    }

    static void dissolutionParticles(PoseStack pose, MultiBufferSource buffers, IngredientReactions.Dissolution dissolution, int pigment,
                                     float x, float y, float z, double time, float phase, float remaining) {
        float t = (float)((time * 0.055 + phase * 0.19) % 1);
        if (t < 0 || t > 0.45f) return;
        t /= 0.45f;
        float fade = (float)Math.sin(t * Math.PI) * remaining;
        float size = 0.012f + 0.012f * t;
        int color = BrewLiquid.blend(pigment, 0xffffff, 0.45f);
        boolean magical = dissolution == IngredientReactions.Dissolution.MAGICAL;
        if (magical || dissolution == IngredientReactions.Dissolution.CRYSTALLINE) {
            VertexConsumer particles = magical ? buffers.getBuffer(RenderType.entityTranslucentEmissive(DROPLET))
                    : sparkle(buffers, (int)(phase * 10));
            billboard(pose, particles, x, y + 0.025f + t * 0.10f, z,
                    size, color, (int)(fade * 210), LightTexture.FULL_BRIGHT);
        }
        TextureAtlasSprite solid = BrewLiquid.sprite("block/white_concrete");
        float u = (solid.getU0() + solid.getU1()) / 2, v = (solid.getV0() + solid.getV1()) / 2;
        pixelBubble(pose, buffers.getBuffer(RenderType.entityNoOutline(InventoryMenu.BLOCK_ATLAS)),
                x, y + size * 0.5f + t * 0.035f, z, size, color,
                (int)(fade * 245), LightTexture.FULL_BRIGHT, t < 0.8f ? 0 : 2, u, v);
    }

    private static void fireworkSparks(PoseStack pose, MultiBufferSource buffers, long seed, float x, float y, float z,
                                       double age, int count, IngredientReactions.Emitter profile, float spread) {
        if (age < 0 || age >= 30 || count == 0) return;
        VertexConsumer sparks = buffers.getBuffer(RenderType.entityTranslucentEmissive(DROPLET));
        for (int i = 0; i < count; i++) {
            Vec3 point = reactionSurfacePoint(seed ^ 0x34a7, i, count, x, z, spread);
            double angle = reactionDirection(point, x, z, i * 2.39996 + unit(seed) * Math.PI * 2);
            float delay = reactionDelay(point, x, z);
            float speed = 0.17f + (float)unit(seed + i * 31L) * 0.25f;
            float rise = 0.48f + (float)unit(seed + i * 73L) * 0.55f;
            float life = 11 + (float)unit(seed + i * 13L) * 7;
            for (int trail = 3; trail >= 0; trail--) {
                float t = (float)(age - delay - i % 3 * 0.35 - trail * 0.65) / life;
                if (t < 0 || t >= 1) continue;
                float distance = speed * t;
                float height = rise * t - 0.55f * t * t;
                if (height < 0) continue;
                float size = (0.031f - trail * 0.006f) * profile.size() * (1 - t * 0.5f);
                int color = trail == 0 ? BrewLiquid.blend(profile.color(), 0xffffff, 0.6f) : profile.color();
                billboard(pose, sparks, (float)point.x + (float)Math.cos(angle) * distance, y + height,
                        (float)point.z + (float)Math.sin(angle) * distance, size, color,
                        (int)(255 * (1 - t) * (1 - trail * 0.23f)), LightTexture.FULL_BRIGHT);
            }
        }
    }

    /** The first site is the impact; the remaining sites fill the square liquid opening. */
    static Vec3 reactionSurfacePoint(long seed, int index, int count, float x, float z, float spread) {
        if (index == 0 || count == 1) return new Vec3(x, 0, z);
        index--;
        count--;
        int rows = (int)Math.ceil(Math.sqrt(count));
        int row = index % rows;
        int columns = (count - row + rows - 1) / rows;
        int column = index / rows;
        double jitterX = (unit(seed + index * 89L) - 0.5) * 0.35;
        double jitterZ = (unit(seed + index * 137L + 1) - 0.5) * 0.35;
        double siteX = 0.14 + 0.72 * ((column + 0.5 + jitterX) / columns);
        double siteZ = 0.14 + 0.72 * ((row + 0.5 + jitterZ) / rows);
        return new Vec3(x + (siteX - x) * spread, 0, z + (siteZ - z) * spread);
    }

    static float reactionDelay(Vec3 point, float x, float z) {
        return (float)Math.hypot(point.x - x, point.z - z) * 9;
    }

    private static double reactionDirection(Vec3 point, float x, float z, double fallback) {
        return point.distanceToSqr(x, 0, z) < 0.00001 ? fallback : Math.atan2(point.z - z, point.x - x);
    }

    static float flameHeightScale(Vec3 point, float x, float z) {
        float distance = (float)Math.hypot(point.x - x, point.z - z);
        return 1 - 0.68f * BrewLiquid.smooth(distance / 0.58f);
    }

    private static void reactionFlames(PoseStack pose, MultiBufferSource buffers, long seed, float x, float y, float z,
                                       double age, IngredientReactions.Flames flames, float spread, boolean quench, int light) {
        if (flames.count() == 0 || age >= 30) return;
        RenderType fireLayer = RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite first = BrewLiquid.sprite("block/fire_0");
        TextureAtlasSprite second = BrewLiquid.sprite("block/fire_1");
        TextureAtlasSprite solid = BrewLiquid.sprite("block/white_concrete");
        float u = (solid.getU0() + solid.getU1()) * 0.5f, v = (solid.getV0() + solid.getV1()) * 0.5f;
        for (int i = 0; i < flames.count(); i++) {
            Vec3 point = reactionSurfacePoint(seed ^ 0x34fb, i, flames.count(), x, z, spread);
            float core = flameHeightScale(point, x, z);
            float life = quench ? 8 + 7 * core + (float)unit(seed + i * 53L) * 5 : 19;
            float elapsed = (float)(age - reactionDelay(point, x, z) * 0.82f
                    - (i == 0 ? 0 : unit(seed + i * 23L) * 0.45));
            if (elapsed < 0) continue;
            float t = elapsed / life;
            float cx = (float)point.x, cz = (float)point.z;
            double angle = unit(seed + i * 107L) * Math.PI;
            if (quench && i % 3 == 0) {
                float extinguishing = (elapsed - life * 0.55f) / 12;
                if (extinguishing > 0 && extinguishing < 1) {
                    float puff = (float)Math.sin(extinguishing * Math.PI);
                    float drift = extinguishing * 0.055f;
                    float px = cx + (float)Math.cos(angle) * drift;
                    float pz = cz + (float)Math.sin(angle) * drift;
                    vaporBillboard(pose, vapor(buffers, extinguishing, false), px,
                            y + 0.035f + extinguishing * 0.26f, pz, 0.039f + extinguishing * 0.047f,
                            0.064f + extinguishing * 0.06f, (float)Math.sin(angle) * 0.22f,
                            0xd0c5bb, (int)(155 * puff), light);
                }
            }
            float ember = quench ? (elapsed - life * 0.48f) / 12 : (t - 0.30f) / 0.70f;
            boolean hotEmber = i % 2 == 0 && ember > 0 && ember < 1;
            if (t >= 1 && !hotEmber) continue;
            VertexConsumer fire = buffers.getBuffer(fireLayer);
            if (hotEmber) {
                float drift = ember * 0.13f;
                int emberColor = quench ? BrewLiquid.blend(0xffe0a2, 0xa63619, ember)
                        : BrewLiquid.blend(flames.color(), 0xffffb2, 0.75f);
                billboard(pose, fire, cx + (float)Math.cos(angle) * drift,
                        y + flames.height() * core * (0.46f + ember * 0.65f), cz + (float)Math.sin(angle) * drift,
                        0.015f * (1 - ember * (quench ? 0.65f : 0.5f)), emberColor,
                        (int)(230 * Math.sin(ember * Math.PI)), LightTexture.FULL_BRIGHT, u, v);
            }
            if (t >= 1) continue;
            float swell = BrewLiquid.smooth(t / 0.16f) * (1 - BrewLiquid.smooth((t - 0.46f) / 0.54f));
            float flicker = 0.84f + (float)Math.sin(age * 0.68 + i * 2.1) * 0.16f;
            if (quench) {
                // The last tongues sputter independently as the surface takes their heat.
                flicker *= 1 - 0.55f * BrewLiquid.smooth((t - 0.53f) / 0.34f)
                        * (0.5f + 0.5f * (float)Math.sin(elapsed * 2.4 + i * 1.9));
            }
            float height = flames.height() * core * swell * flicker * (0.9f + (float)unit(seed + i * 67L) * 0.14f);
            float width = (0.065f + 0.32f / (float)Math.sqrt(flames.count())) * flames.size() * (0.6f + swell * 0.4f) * (0.8f + core * 0.55f);
            int color = BrewLiquid.blend(flames.color(), 0xffe8af, 0.3f + flicker * 0.3f);
            int alpha = (int)(255 * swell);
            float taper = 0.68f;
            if (quench) {
                width *= 0.44f + 0.56f * swell;
                taper = 0.24f;
            }
            for (int cross = 0; cross < 2; cross++) {
                TextureAtlasSprite sprite = (i + cross) % 2 == 0 ? first : second;
                double face = angle + cross * Math.PI / 2;
                float dx = (float)Math.cos(face) * width;
                float dz = (float)Math.sin(face) * width;
                float sway = (float)Math.sin(age * 0.4 + i) * (quench ? 0.072f : 0.045f) * swell;
                int baseTint = quench ? BrewLiquid.blend(color, 0xfff4ce, 0.6f * swell) : color;
                int tipTint = quench ? BrewLiquid.blend(flames.color(), 0xbd3512, t * 0.6f) : color;
                fireVertex(fire, pose.last(), cx - dx, y + 0.012f, cz - dz, sprite.getU0(), sprite.getV1(), baseTint, alpha);
                fireVertex(fire, pose.last(), cx + dx, y + 0.012f, cz + dz, sprite.getU1(), sprite.getV1(), baseTint, alpha);
                fireVertex(fire, pose.last(), cx + dx * taper + sway, y + height, cz + dz * taper, sprite.getU1(), sprite.getV0(), tipTint, alpha);
                fireVertex(fire, pose.last(), cx - dx * taper + sway, y + height, cz - dz * taper, sprite.getU0(), sprite.getV0(), tipTint, alpha);
            }
        }
    }

    static void finishedPotion(PoseStack pose, MultiBufferSource buffers, long seed, double age, float height,
                               PotionReactions.Plan plan, boolean heated, int light) {
        if (age < plan.completionTicks()) {
            for (var layer : plan.completion())
                ingredientReaction(pose, buffers, seed + layer.salt(), 0.5f, height, 0.5f, age, layer.reaction(), heated, light);
        } else {
            var ambient = plan.ambientAt(age);
            if (ambient != null) ingredientReaction(pose, buffers, seed + ambient.layer().salt() + ambient.cycle() * 7919L,
                    0.5f, height, 0.5f, ambient.age(), ambient.layer().reaction(), heated, light);
        }
    }

    static void sparkles(PoseStack pose, MultiBufferSource buffers, long seed, double time, float height, float progress) {
        if (progress < 0.03f) return;
        int count = 1 + (int)(progress * 5);
        for (int i = 0; i < count; i++) {
            double period = 24 + i * 3;
            double clock = time + i * 11.7 + unit(seed + i) * 15;
            long cycle = (long)Math.floor(clock / period);
            double age = clock - cycle * period;
            double duration = 10;
            if (age >= duration) continue;

            long key = seed + i * 67L + cycle * 7919L;
            double angle = unit(key) * Math.PI * 2;
            double radius = 0.07 + unit(key + 1) * 0.22;
            float life = (float)(age / duration);
            float fade = (float)Math.sin(life * Math.PI);
            float size = (0.008f + (float)unit(key + 2) * 0.024f) * (0.55f + fade * 0.45f);
            float x = 0.5f + (float)(Math.cos(angle) * radius);
            float z = 0.5f + (float)(Math.sin(angle) * radius);
            float y = height + 0.025f + life * 0.12f;
            int color = switch (Math.floorMod(key, 3)) {
                case 0 -> 0xffedba;
                case 1 -> 0xf8c6ea;
                default -> 0xcacbff;
            };
            billboard(pose, sparkle(buffers, (int)key), x, y, z, size, color, (int)(fade * 205), LightTexture.FULL_BRIGHT);
        }
    }

    static void hoverGlint(PoseStack pose, MultiBufferSource buffers, Vec3 point, float strength) {
        if (strength < 0.025f) return;
        billboard(pose, sparkle(buffers, 0), (float)point.x, (float)point.y, (float)point.z,
                0.018f, 0xffe2ae, (int)(150 * strength), LightTexture.FULL_BRIGHT);
    }

    /** Displaced liquid, air escaping the submerged mouth, and droplets shed on withdrawal. */
    static void scoop(PoseStack pose, MultiBufferSource buffers, int light, float height, float progress,
                      float contact, int color, java.util.function.Function<Float, BottleVisual.Vial> poseAt) {
        if (progress < contact) return;
        double contactAge = (progress - contact) * BrewingCauldron.POUR_TICKS;
        Vec3 touch = poseAt.apply(contact).mouth();
        int highlight = BrewLiquid.blend(color, 0xe3f1ed, 0.68f);
        impact(pose, buffers, light, (float)touch.x, (float)touch.y, (float)touch.z, contactAge, highlight, 0.85f);
        if (progress < BottleVisual.WITHDRAW) {
            float wave = Math.clamp((float)(contactAge / 8), 0, 1);
            reactionRing(pose, buffers, (float)touch.x, height + 0.032f, (float)touch.z,
                    0.045f + 0.18f * wave, 0.009f, highlight, (int)(205 * (1 - wave)), true, light);
        }
        TextureAtlasSprite solid = BrewLiquid.sprite("block/white_concrete");
        VertexConsumer bubbles = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        // Each bubble keeps the position where it escaped from the neck.
        for (int i = 0; i < 3; i++) {
            float released = BottleVisual.CONTACT + i * 0.045f;
            float life = (progress - released) / 0.20f;
            if (life < 0 || life >= 1) continue;
            Vec3 from = poseAt.apply(released).mouth();
            float y = BrewLiquid.lerp((float)from.y, height + 0.055f, BrewLiquid.smooth(life / 0.66f));
            int frame = life < 0.66f ? 0 : life < 0.84f ? 1 : 2;
            pixelBubble(pose, bubbles, (float)(from.x + (i - 1) * 0.075 * life), y, (float)from.z,
                    0.024f + 0.022f * life, highlight, (int)(230 * (1 - life * 0.55f)), light, frame,
                    solid.getU(0.5f), solid.getV(0.5f));
        }
        // Drops peel away under gravity rather than staying attached to the rising glass.
        VertexConsumer drops = buffers.getBuffer(RenderType.entityNoOutline(DROPLET));
        for (int i = 0; i < 3; i++) {
            float released = 0.60f + i * 0.043f;
            float life = (progress - released) / 0.22f;
            if (life < 0 || life >= 1) continue;
            var source = poseAt.apply(released);
            Vec3 from = source.mouth().lerp(source.base(), 0.15 + i * 0.32);
            float y = (float)(from.y - 0.40 * life * life);
            if (y <= height) continue;
            billboard(pose, drops, (float)(from.x + Math.cos(i * 2.4) * life * 0.035),
                    y, (float)(from.z + Math.sin(i * 2.4) * life * 0.035), 0.011f,
                    color, (int)(200 * (1 - life)), light);
        }
    }

    static void impact(PoseStack pose, MultiBufferSource buffers, int light, float x, float y, float z, double age, int color) {
        impact(pose, buffers, light, x, y, z, age, color, 1);
    }

    private static void impact(PoseStack pose, MultiBufferSource buffers, int light, float x, float y, float z,
                               double age, int color, float scale) {
        if (age < 0 || age >= 10) return;
        float life = (float)(age / 10);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityNoOutline(DROPLET));
        for (int i = 0; i < 6; i++) {
            double angle = i * Math.PI * 2 / 6;
            float radius = scale * life * (i % 2 == 0 ? 0.12f : 0.08f);
            float px = Math.clamp(x + (float)Math.cos(angle) * radius, 0.17f, 0.83f);
            float pz = Math.clamp(z + (float)Math.sin(angle) * radius, 0.17f, 0.83f);
            float py = y + 0.02f + scale * (float)Math.sin(life * Math.PI) * (0.11f + (i % 2) * 0.055f);
            billboard(pose, consumer, px, py, pz, 0.012f, color, (int)((1 - life) * 195), light);
        }
    }

    static final int PURIFICATION_TICKS = 28;

    static void purification(PoseStack pose, MultiBufferSource buffers, double age, int color) {
        for (int i = 0; i < 12; i++) {
            float life = (float)((age - i * 0.88) / 18);
            if (life < 0 || life >= 1) continue;
            double angle = i * 0.65 + life * Math.PI * 1.5;
            float radius = life * (0.08f + i * 0.005f);
            float rise = 0.03f + life * 0.37f;
            float fade = (float)Math.sin(Math.PI * life);
            VertexConsumer mist = vapor(buffers, life, false);
            vaporBillboard(pose, mist, (float)Math.cos(angle) * radius, rise, (float)Math.sin(angle) * radius,
                    0.045f + life * 0.052f, 0.055f + life * 0.063f, (float)angle * 0.25f,
                    color, (int)(fade * 175), LightTexture.FULL_BRIGHT);
            if (i % 3 == 0) {
                billboard(pose, sparkle(buffers, i), (float)Math.cos(angle) * radius, rise, (float)Math.sin(angle) * radius,
                        0.015f, BrewLiquid.blend(color, 0xffffff, 0.30f), (int)(fade * 230), LightTexture.FULL_BRIGHT);
            }
        }
    }

    private static VertexConsumer sparkle(MultiBufferSource buffers, int variation) {
        ResourceLocation texture = switch (Math.floorMod(variation, 4)) {
            case 0, 1 -> GLINT;
            case 2 -> REACTION_GLINT;
            default -> DROPLET;
        };
        return buffers.getBuffer(RenderType.entityTranslucentEmissive(texture));
    }

    static void levitation(PoseStack pose, MultiBufferSource buffers, Vec3 base, double time,
                           float strength, float arrival, int color) {
        int mist = BrewLiquid.blend(0xaf93db, color, 0.40f);
        int highlight = BrewLiquid.blend(0xf0ddff, color, 0.22f);
        double turn = time * 0.037;
        // Two loosely interleaved wisps converge under the foot of the flask.
        for (int i = 0; i < 6; i++) {
            float life = (float)((time + i * 7) % 42 / 42);
            double angle = turn + (i % 2) * Math.PI + life * 3.6;
            float radius = BrewLiquid.lerp(0.142f + 0.050f * arrival, 0.042f, BrewLiquid.smooth(life));
            float y = BrewLiquid.lerp(-0.33f - 0.055f * arrival, -0.065f, life);
            float fade = BrewLiquid.smooth(life / 0.23f) * (1 - BrewLiquid.smooth((life - 0.40f) / 0.60f));
            vaporBillboard(pose, vapor(buffers, life, false), (float)(base.x + Math.cos(angle) * radius),
                    (float)(base.y + y), (float)(base.z + Math.sin(angle) * radius),
                    BrewLiquid.lerp(0.043f, 0.023f, life), BrewLiquid.lerp(0.058f, 0.040f, life),
                    (float)Math.sin(angle) * 24, BrewLiquid.blend(mist, highlight, life),
                    (int)(strength * fade * (88 + 40 * arrival)), LightTexture.FULL_BRIGHT);
        }
        // A few pinpricks rise faster through the mist and wink out below the glass.
        for (int i = 0; i < 3; i++) {
            double period = 29 + 9 * i;
            float life = (float)((time + 13 * i) % period / period);
            double angle = turn + i * 2.4 + life * 4.9;
            float radius = BrewLiquid.lerp(0.126f + 0.036f * arrival, 0.054f, life);
            float rise = life * (0.70f + 0.30f * life);
            float y = BrewLiquid.lerp(-0.32f - 0.035f * arrival, -0.050f, rise);
            float envelope = (float)Math.sin(life * Math.PI);
            float twinkle = 0.70f + 0.30f * (float)Math.sin(life * Math.PI * 5 + i);
            billboard(pose, sparkle(buffers, i), (float)(base.x + Math.cos(angle) * radius),
                    (float)(base.y + y), (float)(base.z + Math.sin(angle) * radius),
                    0.005f + 0.006f * envelope * twinkle, i == 1 ? 0xffdda3 : highlight,
                    (int)(strength * envelope * envelope * twinkle * (160 + 60 * arrival)), LightTexture.FULL_BRIGHT);
        }
    }

    private static void vaporBillboard(PoseStack pose, VertexConsumer consumer, float x, float y, float z,
                                       float width, float height, float roll, int color, int alpha, int light) {
        ParticleRenderer.billboard(pose, consumer, Minecraft.getInstance().gameRenderer.getMainCamera().rotation(),
                new Vec3(x, y, z), width, height, roll, color, alpha, light, 0, 1, 1, 0);
    }

    private static void billboard(PoseStack pose, VertexConsumer consumer, float x, float y, float z,
                                  float radius, int color, int alpha, int light) {
        billboard(pose, consumer, x, y, z, radius, color, alpha, light, 0, 1, 1, 0);
    }

    private static void billboard(PoseStack pose, VertexConsumer consumer, float x, float y, float z,
                                  float radius, int color, int alpha, int light, float u, float v) {
        billboard(pose, consumer, x, y, z, radius, color, alpha, light, u, v, u, v);
    }

    private static void billboard(PoseStack pose, VertexConsumer consumer, float x, float y, float z,
                                  float radius, int color, int alpha, int light, float u0, float v0, float u1, float v1) {
        ParticleRenderer.billboard(pose, consumer, Minecraft.getInstance().gameRenderer.getMainCamera().rotation(),
                new Vec3(x, y, z), radius, radius, 0, color, alpha, light, u0, v0, u1, v1);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float u, float v,
                               int color, int alpha, int light) {
        vertex(consumer, pose, x, y, 0, u, v, color, alpha, light);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                               int color, int alpha, int light) {
        consumer.addVertex(pose, x, y, z).setColor((color >> 16) & 255, (color >> 8) & 255, color & 255, Math.clamp(alpha, 0, 255))
                .setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
    }
    private static double unit(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return ((value ^ (value >>> 31)) >>> 11) * 0x1.0p-53;
    }
}
