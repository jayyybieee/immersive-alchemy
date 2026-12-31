package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.google.gson.JsonObject;
import io.github.jayyybieee.immersivealchemy.BrewingAction;
import io.github.jayyybieee.immersivealchemy.BrewingCauldron;
import io.github.jayyybieee.immersivealchemy.GrimoireDiscoveries;
import io.github.jayyybieee.styxlib.api.HotbarLayout;
import io.github.jayyybieee.styxlib.api.PointerRay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GripChecks {
    public static void main(String[] args) {
        io.github.jayyybieee.immersivealchemy.CheckBootstrap.initialize();
        if (StirringFocus.barStart(List.of(), null, 0) != 0)
            throw new AssertionError("An empty station hotbar must render without a selection");
        var supplies = List.of(BrewingAction.WATER_BUCKET, BrewingAction.SPOON, BrewingAction.BOTTLE);
        if (StirringFocus.barStart(supplies, null, 2) != 0
                || StirringFocus.barStart(supplies, BrewingAction.BOTTLE, 2) != 1)
            throw new AssertionError("Station hotbar must keep its visible slots in bounds");
        HotbarLayout empty = new HotbarLayout(320, 240, 0, 22, 7);
        if (empty.slotAt(empty.x(), empty.y()) != -1)
            throw new AssertionError("An empty station hotbar must not expose a selectable slot");
        // Bucket preview and committed pour share one lip, timeline and basin target.
        float inFlight = BucketVisual.CONTACT_START - BucketVisual.STREAM_TRAVEL / 2;
        float draining = BucketVisual.CONTACT_END - BucketVisual.STREAM_TRAVEL / 2;
        if (BucketVisual.streamHead(inFlight) <= 0 || BucketVisual.streamHead(inFlight) >= 1
                || BucketVisual.streamTail(inFlight) != 0 || BucketVisual.fill(inFlight) != 0
                || BucketVisual.remaining(inFlight) >= 1)
            throw new AssertionError("The bucket must drain before the stream hits the cauldron");
        if (BucketVisual.streamHead(draining) != 1 || BucketVisual.streamTail(draining) <= 0
                || BucketVisual.streamTail(draining) >= 1 || BucketVisual.fill(draining) >= 1
                || !BucketVisual.empty(BucketVisual.remaining(draining)) || BucketVisual.streamTail(1) != 1)
            throw new AssertionError("The stream must keep falling after the bucket empties");
        for (int angle = 0; angle < 360; angle += 90) {
            Vec3 cursor = new Vec3(0.5, BucketVisual.CENTER_HEIGHT, 0.5);
            Vec3 target = BucketVisual.targetFromCenter(cursor, angle);
            for (boolean aligned : new boolean[]{false, true}) {
                var held = BucketVisual.preview(target, angle, aligned);
                if (held.center().distanceTo(cursor) > 1e-6 || held.world(BucketVisual.LIP).distanceTo(held.lip()) > 1e-6)
                    throw new AssertionError("Bucket cursor and rendered pouring lip must remain aligned");
            }
            for (float x : new float[]{0.24f, 0.5f, 0.76f}) {
                for (float z : new float[]{0.24f, 0.5f, 0.76f}) {
                    var previewBucket = BucketVisual.preview(new Vec3(x, BucketVisual.LIP_HEIGHT, z), angle, true);
                    var startBucket = BucketVisual.pour(x, z, angle, 0);
                    if (!previewBucket.equals(startBucket)) throw new AssertionError("Bucket pour jumps from its preview");
                    float last = 0;
                    for (int step = 0; step <= 100; step++) {
                        float t = step / 100f;
                        float fill = BucketVisual.fill(t);
                        var bucket = BucketVisual.pour(x, z, angle, t);
                        float height = BrewLiquid.lerp(BrewLiquid.levelHeight(0), BrewLiquid.levelHeight(3), fill);
                        Vec3 impact = BucketVisual.impact(x, z, angle, height);
                        if (fill < last || fill > 1 || bucket.scale() <= 0 || BucketVisual.empty(1 - fill) != (fill >= 0.999f))
                            throw new AssertionError("Invalid bucket fill progress");
                        if (BucketVisual.flow(t) > 0 && (impact.y >= bucket.lip().y
                                || impact.x < BrewLiquid.MIN || impact.x > BrewLiquid.MAX
                                || impact.z < BrewLiquid.MIN || impact.z > BrewLiquid.MAX))
                            throw new AssertionError("Bucket stream misses the cauldron");
                        for (double px : new double[]{-BucketVisual.ITEM_SIZE / 2, BucketVisual.ITEM_SIZE / 2})
                            for (double py : new double[]{-BucketVisual.ITEM_SIZE / 2, BucketVisual.ITEM_SIZE / 2})
                                for (double pz : new double[]{-BucketVisual.ITEM_SIZE / 32, BucketVisual.ITEM_SIZE / 32})
                                    if (bucket.world(new Vec3(px, py, pz)).y < 1)
                                        throw new AssertionError("Bucket clips the cauldron rim");
                        last = fill;
                    }
                    if (last != 1 || BucketVisual.pour(x, z, angle, 1).tilt() != 0)
                        throw new AssertionError("Bucket must empty and return upright");
                }
            }
        }
        // A direct fill is a mouth-first scoop. Check every fill level and camera orientation.
        long pourStarted = 100;
        double arrival = pourStarted + BrewingCauldron.POUR_TICKS;
        double midway = arrival + 4;
        var lifting = BottleVisual.hover(30, midway, pourStarted);
        var idle = BottleVisual.hover(30, midway, Long.MIN_VALUE);
        if (lifting.base().y <= idle.base().y || lifting.lean() <= idle.lean())
            throw new AssertionError("A fresh vial should rise and rock as it settles into its hover");
        double settled = arrival + 20;
        if (!BottleVisual.hover(30, settled, pourStarted).equals(BottleVisual.hover(30, settled, Long.MIN_VALUE)))
            throw new AssertionError("Settling should return to the same hover as a saved open vial");
        for (int water = 1; water <= 3; water++) {
            float initial = BrewLiquid.levelHeight(water), remaining = BrewLiquid.levelHeight(water - 1);
            for (int angle = 0; angle < 360; angle += 15) {
                var hover = BottleVisual.hover(angle, arrival, pourStarted);
                if (!hover.equals(BottleVisual.hover(angle, arrival, Long.MIN_VALUE)))
                    throw new AssertionError("The settling motion must start at the scoop's hover target");
                for (double x : new double[]{0.13, 0.5, 0.87}) {
                    for (double z : new double[]{0.13, 0.5, 0.87}) {
                        var preview = BottleVisual.scoopPreview(x, z, angle);
                        var start = BottleVisual.scoop(x, z, angle, initial, remaining, 0, hover);
                        if (start.base().distanceTo(preview.base()) > 1e-6 || start.lean() != preview.lean())
                            throw new AssertionError("Bottle scoop must start at the dragged preview");
                        Vec3 cursor = new Vec3(x, BottleVisual.CARRY_HEIGHT, z);
                        if (BottleVisual.carry(cursor, preview, 0).mouth().distanceTo(cursor) > 1e-6
                                || BottleVisual.carry(cursor, preview, 1).base().distanceTo(preview.base()) > 1e-6)
                            throw new AssertionError("Bottle carry must ease from the pointer into the scoop preview");
                        float touch = BottleVisual.surfaceContact(initial);
                        Vec3 firstContact = BottleVisual.scoop(x, z, angle, initial, remaining, touch, hover).mouth();
                        if (Math.abs(firstContact.y - initial) > 1e-6 || BottleVisual.scoopDrain(touch) != 0)
                            throw new AssertionError("Splash must start when the bottle mouth reaches the surface");
                        var filled = BottleVisual.scoop(x, z, angle, initial, remaining, BottleVisual.FILLED, hover);
                        float fillSurface = BrewLiquid.lerp(initial, remaining, BottleVisual.scoopDrain(BottleVisual.FILLED));
                        if (filled.base().y < fillSurface + 0.09)
                            throw new AssertionError("The filled vial body should be visible while the mouth is submerged");
                        float lastFill = 0, lastDrain = 0;
                        for (int step = 0; step <= 100; step++) {
                            float progress = step / 100f;
                            float fill = BottleVisual.scoopFill(progress), drain = BottleVisual.scoopDrain(progress);
                            float surface = BrewLiquid.lerp(initial, remaining, drain);
                            var vial = BottleVisual.scoop(x, z, angle, initial, remaining, progress, hover);
                            if (fill < lastFill || drain < lastDrain)
                                throw new AssertionError("Bottle fill and cauldron drain must be monotonic");
                            if (fill > 0 && drain == 0)
                                throw new AssertionError("Cauldron must start draining as the bottle fills");
                            if (progress >= BottleVisual.CONTACT && progress <= BottleVisual.FILLED) {
                                Vec3 mouth = vial.mouth();
                                if (mouth.y > surface - 0.08 || vial.axis().y >= 0
                                        || mouth.x < BrewLiquid.MIN || mouth.x > BrewLiquid.MAX
                                        || mouth.z < BrewLiquid.MIN || mouth.z > BrewLiquid.MAX)
                                    throw new AssertionError("Scooping requires a submerged opening inside the basin: " + mouth);
                            }
                            if (progress <= BottleVisual.WITHDRAW) {
                                // The conservative bounding box stays inside the basin until the flask is lifted.
                                for (float px : new float[]{-vial.shape().width() / 2, vial.shape().width() / 2}) {
                                    for (float py : new float[]{0, vial.shape().height()}) {
                                        for (float pz : new float[]{-vial.shape().depth(), vial.shape().depth()}) {
                                            var corner = vial.rotation().transform(new org.joml.Vector3f(px, py, pz));
                                            Vec3 world = vial.base().add(corner.x, corner.y, corner.z);
                                            if (world.x < BrewLiquid.MIN - 0.002 || world.x > BrewLiquid.MAX + 0.002
                                                    || world.z < BrewLiquid.MIN - 0.002 || world.z > BrewLiquid.MAX + 0.002)
                                                throw new AssertionError("Bottle scoop intersects the basin: " + world);
                                        }
                                    }
                                }
                            }
                            // The glass neck is narrower than the body. Check these two
                            // conservative outline sections for clearance above the iron floor.
                            for (int section = 0; section < 2; section++) {
                                float halfWidth = vial.shape().width() * (section == 0 ? 0.5f : 0.25f);
                                float shoulder = vial.shape().height() * 0.625f;
                                for (float px : new float[]{-halfWidth, halfWidth}) {
                                    for (float py : section == 0 ? new float[]{0, shoulder}
                                            : new float[]{shoulder, vial.shape().height()}) {
                                        var corner = vial.rotation().transform(new org.joml.Vector3f(px, py, 0));
                                        if (vial.base().y + corner.y < 0.25)
                                            throw new AssertionError("Bottle glass intersects the basin floor at water level "
                                                    + water + " and progress " + progress);
                                    }
                                }
                            }
                            lastFill = fill;
                            lastDrain = drain;
                        }
                        var end = BottleVisual.scoop(x, z, angle, initial, remaining, 1, hover);
                        if (end.base().distanceTo(hover.base()) > 1e-6 || end.lean() != hover.lean()
                                || lastFill != 1 || lastDrain != 1)
                            throw new AssertionError("Bottle scoop must finish at the corking pose with a full vial");
                    }
                }
            }
        }
        Vec3 camera = new Vec3(1.8, 2.65, -1.2);
        Vec3 anchor = new Vec3(0, 0.9, -0.05);
        for (int angle = 0; angle < 360; angle += 45) {
            for (float radial : new float[]{0, 0.025f, 0.1f, 0.2f}) {
                UtensilPose target = UtensilPose.spoon(BlockPos.ZERO, angle, radial, radial == 0 ? 0 : 1);
                Vec3 clicked = target.anchorWorld(anchor);
                PointerRay ray = new PointerRay(camera, clicked.subtract(camera));
                UtensilPose solved = UtensilPose.held(BlockPos.ZERO, ray, anchor, target, 1.35f);
                double error = solved.anchorWorld(anchor).subtract(camera).cross(ray.direction()).length();
                if (error > 0.012) throw new AssertionError("Grip alignment error " + error);
                if (solved.bowl().subtract(new Vec3(0.5, 0.35, 0.5)).horizontalDistance() > 0.221)
                    throw new AssertionError("Stick exceeds travel");
                if (target.stickAnchor(ray, 0.9) == null)
                    throw new AssertionError("Visible stick could not be picked");
            }
        }
        UtensilPose prior = UtensilPose.spoon(BlockPos.ZERO, 0, 0.075f, 1);
        boolean resistanceChangedMotion = false;
        for (float radial : new float[]{0.10f, 0.14f, 0.18f, 0.22f}) {
            UtensilPose target = UtensilPose.spoon(BlockPos.ZERO, 0, radial, 1);
            PointerRay ray = new PointerRay(camera, target.anchorWorld(anchor).subtract(camera));
            UtensilPose free = UtensilPose.held(BlockPos.ZERO, ray, anchor, prior, 0);
            UtensilPose resisted = UtensilPose.held(BlockPos.ZERO, ray, anchor, prior, 1.35f);
            if (resisted.anchorWorld(anchor).subtract(camera).cross(ray.direction()).length() > 0.012)
                throw new AssertionError("Resistance pulled the grip away from the cursor");
            if (resisted.bowl().distanceTo(prior.bowl()) < free.bowl().distanceTo(prior.bowl()) - 0.001)
                resistanceChangedMotion = true;
        }
        if (!resistanceChangedMotion) throw new AssertionError("Resistance did not affect submerged tool motion");
        // Distinct, saturated ingredient hues must remain vibrant all the way through the transition.
        int[] colors = { BrewLiquid.WATER, BrewLiquid.WART, BrewLiquid.MELON, BrewLiquid.HEALING };
        for (int stage = 0; stage < colors.length - 1; stage++) {
            for (int i = 0; i <= 100; i++) {
                int color = BrewLiquid.pigmentBlend(colors[stage], colors[stage + 1], i / 100f);
                int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
                int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                if (chroma < 65) throw new AssertionError("Muddy pigment at stage " + stage + " step " + i);
            }
        }
        var pigments = new io.github.jayyybieee.styxlib.api.LiquidPigments();
        pigments.deposit(0.5, 0.5, 0.12, BrewLiquid.WART, 100);
        if (BrewLiquid.colorAt(pigments, 0.1, 0.1, 0, 1, BrewLiquid.HEALING) != BrewLiquid.WATER)
            throw new AssertionError("Ingredient pigment appeared outside its deposit");
        int two = BrewLiquid.colorAt(pigments, 0.5, 0.5, 0, 2, BrewLiquid.HEALING);
        pigments.deposit(0.5, 0.5, 0.12, 0x00ee55, 100);
        int third = BrewLiquid.colorAt(pigments, 0.5, 0.5, 0, 3, BrewLiquid.HEALING);
        if (third == two) throw new AssertionError("Third pigment did not enter the liquid");
        for (int count : new int[]{1, 2, 3}) {
            int color = BrewLiquid.colorAt(pigments, 0.5, 0.5, 1, count, BrewLiquid.HEALING);
            if (color != BrewLiquid.HEALING) throw new AssertionError("Finished pigment differs at " + count + " ingredients");
        }
        checkStirringFlow();
        checkBottleTint();
        checkLiquidShadow();
        checkFragmentCirculation();
        checkIngredientFragments();
        checkReactionCoverage();
        checkPotionReactions();
        checkEffectReactions();
        io.github.jayyybieee.immersivealchemy.GrimoireChecks.run();
        checkGrimoireMotion();
        checkGrimoireCatalogTurns();
        checkGrimoireSearch();
        checkGrimoireBookmarks();
        System.out.println("Cauldron grip, pigment, fragment, reaction and grimoire discovery checks passed");
    }

    private static void checkBottleTint() {
        // Each channel covers all 256 values, independent of how a potion produced its RGB tint.
        for (int channel = 0; channel <= 255; channel++) {
            int color = 0xff000000 | channel << 16 | (255 - channel) << 8 | (channel ^ 0x55);
            for (float strength : new float[]{-0.30f, 0, 0.18f, 0.30f}) {
                int shaded = BottleVisual.liquidHighlight(color, strength);
                if ((shaded >>> 24) != 255) throw new AssertionError("Liquid tint lost opacity");
                for (int shift = 0; shift <= 16; shift += 8) {
                    int base = color >> shift & 255;
                    int expected = Math.round(base + (255 - base) * Math.max(0, strength));
                    if ((shaded >> shift & 255) != expected)
                        throw new AssertionError("Bottle lighting changed an RGB channel by the wrong amount");
                }
            }
        }
    }

    private static void checkLiquidShadow() {
        var format = DefaultVertexFormat.NEW_ENTITY;
        var output = new BufferBuilder(256);
        output.begin(VertexFormat.Mode.QUADS, format);
        var shadow = new LiquidShadow(new PoseStack().last(), output, new CauldronSurface(), 0.5f, 0.5f, 0);
        float left = BrewLiquid.MIN - 0.1f, right = BrewLiquid.MIN + 0.1f;
        shadow.vertex(left, 0, 0.3f).color(255, 255, 255, 255).uv(0, 0).endVertex();
        shadow.vertex(left, 0, 0.5f).color(255, 255, 255, 255).uv(0, 1).endVertex();
        shadow.vertex(right, 0, 0.5f).color(255, 255, 255, 255).uv(1, 1).endVertex();
        shadow.vertex(right, 0, 0.3f).color(255, 255, 255, 255).uv(1, 0).endVertex();
        var mesh = output.end();
        try {
            var vertices = mesh.vertexBuffer();
            if (vertices.remaining() != format.getVertexSize() * 4)
                throw new AssertionError("The clipped shadow should contain four vertices");
            for (int i = 0; i < vertices.remaining(); i += format.getVertexSize()) {
                int position = i + format.getOffset(format.getElements().indexOf(DefaultVertexFormat.ELEMENT_POSITION));
                float x = vertices.getFloat(position);
                float y = vertices.getFloat(position + Float.BYTES);
                float u = vertices.getFloat(i + format.getOffset(format.getElements().indexOf(DefaultVertexFormat.ELEMENT_UV0)));
                int alpha = Byte.toUnsignedInt(vertices.get(i + format.getOffset(format.getElements().indexOf(DefaultVertexFormat.ELEMENT_COLOR)) + 3));
                if (x < BrewLiquid.MIN - 1e-6f || Math.abs(y - 0.506f) > 1e-6f
                        || Math.abs(u - (x - left) / (right - left)) > 1e-6f || alpha != 77) {
                    throw new AssertionError("Liquid shadow lost its surface alignment, texture coordinates, or height fade");
                }
            }
        } finally {
            mesh.release();
        }
    }

    private static void checkStirringFlow() {
        var current = new CauldronCurrent();
        float dt = 1f / 60;
        for (int step = 0; step < 180; step++) current.advance(dt, 0.22f, 0, 0, 0.02f, true);
        float steady = current.angularVelocity();
        if (steady < 1 || steady > 1.55f) throw new AssertionError("Stirring failed to build a bounded current");
        current.advance(0.9f, 0, 0, 0, 0, false);
        if (Math.abs(current.angularVelocity() - (0.05f + (steady - 0.05f) / 2)) > 0.0001f)
            throw new AssertionError("The current should lose half its stirring speed in 0.9 seconds");
        for (int step = 0; step < 180; step++) current.advance(dt, 0.22f, 0, 0, -0.02f, true);
        if (current.angularVelocity() > -1) throw new AssertionError("Reversed strokes failed to reverse the current");

        var surface = new CauldronSurface();
        surface.ripple(0, 0.5, 0.17f);
        surface.wake(0.75, 0.5, 0.07f, 1);
        surface.advance(dt, (float)(Math.PI / 2), 0, 0);
        if (surface.height(0, 0.5) >= 0 || surface.height(1, 0.5) <= 0)
            throw new AssertionError("The ripple should reach the wall while preserving mean liquid height");
        if (surface.trail(0.5, 0.75) < 0.5f || surface.trail(0.75, 0.5) > 0.01f)
            throw new AssertionError("The wake should rotate with the current");
    }
    private static void checkFragmentCirculation() {
        float dt = 1f / 60;
        Vec3 parent = new Vec3(0.67, 0, 0.5);
        for (int direction : new int[]{-1, 1}) {
            var flow = new CauldronCurrent();
            var fragments = new IngredientFragments(true);
            Vec3 previous = new Vec3(0.22, 0, 0);
            double sweptAngle = 0;
            float x = 0, z = 0;
            for (int step = 1; step <= 420; step++) {
                double angle = direction * step * Math.PI / 36;
                Vec3 next = new Vec3(Math.cos(angle) * 0.22, 0, Math.sin(angle) * 0.22);
                flow.advance(dt, (float)previous.x, (float)previous.z,
                        (float)(next.x - previous.x), (float)(next.z - previous.z), true);
                previous = next;
                if (step < 60) continue;
                // Isolate the carry from direct stick impacts.
                fragments.update(11, 25 + step / 3.0, 0.5f, (float)parent.x, (float)parent.z, 0,
                        flow.angularVelocity(), 0, 0, 0, 0, 0, false, dt, null, parent, 0);
                float nextX = fragments.x(0) - 0.5f, nextZ = fragments.z(0) - 0.5f;
                if (step > 60) sweptAngle += Math.atan2(x * nextZ - z * nextX, x * nextX + z * nextZ);
                x = nextX;
                z = nextZ;
            }
            if (direction * sweptAngle < Math.PI)
                throw new AssertionError("Stirring should carry a chunk at least halfway around the bowl: " + sweptAngle);
        }
    }

    private static void checkReactionCoverage() {
        float x = 0.24f, z = 0.76f;
        Vec3 impact = BrewEffects.reactionSurfacePoint(123, 0, 25, x, z, 1);
        Vec3 near = impact.add(0.15, 0, -0.15);
        Vec3 far = new Vec3(0.78, 0, 0.22);
        if (impact.distanceToSqr(x, 0, z) > 0.000001
                || BrewEffects.reactionDelay(impact, x, z) != 0
                || BrewEffects.reactionDelay(near, x, z) >= BrewEffects.reactionDelay(far, x, z))
            throw new AssertionError("Reaction front did not radiate from the landing point");
        if (BrewEffects.flameHeightScale(impact, x, z) <= BrewEffects.flameHeightScale(near, x, z)
                || BrewEffects.flameHeightScale(near, x, z) <= BrewEffects.flameHeightScale(far, x, z))
            throw new AssertionError("Flame body did not taper outward from the landing point");

        for (int count : new int[]{9, 12, 25, 49, 64}) {
            boolean[] quadrants = new boolean[4];
            for (int i = 0; i < count; i++) {
                Vec3 point = BrewEffects.reactionSurfacePoint(123, i, count, 0.27f, 0.73f, 1);
                if (point.x < 0.13 || point.x > 0.87 || point.z < 0.13 || point.z > 0.87)
                    throw new AssertionError("Reaction escaped the bowl");
                quadrants[(point.x >= 0.5 ? 1 : 0) + (point.z >= 0.5 ? 2 : 0)] = true;
                Vec3 localized = BrewEffects.reactionSurfacePoint(123, i, count, 0.27f, 0.73f, 0);
                if (Math.abs(localized.x - 0.27) > 0.00001 || Math.abs(localized.z - 0.73) > 0.00001)
                    throw new AssertionError("Localized reaction drifted from the landing point");
            }
            for (boolean covered : quadrants) {
                if (!covered) throw new AssertionError("Reaction did not cover all four bowl quadrants");
            }
        }

        var legacy = IngredientReactions.parse(new JsonObject(), Map.of());
        if (legacy.landing().smoke().surfaceCount() != 12 || legacy.landing().surfaceSpread() != 1
                || legacy.landing().landingStyle() != IngredientReactions.LandingStyle.DEFAULT)
            throw new AssertionError("Legacy inline reaction defaults changed");
        var blaze = readIngredientReaction(new ResourceLocation("blaze_powder")).landing();
        if (blaze.flames().count() < 16 || blaze.fireworks().surfaceCount() != 0 || blaze.fireworks().airCount() != 0
                || blaze.surfaceSpread() != 1 || blaze.landingStyle() != IngredientReactions.LandingStyle.QUENCH)
            throw new AssertionError("Blaze powder should engulf the entire bowl in flames");

        var definitions = readReactionJson("/data/immersive_alchemy/immersive_alchemy/essences/defaults.json");
        var vanilla = new java.util.HashSet<>(definitions.getAsJsonObject("ingredients").keySet());
        for (String item : List.of("sweet_berries", "cod", "salmon", "brown_mushroom")) {
            vanilla.add("minecraft:" + item);
        }
        Map<ResourceLocation, IngredientReactions.Profile> items = new HashMap<>();
        for (String item : vanilla) {
            ResourceLocation id = new ResourceLocation(item);
            items.put(id, readIngredientReaction(id));
        }
        if (items.size() != 45) throw new AssertionError("Missing vanilla ingredient assignments");

        ResourceLocation iceId = new ResourceLocation("ice");
        var ice = items.get(iceId);
        var snowball = items.get(new ResourceLocation("snowball"));
        if (!ice.landing().equals(snowball.landing()) || ice.dissolution() == snowball.dissolution()
                || ice.landing().landingStyle() != IngredientReactions.LandingStyle.FROST
                || ice.landing().sparkles().airCount() == 0
                || ice.liquidColor(0x9edff5) != 0x9edff5 || snowball.liquidColor(0xffffff) != 0xffffff)
            throw new AssertionError("Shared reaction categories must preserve separate dissolution and pigments");
        var glowstone = items.get(new ResourceLocation("glowstone_dust")).landing();
        if (glowstone.landingStyle() != IngredientReactions.LandingStyle.HALO
                || glowstone.sparkles().airCount() == 0 || glowstone.sparkles().surfaceCount() == 0)
            throw new AssertionError("Luminous ingredients need both the rising motes and halo stars");
        if (items.get(new ResourceLocation("nether_wart")).liquidColor(0) != 0xa13b77)
            throw new AssertionError("Item pigment override was lost");

        var tag = TagKey.<Item>create(Registries.ITEM, new ResourceLocation("c:foods/raw_fish"));
        var fish = readCategorizedReaction(readReactionJson("/assets/c/immersive_alchemy/ingredient_reaction_tags/foods/raw_fish.json"));
        for (String file : List.of("foods/berry", "mushrooms", "feathers")) {
            readCategorizedReaction(readReactionJson("/assets/c/immersive_alchemy/ingredient_reaction_tags/" + file + ".json"));
        }
        var profiles = new IngredientReactions.Profiles(items, List.of(new IngredientReactions.TaggedProfile(tag, fish)));
        var modded = new ResourceLocation("example:ingredient");
        var neutral = profiles.find(modded, ignored -> false);
        if (profiles.find(iceId, tag::equals) != ice || profiles.find(modded, tag::equals) != fish
                || fish.landing().fizz().count() == 0 || neutral.landing().fizz().count() != 0
                || neutral.landing().sparkles().surfaceCount() != 0 || neutral.landing().smoke().surfaceCount() != 0
                || neutral.landing().flames().count() != 0 || neutral.landing().fireworks().surfaceCount() != 0
                || neutral.dissolution() != IngredientReactions.Dissolution.ORGANIC || neutral.liquidColor(0xabcdef) != 0xabcdef)
            throw new AssertionError("Incorrect exact item, tag, or neutral reaction precedence");
    }

    private static void checkPotionReactions() {
        var definitions = readReactionJson("/data/immersive_alchemy/immersive_alchemy/alchemy/defaults.json");
        var formulas = definitions.getAsJsonObject("formulas");
        for (var entry : formulas.entrySet()) {
            var id = new net.minecraft.resources.ResourceLocation(entry.getValue().getAsJsonObject().get("potion").getAsString());
            var json = readReactionJson("/assets/" + id.getNamespace() + "/immersive_alchemy/potion_reactions/" + id.getPath() + ".json");
            PotionReactions.Profile profile = PotionReactions.parse(json);
            if (profile.ambient() == null) throw new AssertionError("Missing resting effect for " + id);
        }
        var fire = PotionReactions.parse(readReactionJson("/assets/minecraft/immersive_alchemy/potion_reactions/fire_resistance.json"));
        var poison = PotionReactions.parse(readReactionJson("/assets/minecraft/immersive_alchemy/potion_reactions/poison.json"));
        if (fire.completion().flames().count() == 0 || fire.completion().sparkles().surfaceCount() != 0
                || poison.completion().fizz().count() == 0 || poison.completion().flames().count() != 0)
            throw new AssertionError("Potion profiles mixed up their visual effects");

        int red = BrewEffects.boilingTint(0xe64e73);
        int green = BrewEffects.boilingTint(0x66a54f);
        if ((red >> 16 & 255) <= (red >> 8 & 255) || (green >> 8 & 255) <= (green >> 16 & 255))
            throw new AssertionError("Boiling bubbles lost the liquid hue");
        var fallback = PotionReactions.forPotion("example:unconfigured", 0x42bce1);
        if (fallback.completion().fizz().color() != 0x42bce1 || fallback.ambient() != null)
            throw new AssertionError("Unconfigured potion did not use a neutral liquid-colored completion");
    }

    private static IngredientReactions.Profile readIngredientReaction(ResourceLocation id) {
        return readCategorizedReaction(readReactionJson("/assets/" + id.getNamespace()
                + "/immersive_alchemy/ingredient_reactions/" + id.getPath() + ".json"));
    }

    private static void checkEffectReactions() {
        var defaults = readReactionJson("/data/immersive_alchemy/immersive_alchemy/essences/defaults.json");
        var effects = new HashMap<ResourceLocation, PotionReactions.Profile>();
        for (String key : defaults.getAsJsonObject("effects").keySet()) {
            var id = new ResourceLocation(key);
            var profile = PotionReactions.parse(readReactionJson("/assets/" + id.getNamespace()
                    + "/immersive_alchemy/effect_reactions/" + id.getPath() + ".json"));
            if (profile.ambient() == null || particleCount(profile.completion()) == 0 || particleCount(profile.ambient()) == 0)
                throw new AssertionError("Missing completion or resting particles for " + id);
            effects.put(id, profile);
        }
        if (effects.size() != 34) throw new AssertionError("Incomplete effect reaction pool");
        var speed = new ResourceLocation("minecraft:speed");
        var poison = new ResourceLocation("minecraft:poison");
        var custom = new ResourceLocation("example:poison");
        var speedEffect = new io.github.jayyybieee.immersivealchemy.EssenceDefinitions.ResolvedEffect(speed, 3, 1, 1800);
        var poisonEffect = new io.github.jayyybieee.immersivealchemy.EssenceDefinitions.ResolvedEffect(poison, 1, 0, 450);
        var customEffect = new io.github.jayyybieee.immersivealchemy.EssenceDefinitions.ResolvedEffect(custom, 2, 0, 600);
        var single = PotionReactions.forEffects(List.of(speedEffect), null, 0x123456, effects);
        if (!single.completion().get(0).reaction().equals(effects.get(speed).completion()))
            throw new AssertionError("Single-effect reaction lost its full intensity");

        var mixed = PotionReactions.forEffects(List.of(speedEffect, poisonEffect), null, 0x123456, effects);
        if (!mixed.equals(PotionReactions.forEffects(List.of(poisonEffect, speedEffect), null, 0x123456, effects))
                || mixed.completion().size() != 2 || mixed.ambient().size() != 2
                || mixed.completion().get(0).reaction().fireworks().surfaceCount() != 15
                || mixed.completion().get(mixed.completion().size() - 1).reaction().fizz().count() != 10
                || mixed.completion().get(0).salt() == mixed.completion().get(mixed.completion().size() - 1).salt())
            throw new AssertionError("Mixed reaction did not preserve proportional effect layers or stable order");
        double start = mixed.completionTicks();
        double next = start + mixed.ambient().get(0).interval();
        if (mixed.ambientAt(start - 0.01) != null
                || !mixed.ambientAt(start).layer().reaction().equals(effects.get(speed).ambient())
                || !mixed.ambientAt(next).layer().reaction().equals(effects.get(poison).ambient())
                || !mixed.ambientAt(start + mixed.cycleTicks()).layer().reaction().equals(effects.get(speed).ambient())
                || mixed.ambientAt(start + mixed.cycleTicks()).cycle() != 1)
            throw new AssertionError("Resting effects must alternate without interrupting completion");
        double gap = start + 34 * effects.get(speed).ambient().duration();
        if (gap < next && mixed.ambientAt(gap + (next - gap) / 2) != null)
            throw new AssertionError("Ambient burst must respect its quiet interval");

        var extraction = PotionReactions.forEffects(List.of(speedEffect, poisonEffect), speed, 0x123456, effects);
        if (!extraction.equals(single))
            throw new AssertionError("Extract reaction revealed a secondary essence");
        var fallback = PotionReactions.forEffects(List.of(customEffect), null, 0x123456, effects);
        if (fallback.completion().get(0).reaction().fizz().color() != 0x123456
                || fallback.completion().get(0).reaction().fizz().count() != 10 || !fallback.ambient().isEmpty())
            throw new AssertionError("Unconfigured modded effect must use a liquid-tinted fallback");
        var partial = PotionReactions.forEffects(List.of(speedEffect, customEffect), null, 0x123456, effects);
        if (partial.completion().size() != 2 || partial.ambient().size() != 1 || partial.completion().get(partial.completion().size() - 1).reaction().fizz().count() != 4)
            throw new AssertionError("A missing modded profile must not suppress configured effects");
        effects.put(custom, effects.get(speed));
        var modded = PotionReactions.forEffects(List.of(customEffect), null, 0x123456, effects);
        if (!modded.completion().get(0).reaction().equals(effects.get(speed).completion()))
            throw new AssertionError("Namespaced modded effect did not use its own configured profile");

        var six = effects.keySet().stream().filter(id -> !id.equals(custom)).sorted(java.util.Comparator.comparing(ResourceLocation::toString))
                .limit(6).map(id -> new io.github.jayyybieee.immersivealchemy.EssenceDefinitions.ResolvedEffect(id, 1, 0, 600)).toList();
        var crowded = PotionReactions.forEffects(six, null, 0x123456, effects);
        int count = crowded.completion().stream().mapToInt(layer -> particleCount(layer.reaction())).sum();
        int full = six.stream().mapToInt(effect -> particleCount(effects.get(effect.effect()).completion())).sum();
        if (crowded.completion().size() != 6 || crowded.ambient().size() != 6 || count >= full / 2)
            throw new AssertionError("Six-effect completion must preserve variety without six full-sized bursts");

        var effectListener = new PotionReactions(true);
        var legacyListener = new PotionReactions();
        var manager = net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE;
        var profiler = net.minecraft.util.profiling.InactiveProfiler.INSTANCE;
        var legacyId = new ResourceLocation("immersive_alchemy:essence_brew");
        var legacyJson = readReactionJson("/assets/minecraft/immersive_alchemy/potion_reactions/poison.json");
        var speedJson = readReactionJson("/assets/minecraft/immersive_alchemy/effect_reactions/speed.json");
        var cache = new PotionReactions.Cache();
        try {
            legacyListener.apply(Map.of(legacyId, legacyJson), manager, profiler);
            effectListener.apply(Map.of(speed, speedJson), manager, profiler);
            var actual = cache.forResult(legacyId.toString(), List.of(speedEffect), null, 0x123456);
            if (!actual.equals(single) || actual != cache.forResult(legacyId.toString(), List.of(speedEffect), null, 0x123456))
                throw new AssertionError("Essence reaction must use effect profiles, not its potion ID, and reuse its cached plan");
            effectListener.apply(Map.of(), manager, profiler);
            var removed = cache.forResult(legacyId.toString(), List.of(speedEffect), null, 0x123456);
            if (!removed.ambient().isEmpty() || removed.completion().get(0).reaction().fizz().color() != 0x123456)
                throw new AssertionError("Resource reload did not invalidate the cached effect reaction");
            var legacy = cache.forResult(legacyId.toString(), List.of(), null, 0x123456);
            if (!legacy.completion().get(0).reaction().equals(effects.get(poison).completion()))
                throw new AssertionError("Legacy potion-ID reaction must remain available independently");
        } finally {
            effectListener.apply(Map.of(), manager, profiler);
            legacyListener.apply(Map.of(), manager, profiler);
        }
    }

    private static int particleCount(IngredientReactions.Reaction reaction) {
        return reaction.smoke().surfaceCount() + reaction.smoke().airCount()
                + reaction.sparkles().surfaceCount() + reaction.sparkles().airCount()
                + reaction.fireworks().surfaceCount() + reaction.fireworks().airCount()
                + reaction.fizz().count() + reaction.flames().count();
    }

    private static IngredientReactions.Profile readCategorizedReaction(JsonObject json) {
        if (!json.has("category")) throw new AssertionError("Missing reaction category");
        ResourceLocation id = new ResourceLocation(json.get("category").getAsString());
        var category = readReactionJson("/assets/" + id.getNamespace()
                + "/immersive_alchemy/ingredient_reaction_categories/" + id.getPath() + ".json");
        return IngredientReactions.parse(json, Map.of(id,
                IngredientReactions.parseReaction(category, IngredientReactions.Reaction.empty(0xffffff, 0))));
    }

    private static JsonObject readReactionJson(String path) {
        try (var stream = GripChecks.class.getResourceAsStream(path)) {
            if (stream == null) throw new AssertionError("Missing reaction data " + path);
            return com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not read reaction data " + path, exception);
        }
    }

    private static void checkIngredientFragments() {
        String[] items = {"glistering_melon_slice", "sugar", "nether_wart", "amethyst_shard", "ghast_tear", "blaze_powder"};
        var types = IngredientReactions.Dissolution.values();
        for (int i = 0; i < items.length; i++) {
            var profile = readIngredientReaction(new ResourceLocation(items[i]));
            var type = profile.dissolution();
            if (type != types[i] || type.dissolved(0) != 0 || type.dissolved(1) != 1
                    || type.dissolved(0.25f) <= 0 || type.dissolved(0.75f) <= type.dissolved(0.25f))
                throw new AssertionError("Invalid dissolution profile for " + items[i]);
            var sample = new IngredientFragments(false);
            sample.profile(profile);
            sample.update(1, 30, 0.2f, 0.5f, 0.5f, 0, 1, 0.1f, 0.5f, 0.8f, 0.5f, 1, true, 0.05f, null, new Vec3(0.5, 0, 0.5), 0);
            int expected = type.splits == 0 ? 0 : 1 << type.splits;
            if (sample.count() != expected) throw new AssertionError("Unexpected initial breakup for " + items[i]);
            float remaining = sample.remaining(0.2f);
            sample.update(1, 31, 0, 0.5f, 0.5f, 0, 1, 0, 0, 0, 0, 0, false, 0.05f, null, new Vec3(0.5, 0, 0.5), 0);
            if (sample.remaining(0) != remaining) throw new AssertionError("Adding an ingredient reversed dissolution");
            var samplePigments = new io.github.jayyybieee.styxlib.api.LiquidPigments();
            sample.releasePigment(samplePigments, 40, 0.2f, 0.5f, 0.5f, BrewLiquid.WART);
            double initialMass = samplePigments.totalMass();
            sample.releasePigment(samplePigments, 40, 0.6f, 0.5f, 0.5f, BrewLiquid.WART);
            if (initialMass <= 0 || samplePigments.totalMass() <= initialMass)
                throw new AssertionError("Pigment must release throughout mixing");
            sample.releasePigment(samplePigments, 40, 1, 0.5f, 0.5f, BrewLiquid.WART);
            if (Math.abs(samplePigments.totalMass() - 480) > 0.001 || sample.remaining(1) != 0)
                throw new AssertionError("Incomplete dissolution for " + items[i]);
        }
        if (types[1].dissolved(0.5f) <= types[3].dissolved(0.5f))
            throw new AssertionError("Granular ingredients should dissolve faster than crystals");
        var ribbon = new IngredientFragments(true);
        var ribbonPigments = new io.github.jayyybieee.styxlib.api.LiquidPigments();
        ribbon.releasePigment(ribbonPigments, 40, 0, 0.25f, 0.5f, BrewLiquid.WART);
        if (ribbonPigments.sample(0.5, 0.5).concentration() != 0)
            throw new AssertionError("Pigment appeared ahead of the ingredient");
        ribbon.releasePigment(ribbonPigments, 41, 0, 0.75f, 0.5f, BrewLiquid.WART);
        if (ribbonPigments.sample(0.5, 0.5).concentration() <= 0
                || ribbonPigments.sample(0.5, 0.8).concentration() != 0)
            throw new AssertionError("Moving ingredient did not leave a localized pigment ribbon");
        IngredientFragments fragments = new IngredientFragments(true);
        fragments.update(11, 20, 0.30f, 0.45f, 0.5f, 0, 1, 0.1f, 0.1f, 0.1f, 0.1f, 1, true, 0.05f, null, new Vec3(0.45, 0, 0.5), 0);
        if (fragments.count() != 0 || fragments.wholeScale(0.3f) >= 1)
            throw new AssertionError("Whole organic ingredient should shrink before it fractures");
        fragments.update(11, 21, 0.30f, 0.45f, 0.5f, 0, 1, 0.1f, 0.5f, 0.8f, 0.5f, 0, false, 0.05f, null, new Vec3(0.45, 0, 0.5), 0);
        if (fragments.count() != 0 || fragments.impact() != 0)
            throw new AssertionError("A released stick fractured a whole ingredient");
        fragments.update(11, 21, 0.30f, 0.45f, 0.5f, 0, 1, 0.1f, 0.5f, 0.8f, 0.5f, 1, true, 0.05f, null, new Vec3(0.45, 0, 0.5), 0);
        if (fragments.count() != 4) throw new AssertionError("First stick contact should split the ingredient into four original pieces");
        for (int i = 0; i < 7; i++)
            fragments.update(11, 22 + i, 0.35f, 0.45f, 0.5f, 0, 0.7f, 0, 0, 0, 0, 0, false, 0.05f, null, new Vec3(0.45, 0, 0.5), 0);
        if (fragments.wholeScale(0.35f) > 0.001f) throw new AssertionError("Whole ingredient remained visible after splitting");
        float x = fragments.x(0), z = fragments.z(0);
        fragments.update(11, 30, 0.40f, 0.45f, 0.5f, 0, 0.8f, x, z, x, z, 1, true, 0.05f, null, new Vec3(0.45, 0, 0.5), 0);
        if (fragments.count() <= 4) throw new AssertionError("A second strike should fracture smaller pieces");
        int count = fragments.count();
        fragments.update(11, 31, 0.40f, 0.45f, 0.5f, 0, 1, 0.1f, 0.5f, 0.8f, 0.5f, 0, false, 0.05f, null, new Vec3(0.45, 0, 0.5), 0);
        if (fragments.count() != count || fragments.impact() != 0)
            throw new AssertionError("A released stick fractured existing pieces");
        var movingWhole = new IngredientFragments(true);
        var wholeContact = movingWhole.update(13, 40, 0, 0.75f, 0.5f, 0, 0, 0.35f, 0.5f, 0.25f, 0.5f, 0.05f, true,
                0.05f, null, new Vec3(0.2, 0, 0.5), 0);
        if (wholeContact == null || movingWhole.count() != 0)
            throw new AssertionError("Swept contact missed a moving whole ingredient or fractured it at low speed");
        var reconstructed = new IngredientFragments(true);
        reconstructed.update(11, 40, 0, 0.45f, 0.5f, 0, 0, 0, 0, 0, 0, 0, false, 0.05f, null, new Vec3(0.45, 0, 0.5), 0.65f);
        if (reconstructed.count() != 4 || reconstructed.wholeScale(0) != 0
                || reconstructed.remaining(0) != reconstructed.remaining(0.65f))
            throw new AssertionError("Reconstructed ingredients forgot previous mixing progress");
        for (int i = 0; i < 80; i++)
            fragments.update(11, 31 + i, 0.72f, 0.45f, 0.5f, 0, 1.7f, 0.5f, 0.5f, 0.5f, 0.5f, 1, true, 0.05f, null, new Vec3(0.45, 0, 0.5), 0);
        for (int i = 0; i < fragments.count(); i++) {
            float chunkX = fragments.x(i), chunkZ = fragments.z(i);
            if (Math.max(Math.abs(chunkX - 0.5f), Math.abs(chunkZ - 0.5f)) > 0.340001f)
                throw new AssertionError("An ingredient fragment left the cauldron at " + chunkX + ", " + chunkZ);
        }
        var pigments = new io.github.jayyybieee.styxlib.api.LiquidPigments();
        fragments.releasePigment(pigments, 120, 0.4f, 0.45f, 0.5f, BrewLiquid.WART);
        double released = pigments.totalMass();
        fragments.releasePigment(pigments, 120, 0.4f, 0.45f, 0.5f, BrewLiquid.WART);
        if (Math.abs(pigments.totalMass() - released) > 0.001)
            throw new AssertionError("Repeated updates duplicated pigment");
        fragments.releasePigment(pigments, 120, 1, 0.45f, 0.5f, BrewLiquid.WART);
        if (Math.abs(pigments.totalMass() - 480) > 0.001)
            throw new AssertionError("Dissolution lost pigment mass");
        FragmentSprite.Region source = new FragmentSprite.Region(2, 2, 15, 15);
        FragmentSprite.Region[] halves = source.split();
        int area = halves[0].width() * halves[0].height() + halves[1].width() * halves[1].height();
        if (area != source.width() * source.height()) throw new AssertionError("Fracture lost part of the ingredient texture");
        fragments.update(12, 0, 0, 0.5f, 0.5f, 0, 0, 0, 0, 0, 0, 0, false, 0.05f, null, new Vec3(0.45, 0, 0.5), 0);
        if (fragments.count() != 0 || fragments.wholeScale(0) != 1) throw new AssertionError("Old fragments persisted into a new batch");
    }
    private static void checkGrimoireSearch() {
        var book = new GrimoireVisual();
        var recipe = new GrimoireDiscoveries.Discovery("immersive_alchemy:essence_brew", 0x55abcd,
                List.of("minecraft:sugar"), List.of(new GrimoireDiscoveries.Effect("minecraft:speed", 0, 600)), "",
                new GrimoireDiscoveries.RecipeNotes("Quick Draught", true));
        var ingredient = new GrimoireDiscoveries.IngredientDiscovery("minecraft:sugar",
                List.of(new GrimoireDiscoveries.Element("minecraft:speed", 2)));
        book.discoveries(List.of(recipe));
        book.ingredients(List.of(ingredient));

        book.search("  SPEED   sugar ");
        if (!recipe.equals(book.selectedRecipe()) || !ingredient.equals(book.selectedIngredient()))
            throw new AssertionError("Search should match several known terms across both catalogs");
        book.search("quick");
        if (!recipe.equals(book.selectedRecipe()) || book.selectedIngredient() != null)
            throw new AssertionError("A custom potion name should match only its recipe");
        var renamed = new GrimoireDiscoveries.Discovery(recipe.potion(), recipe.color(), recipe.ingredients(),
                recipe.effects(), recipe.purified(), new GrimoireDiscoveries.RecipeNotes("Swift Draught", true));
        book.discoveries(List.of(renamed));
        if (book.selectedRecipe() != null || !book.search().equals("quick"))
            throw new AssertionError("A renamed discovery should refresh active search results");
        book.search("sugar night vision");
        if (book.selectedRecipe() != null || book.selectedIngredient() != null)
            throw new AssertionError("Search should require every term to appear in recorded information");
        book.search("");
        if (!renamed.equals(book.selectedRecipe()) || !ingredient.equals(book.selectedIngredient()))
            throw new AssertionError("Clearing search should restore both catalogs");
    }

    private static void checkGrimoireBookmarks() {
        var book = new GrimoireVisual();
        var ordinary = new GrimoireDiscoveries.Discovery("minecraft:healing", 0xff2222, List.of(), List.of(), "",
                new GrimoireDiscoveries.RecipeNotes("Healing", false));
        var saved = new GrimoireDiscoveries.Discovery("minecraft:swiftness", 0x55abcd, List.of(), List.of(), "",
                new GrimoireDiscoveries.RecipeNotes("Quick Draught", true));
        book.discoveries(List.of(ordinary, saved));
        book.selectTab(GrimoireVisual.Tab.BOOKMARKS);
        if (!saved.equals(book.selectedRecipe()))
            throw new AssertionError("The bookmarks tab must skip unbookmarked recipes");
        if (!saved.equals(book.recipeForRename(saved.key())) || book.recipeForRename(ordinary.key()) != null)
            throw new AssertionError("Inline rename must target the visible recipe");
        book.selectTab(GrimoireVisual.Tab.INGREDIENTS);
        if (book.recipeForRename(saved.key()) != null)
            throw new AssertionError("Inline rename must stop when the recipe page is hidden");
        book.selectTab(GrimoireVisual.Tab.BOOKMARKS);
        book.search("healing");
        if (book.selectedRecipe() != null)
            throw new AssertionError("Search must respect the bookmarks tab filter");
        book.search("");
        var removed = new GrimoireDiscoveries.Discovery(saved.potion(), saved.color(), saved.ingredients(),
                saved.effects(), saved.purified(), new GrimoireDiscoveries.RecipeNotes(saved.notes().name(), false));
        book.discoveries(List.of(ordinary, removed));
        if (book.selectedRecipe() != null)
            throw new AssertionError("Removing the last bookmark must clear the selected recipe");
        book.selectTab(GrimoireVisual.Tab.POTIONS);
        book.search("quick");
        if (!removed.equals(book.selectedRecipe()))
            throw new AssertionError("Unbookmarking must leave the potion in the main catalog");
    }

    private static void checkGrimoireCatalogTurns() {
        var recipes = java.util.stream.IntStream.range(0, 13)
                .mapToObj(i -> new GrimoireDiscoveries.Discovery("minecraft:test_" + i, 0xffffff, List.of()))
                .toList();
        var ingredients = java.util.stream.IntStream.range(0, 13)
                .mapToObj(i -> new GrimoireDiscoveries.IngredientDiscovery("minecraft:test_" + i, List.of()))
                .toList();
        for (var tab : GrimoireVisual.Tab.values()) {
            if (tab == GrimoireVisual.Tab.BOOKMARKS) continue;
            var book = new GrimoireVisual();
            book.discoveries(recipes);
            book.ingredients(ingredients);
            book.selectTab(tab);
            book.clickPage(new Vec3(GrimoireVisual.catalogX(1), GrimoireVisual.catalogY(1), 0));
            Object selected = tab == GrimoireVisual.Tab.INGREDIENTS ? book.selectedIngredient() : book.selectedRecipe();
            Object second = tab == GrimoireVisual.Tab.INGREDIENTS ? ingredients.get(1) : recipes.get(1);
            if (!second.equals(selected) || book.turnProgress() != 1)
                throw new AssertionError("An entry click must select it without turning the page");

            book.selectCatalog(1, false);
            selected = tab == GrimoireVisual.Tab.INGREDIENTS ? book.selectedIngredient() : book.selectedRecipe();
            Object last = tab == GrimoireVisual.Tab.INGREDIENTS ? ingredients.get(ingredients.size() - 1) : recipes.get(recipes.size() - 1);
            if (!last.equals(selected) || book.turnProgress() != 1)
                throw new AssertionError("Scrolling must change catalog pages without turning the sheet");

            float footerY = GrimoireVisual.CATALOG_FOOTER_Y;
            book.clickPage(new Vec3(GrimoireVisual.catalogX(1) + 0.060f, footerY, 0));
            if (book.turnProgress() != 1)
                throw new AssertionError("A click beyond the last page must not turn the sheet");
            book.clickPage(new Vec3(GrimoireVisual.catalogX(1) - 0.060f, footerY, 0));
            selected = tab == GrimoireVisual.Tab.INGREDIENTS ? book.selectedIngredient() : book.selectedRecipe();
            Object first = tab == GrimoireVisual.Tab.INGREDIENTS ? ingredients.get(0) : recipes.get(0);
            if (!first.equals(selected) || book.turnProgress() >= 1)
                throw new AssertionError("Clicking a catalog arrow must change pages and turn the sheet");
        }

        var book = new GrimoireVisual();
        book.discoveries(List.of(recipes.get(0)));
        book.discoveries(recipes);
        if (!recipes.get(1).equals(book.selectedRecipe()) || book.turnProgress() != 1)
            throw new AssertionError("A new discovery must open directly to its inscription");
    }

    private static void checkGrimoireMotion() {
        if (GrimoireMotion.opening(0) != 0 || GrimoireMotion.opening(1) != 1)
            throw new AssertionError("Grimoire must begin closed and finish open");
        if (GrimoireMotion.summonRise(0) != 0 || GrimoireMotion.summonRise(0.36f) <= 1
                || Math.abs(GrimoireMotion.summonRise(GrimoireMotion.OPEN_END) - 1) > 0.0001f)
            throw new AssertionError("Grimoire should rise past its hover position before settling");
        if (GrimoireMotion.openingPageLift(0) != 0 || GrimoireMotion.openingPageLift(0.47f) != 1
                || GrimoireMotion.openingPageLift(0.79f) != 0 || GrimoireMotion.opening(0.79) >= 0.97f)
            throw new AssertionError("The loose page must settle before the spread becomes interactive");
        if (GrimoireMotion.leafAngle(0) <= 85 || GrimoireMotion.leafAngle(1) != GrimoireMotion.OPEN_ANGLE
                || GrimoireMotion.leafOffset(0) <= GrimoireMotion.leafOffset(1))
            throw new AssertionError("Book hinges did not close and open consistently");
        for (int i = 0; i <= 20; i++) {
            float t = i / 20f;
            double hingeAngle = Math.toRadians(GrimoireMotion.leafAngle(t));
            double innerPage = 0.040 * Math.sin(hingeAngle) - 0.006 * Math.cos(hingeAngle);
            if (GrimoireMotion.leafOffset(t) < innerPage)
                throw new AssertionError("Opening leaves must not cross through the gutter");
            float forward = GrimoireMotion.sheetAngle(t, true);
            float reverse = GrimoireMotion.sheetAngle(1 - t, false);
            if (Math.abs(forward - reverse) > 0.001)
                throw new AssertionError("Page turning must be reversible");
        }
        for (boolean forward : new boolean[]{true, false}) {
            float direction = forward ? 1 : -1;
            if (GrimoireMotion.sheetCurl(0, forward) != 0 || GrimoireMotion.sheetCurl(1, forward) != 0
                    || GrimoireMotion.sheetCurl(0.25f, forward) * direction
                            <= GrimoireMotion.sheetCurl(0.75f, forward) * direction)
                throw new AssertionError("The page edge must lift toward the reader and settle flat");
        }
        for (boolean left : new boolean[]{true, false}) {
            float covered = GrimoireMotion.sheetAngle(0, !left);
            float clear = GrimoireMotion.sheetAngle(1, !left);
            if (GrimoireMotion.stackArtworkDepth(covered, left) > 0.15f
                    || GrimoireMotion.stackArtworkDepth(clear, left) != 1)
                throw new AssertionError("Only the stack against the turning sheet should flatten its illustrations");
        }
        Vec3 center = new Vec3(-1.1, 0.95, 0.5);
        Vec3 camera = new Vec3(0.5, 2.6, 2.1);
        Vec3 normal = new Vec3(GrimoireMotion.stationFacing(new Vec3(0, 0, 1), center, camera)
                .transform(new org.joml.Vector3f(0, 0, 1)));
        double yaw = Math.toDegrees(Math.atan2(normal.x, normal.z));
        double pitch = Math.toDegrees(Math.atan2(normal.y, Math.hypot(normal.x, normal.z)));
        if (yaw <= 0 || yaw > 12.001 || Math.abs(pitch - 48) > 0.001)
            throw new AssertionError("Grimoire should retain the station's working angle with a subtle inward turn");
        Vec3 viewer = new Vec3(0.3, 1.5, 1.2);
        for (float x : new float[]{-0.25f, 0.08f, 0.17f, 0.26f}) {
            Vec3 icon = new Vec3(x, 0.148, 0.051);
            Vec3 puff = GrimoireMotion.overlayCenter(viewer, icon, 0.066);
            if (Math.abs(puff.z - 0.066) > 0.000001
                    || puff.subtract(viewer).normalize().distanceTo(icon.subtract(viewer).normalize()) > 0.000001)
                throw new AssertionError("Discovery puffs must project onto the center of the item");
        }
        if (GrimoireMotion.writing(GrimoireMotion.WRITING_DELAY) != 0
                || GrimoireMotion.writing(GrimoireMotion.WRITING_DELAY + GrimoireMotion.WRITING_SECONDS) != 1
                || GrimoireMotion.writing(GrimoireMotion.WRITING_DELAY + 0.5) <= 0)
            throw new AssertionError("Recipe writing must begin after its brief delay and complete");
        if (!(0 < GrimoireMotion.TITLE_END && GrimoireMotion.TITLE_END < GrimoireMotion.POTION_END
                && GrimoireMotion.POTION_END < GrimoireMotion.INGREDIENTS_END && GrimoireMotion.INGREDIENTS_END < 1))
            throw new AssertionError("Inscription must finish writing before the potion, ingredients and catalog appear");
        var recovered = GrimoireMotion.wingStroke(0);
        var pushed = GrimoireMotion.wingStroke(GrimoireMotion.DOWNSTROKE_END);
        var halfwayBack = GrimoireMotion.wingStroke((1 + GrimoireMotion.DOWNSTROKE_END) / 2);
        if (pushed.sweep() <= recovered.sweep() || pushed.bank() >= recovered.bank()
                || pushed.fold() >= recovered.fold() || halfwayBack.sweep() >= pushed.sweep())
            throw new AssertionError("Wing stroke should sweep backward and down, then fold during recovery");
        if (!GrimoireMotion.wingStroke(0).equals(GrimoireMotion.wingStroke(1)))
            throw new AssertionError("Wing flapping must loop without jumps");
        var tucked = GrimoireMotion.openingWingStroke(0, recovered);
        var spread = GrimoireMotion.openingWingStroke(0.17f, recovered);
        var liftStroke = GrimoireMotion.openingWingStroke(0.36f, recovered);
        if (tucked.fold() <= spread.fold() || liftStroke.bank() >= spread.bank()
                || !GrimoireMotion.openingWingStroke(GrimoireMotion.OPEN_END, recovered).equals(recovered))
            throw new AssertionError("The wings must unfold, push down, then return to their idle stroke");
        double wingPeriod = 1 / GrimoireMotion.wingCycle(1);
        if (GrimoireMotion.hoverHeight(GrimoireMotion.DOWNSTROKE_END * wingPeriod) <= GrimoireMotion.hoverHeight(0))
            throw new AssertionError("Book must rise during the wing downstroke");
        for (int i = 0; i <= 20; i++) {
            double time = wingPeriod * i / 20;
            double height = GrimoireMotion.hoverHeight(time);
            if (Math.abs(height) > 0.0121 || Math.abs(height - GrimoireMotion.hoverHeight(time + wingPeriod)) > 0.0001)
                throw new AssertionError("Book hover must remain subtle and repeat with the wing stroke");
        }
        for (int i = 0; i < 12; i++) {
            float x = GrimoireVisual.catalogX(i), y = GrimoireVisual.catalogY(i);
            float half = GrimoireVisual.WELL_HALF;
            boolean overlapsClasp = y + half >= GrimoireVisual.SEARCH_BOTTOM && y - half <= GrimoireVisual.SEARCH_TOP;
            if (x - half < -0.309f || x + half > -0.034f || y + half >= GrimoireVisual.PAGE_CONTENT_HALF_HEIGHT
                    || overlapsClasp || y - half <= GrimoireVisual.FOOTER_HIT)
                throw new AssertionError("Grimoire catalog wells must stay inside the painted border and clear search and navigation");
            if (i >= 3 && GrimoireVisual.catalogY(i) >= GrimoireVisual.catalogY(i - 3))
                throw new AssertionError("Grimoire catalog must align its rows");
        }
        float closedTip = GrimoireVisual.searchTip(0);
        float openTip = GrimoireVisual.searchTip(1);
        if (GrimoireVisual.searchClaspContains(-0.35, 0.006, closedTip)
                || !GrimoireVisual.searchClaspContains(-0.32, 0.006, closedTip)
                || GrimoireVisual.searchClaspContains(-0.24, 0.006, closedTip)
                || !GrimoireVisual.searchClaspContains(-0.24, 0.006, GrimoireVisual.searchTip(0.5f))
                || GrimoireVisual.searchClaspContains(-0.17, 0.006, GrimoireVisual.searchTip(0.5f))
                || !GrimoireVisual.searchClaspContains(-0.11, 0.006, openTip)
                || GrimoireVisual.searchClaspContains(-0.095, 0.027, openTip)
                || Math.abs(openTip + 0.093f) > 0.001f)
            throw new AssertionError("Search picking must follow the inset clasp as it extends three-quarters across the page");
        if (GrimoireVisual.CATALOG_FOOTER_Y - 4.5f * GrimoireVisual.PAGE_NUMBER_SCALE <= -GrimoireVisual.PAGE_CONTENT_HALF_HEIGHT)
            throw new AssertionError("The page number must stay inside the painted border");
        if (!"I".equals(GrimoireVisual.catalogPageNumber(1, 1))
                || !"IV/XII".equals(GrimoireVisual.catalogPageNumber(4, 12)))
            throw new AssertionError("The catalog footer must display Roman numerals");
        if (!GrimoireVisual.effectDurationSuffix(1).isEmpty()
                || !" (<1s)".equals(GrimoireVisual.effectDurationSuffix(10))
                || !" (45s)".equals(GrimoireVisual.effectDurationSuffix(900))
                || !" (1m)".equals(GrimoireVisual.effectDurationSuffix(1200))
                || !" (1m 30s)".equals(GrimoireVisual.effectDurationSuffix(1800)))
            throw new AssertionError("Recipe effect durations must use compact minute and second units");

        float rowY = -0.080f;
        float shortSpacing = GrimoireVisual.detailRowSpacing(rowY, 2, 0.032f);
        float longSpacing = GrimoireVisual.detailRowSpacing(rowY, 7, 0.032f);
        float shortBottom = rowY - 2 * shortSpacing;
        float longBottom = rowY - 7 * longSpacing;
        float shortOffset = GrimoireVisual.detailOffset(shortBottom);
        float longOffset = GrimoireVisual.detailOffset(longBottom);
        if (Math.abs((0.2f + shortBottom) / 2 + shortOffset) > 0.0001f
                || longOffset <= shortOffset || longBottom + longOffset <= -GrimoireVisual.PAGE_CONTENT_HALF_HEIGHT
                || 0.2f + longOffset >= GrimoireVisual.PAGE_CONTENT_HALF_HEIGHT)
            throw new AssertionError("Short details must center and long details must shift up to fit the page");
    }
}
