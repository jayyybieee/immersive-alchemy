package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.jayyybieee.immersivealchemy.BrewingCauldron;
import io.github.jayyybieee.styxlib.api.LiquidPigments;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import io.github.jayyybieee.styxlib.api.SweptContact;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Ingredient pieces circulate independently, bump into each other and dissolve as the mixture finishes. */
final class IngredientFragments {
    private static final int PIECES = 24;
    private static final float EDGE = 0.16f;
    private static final float STICK_RADIUS = 1.05f / 16;
    private final List<Piece> pieces = new ArrayList<>(PIECES);
    private final Random random = new Random();
    private final boolean wart;
    private FragmentSprite.Region ingredientRegion;
    private long timestamp = Long.MIN_VALUE;
    private boolean fractured;
    private float fractureAge;
    private float releasedPigment;
    private float pigmentTravel;
    private float pigmentX, pigmentZ;
    private boolean pigmentPositionKnown;
    private float impact;
    private float furthestProgress;
    private IngredientReactions.Dissolution dissolution = IngredientReactions.Dissolution.ORGANIC;

    float impact() { return impact; }

    IngredientFragments(boolean wart) {
        this.wart = wart;
        ingredientRegion = wart ? new FragmentSprite.Region(4, 4, 12, 13) : new FragmentSprite.Region(2, 2, 15, 15);
    }

    void ingredient(ItemStack stack, IngredientReactions.Profile profile) {
        profile(profile);
        ingredientRegion = stack.is(Items.NETHER_WART) ? new FragmentSprite.Region(4, 4, 12, 13)
                : stack.is(Items.GLISTERING_MELON_SLICE) ? new FragmentSprite.Region(2, 2, 15, 15)
                : new FragmentSprite.Region(0, 0, 16, 16);
    }

    void profile(IngredientReactions.Profile profile) {
        dissolution = profile.dissolution();
    }

    float wholeScale(float progress) {
        float remaining = remaining(progress);
        return fractured ? remaining * (1 - BrewLiquid.smooth(fractureAge / 0.16f)) : remaining;
    }

    float remaining(float progress) {
        return 1 - dissolution.dissolved(Math.max(progress, furthestProgress));
    }
    SweptContact.CircleHit update(long droppedAt, double age, float progress, float parentX, float parentZ, float parentYaw,
                float current, float oldStickX, float oldStickZ, float stickX, float stickZ, float stickSpeed, boolean hasStick, float dt,
                CauldronSurface surface, Vec3 previousParent, float previousProgress) {
        impact = 0;
        boolean reconstructed = timestamp != droppedAt;
        if (reconstructed) {
            timestamp = droppedAt;
            pieces.clear();
            fractured = false;
            fractureAge = 0;
            releasedPigment = 0;
            pigmentTravel = 0;
            pigmentPositionKnown = false;
            furthestProgress = 0;
            random.setSeed(droppedAt ^ (wart ? 0x4759aL : 0xab4feL));
        }
        if (age < BrewingCauldron.DROP_TICKS) return null;
        furthestProgress = Math.max(furthestProgress, Math.max(progress, previousProgress));
        if (remaining(progress) <= 0) return null;
        Vec3 from = new Vec3(oldStickX, 0, oldStickZ), to = new Vec3(stickX, 0, stickZ);
        Vec3 parent = new Vec3(parentX, 0, parentZ);
        SweptContact.CircleHit wholeContact = hasStick && !fractured && stickSpeed > 0.025f
                ? SweptContact.circles(from, to, STICK_RADIUS, previousParent, parent, 0.085 * remaining(progress), dt) : null;
        boolean struck = wholeContact != null && stickSpeed > 0.08f;
        if (wholeContact != null) impact = Math.min(1, (float)wholeContact.bounce(0.10).length() / 0.75f);
        if (dissolution.splits == 0) return wholeContact;
        if (!fractured && (struck || furthestProgress >= dissolution.breakupAt)) {
            fractured = true;
            boolean previouslyBroken = reconstructed && furthestProgress >= dissolution.breakupAt;
            if (previouslyBroken) fractureAge = 0.16f;
            if (struck) impact = stickSpeed;
            List<FragmentSprite.Region> shards = List.of(ingredientRegion);
            for (int split = 0; split < dissolution.splits; split++) {
                List<FragmentSprite.Region> next = new ArrayList<>();
                for (FragmentSprite.Region region : shards) {
                    FragmentSprite.Region[] halves = region.split();
                    if (halves == null) next.add(region);
                    else next.addAll(List.of(halves));
                }
                shards = next;
            }
            for (FragmentSprite.Region shard : shards) {
                float offsetX = ((shard.x0() + shard.x1()) * 0.5f - 8) * (0.25f / 16);
                float offsetZ = ((shard.y0() + shard.y1()) * 0.5f - 8) * (0.25f / 16);
                float rx = (float)(offsetX * Math.cos(parentYaw) - offsetZ * Math.sin(parentYaw));
                float rz = (float)(offsetX * Math.sin(parentYaw) + offsetZ * Math.cos(parentYaw));
                float size = Math.max(shard.width(), shard.height()) * (0.25f / 16);
                float distance = (float)Math.max(0.012, Math.hypot(rx, rz));
                float spread = dissolution == IngredientReactions.Dissolution.GRANULAR ? 0.28f : 0.14f;
                Piece piece = make(shard, parentX + rx, parentZ + rz, size,
                        rx / distance * spread, rz / distance * spread, 0);
                piece.yaw = (float)Math.toDegrees(parentYaw) + random.nextFloat() * 70 - 35;
                if (previouslyBroken) piece.grown = piece.rise = 1;
                pieces.add(piece);
            }
        }
        if (!fractured) return wholeContact;
        fractureAge += dt;
        List<Piece> children = new ArrayList<>();
        for (int index = 0; index < pieces.size(); index++) {
            Piece piece = pieces.get(index);
            piece.cooldown = Math.max(0, piece.cooldown - dt);
            piece.grown = BrewLiquid.lerp(piece.grown, 1, 1 - (float)Math.pow(0.5, dt / 0.16f));
            float live = visibility(piece, progress);
            if (live < 0.01f) continue;
            advanceFloat(piece, current, dt, surface);
            float offsetX = piece.x - piece.wayX;
            float offsetZ = piece.z - piece.wayZ;
            float settle = (float)Math.pow(0.5, dt / (piece.touching ? 1.2f : 0.6f));
            piece.touching = false;
            piece.angle += dt * (current * (0.45f + 0.75f * piece.reach) + 0.02f * piece.wander);
            piece.updateWay();
            float nextX = piece.wayX + offsetX * settle + piece.vx * dt;
            float nextZ = piece.wayZ + offsetZ * settle + piece.vz * dt;
            Vec3 start = new Vec3(piece.x, 0, piece.z);
            Vec3 end = new Vec3(nextX, 0, nextZ);
            SweptContact.CircleHit contact = hasStick
                    ? SweptContact.circles(from, to, STICK_RADIUS, start, end, piece.size * live * 0.36f, dt) : null;
            if (contact != null) {
                if (stickSpeed > 0.16f && piece.cooldown == 0 && piece.depth < 2 && pieces.size() + children.size() < PIECES) {
                    FragmentSprite.Region[] halves = piece.region.split();
                    if (halves != null) {
                        float nx = (float)contact.normal().x;
                        float nz = (float)contact.normal().z;
                        Piece first = make(halves[0], piece.x - nz * 0.016f, piece.z + nx * 0.016f,
                                subSize(piece, halves[0]), piece.vx - nz * 0.18f + nx * 0.10f, piece.vz + nx * 0.18f + nz * 0.10f, piece.depth + 1);
                        Piece second = make(halves[1], piece.x + nz * 0.016f, piece.z - nx * 0.016f,
                                subSize(piece, halves[1]), piece.vx + nz * 0.18f + nx * 0.10f, piece.vz - nx * 0.18f + nz * 0.10f, piece.depth + 1);
                        first.grown = second.grown = 0.8f;
                        first.rise = second.rise = piece.rise;
                        first.yaw = piece.yaw - 12;
                        second.yaw = piece.yaw + 12;
                        impact = Math.max(impact, stickSpeed);
                        pieces.set(index, first);
                        children.add(second);
                        continue;
                    }
                }
                Vec3 separation = contact.separation();
                Vec3 impulse = contact.bounce(dissolution == IngredientReactions.Dissolution.CRYSTALLINE ? 0.35 : 0.10);
                impact = Math.max(impact, (float)Math.min(1, impulse.length() / 0.75));
                nextX += (float)separation.x + (float)impulse.x * dt * (1 - contact.time());
                nextZ += (float)separation.z + (float)impulse.z * dt * (1 - contact.time());
                piece.vx += (float)impulse.x;
                piece.vz += (float)impulse.z;
                piece.touching = true;
            }
            piece.x = nextX;
            piece.z = nextZ;
            piece.vx *= settle;
            piece.vz *= settle;
            clamp(piece, live);
        }

        pieces.addAll(children);

        // Distribute overlaps over two iterations, retaining the naturally uneven clusters.
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < pieces.size(); i++) {
                Piece a = pieces.get(i);
                if (visibility(a, progress) < 0.05f) continue;
                for (int j = i + 1; j < pieces.size(); j++) {
                    Piece b = pieces.get(j);
                    if (visibility(b, progress) < 0.05f) continue;
                    separate(a, b, visibility(a, progress), visibility(b, progress));
                }
            }
        }
        if (surface != null) {
            for (Piece piece : pieces) leaveWake(piece, surface, visibility(piece, progress), dt);
        }
        return wholeContact;
    }

    // Floating motion and wakes follow Diegesis's LiquidPieces. Fragments start where the ingredient broke.
    private void advanceFloat(Piece piece, float current, float dt, CauldronSurface surface) {
        piece.phase += dt * 0.9f;
        float before = piece.rise;
        piece.rise = Math.min(1, piece.rise + dt / 0.55f);
        if (surface != null && risen(before) < 0.9f && risen(piece.rise) >= 0.9f) {
            surface.ripple(BrewLiquid.normalize(piece.x), BrewLiquid.normalize(piece.z), 0.14f);
        }
        if (piece.tumble > 0) {
            piece.tumble += dt / 0.6f;
            if (piece.tumble >= 1) {
                piece.tumble = 0;
                piece.over = !piece.over;
            }
        } else if (Math.abs(current) > 0.35f && random.nextFloat() < dt * 0.3f * Math.abs(current)) {
            piece.tumble = 0.001f;
        }
    }

    private static float risen(float t) {
        float rest = t - 1;
        return 1 + rest * rest * (3.6f * rest + 2.6f);
    }

    private static void leaveWake(Piece piece, CauldronSurface surface, float live, float dt) {
        piece.wakeTime += dt;
        float travelled = (float)Math.hypot(piece.x - piece.wakeX, piece.z - piece.wakeZ) * 16;
        if (travelled < 0.4f) return;
        float speed = travelled / Math.max(piece.wakeTime, 0.001f);
        piece.wakeX = piece.x;
        piece.wakeZ = piece.z;
        piece.wakeTime = 0;
        float strength = 0.7f * Math.min(1, (speed - 0.4f) / 1.6f);
        if (piece.rise >= 1 && live > 0.01f) {
            float width = piece.size * live * 0.36f / (float)BrewLiquid.BOUNDS.width();
            surface.wake(BrewLiquid.normalize(piece.x), BrewLiquid.normalize(piece.z), width, strength);
        }
    }

    private static float subSize(Piece piece, FragmentSprite.Region region) {
        return piece.size * Math.max(region.width(), region.height()) / Math.max(piece.region.width(), piece.region.height());
    }

    private Piece make(FragmentSprite.Region region, float x, float z, float size, float vx, float vz, int depth) {
        return new Piece(region, depth, Mth.clamp(x, EDGE, 1-EDGE), Mth.clamp(z, EDGE, 1-EDGE),
                vx, vz, size, random.nextFloat() * 360, random.nextFloat() * 6.28f,
                0.4f + random.nextFloat() * 0.8f, random.nextFloat() * 2 - 1);
    }

    void releasePigment(LiquidPigments pigments, double age, float progress, float x, float z, int color) {
        if (age < BrewingCauldron.DROP_TICKS) return;
        double travel = pigmentPositionKnown ? Math.hypot(x - pigmentX, z - pigmentZ) : 0;
        if (fractured && !pieces.isEmpty()) {
            travel = 0;
            for (Piece piece : pieces) {
                travel += Math.hypot(piece.x - piece.pigmentX, piece.z - piece.pigmentZ);
            }
            travel /= pieces.size();
        }
        // Moving pieces leach a limited reserve between accepted stirring gestures.
        pigmentTravel += (float)Math.min(travel, 0.12);
        float bloom = BrewLiquid.smooth((float)(age - BrewingCauldron.DROP_TICKS) / 12);
        float exposed = 0.12f * bloom + 0.16f * BrewLiquid.smooth(pigmentTravel / 0.65f)
                + (fractured ? 0.12f : 0);
        float dissolved = exposed + (1 - exposed) * dissolution.dissolved(Math.max(progress, furthestProgress));
        float amount = Math.max(0, dissolved - releasedPigment) * 480;
        releasedPigment = Math.max(releasedPigment, dissolved);
        if (!fractured || pieces.isEmpty()) {
            depositRibbon(pigments, pigmentPositionKnown ? pigmentX : x, pigmentPositionKnown ? pigmentZ : z,
                    x, z, dissolution.pigmentRadius, color, amount);
        } else {
            int area = ingredientRegion.width() * ingredientRegion.height();
            for (Piece piece : pieces) {
                double share = (double)piece.region.width() * piece.region.height() / area;
                double radius = Mth.clamp(piece.size * 0.55, 0.035, dissolution.pigmentRadius);
                depositRibbon(pigments, piece.pigmentX, piece.pigmentZ, piece.x, piece.z, radius, color, amount * share);
                piece.pigmentX = piece.x;
                piece.pigmentZ = piece.z;
            }
        }
        pigmentX = x;
        pigmentZ = z;
        pigmentPositionKnown = true;
    }

    private static void depositRibbon(LiquidPigments pigments, float fromX, float fromZ, float x, float z,
                                      double radius, int color, double amount) {
        if (amount <= 0) return;
        pigments.depositPath(Mth.clamp(BrewLiquid.normalize(fromX), 0, 1), Mth.clamp(BrewLiquid.normalize(fromZ), 0, 1),
                Mth.clamp(BrewLiquid.normalize(x), 0, 1), Mth.clamp(BrewLiquid.normalize(z), 0, 1),
                radius, color, amount);
    }
    void separateFrom(IngredientFragments other, float progress) {
        for (Piece a : pieces) {
            if (visibility(a, progress) < 0.05f) continue;
            for (Piece b : other.pieces) {
                if (other.visibility(b, progress) >= 0.05f) separate(a, b, visibility(a, progress), other.visibility(b, progress));
            }
        }
    }

    private static void separate(Piece a, Piece b, float liveA, float liveB) {
        float dx = b.x - a.x, dz = b.z - a.z;
        float distance = (float)Math.hypot(dx, dz);
        float minimum = (a.size * liveA + b.size * liveB) * 0.36f;
        if (distance >= minimum) return;
        float push = (minimum - distance) * 0.5f;
        float nx = distance > 0.001f ? dx / distance : 1;
        float nz = distance > 0.001f ? dz / distance : 0;
        a.x -= nx * push;
        a.z -= nz * push;
        b.x += nx * push;
        b.z += nz * push;
        a.touching = b.touching = true;
        clamp(a, liveA);
        clamp(b, liveB);
    }

    private static void clamp(Piece piece, float live) {
        float edge = Math.max(EDGE, (1 - (float)BrewLiquid.BOUNDS.width()) / 2 + piece.size * live * 0.5f);
        piece.x = Mth.clamp(piece.x, edge, 1-edge);
        piece.z = Mth.clamp(piece.z, edge, 1-edge);
    }

    private float visibility(Piece piece, float progress) {
        return piece.grown * pieceRemaining(piece, remaining(progress));
    }

    private static float pieceRemaining(Piece piece, float remaining) {
        return (float)Math.pow(remaining, piece.shrinkExponent);
    }

    void render(PoseStack pose, MultiBufferSource buffers, int light, float height, float progress,
                double time, CauldronSurface surface, ItemStack ingredient, int pigment) {
        float remaining = remaining(progress);
        if (pieces.isEmpty() || remaining <= 0) return;
        TextureAtlasSprite sprite = ingredient.is(Items.NETHER_WART) ? BrewLiquid.sprite("item/nether_wart")
                : ingredient.is(Items.GLISTERING_MELON_SLICE) ? BrewLiquid.sprite("item/glistering_melon_slice")
                : Minecraft.getInstance().getItemRenderer().getModel(ingredient, Minecraft.getInstance().level, null, 0).getParticleIcon();
        for (int i = 0; i < pieces.size(); i++) {
            Piece piece = pieces.get(i);
            float solidFraction = pieceRemaining(piece, remaining);
            float size = piece.size * piece.grown * solidFraction;
            if (size < 0.004f) continue;
            float hop = (float)Math.sin(piece.tumble * Math.PI) * (0.45f / 16);
            float y = height + BrewLiquid.waveHeight(surface, piece.x, piece.z) + 0.16f / 16 + piece.size * 0.1f
                    + hop - (2.2f / 16) * (1 - risen(piece.rise))
                    - dissolution.sinkDepth * (1 - solidFraction);
            pose.pushPose();
            pose.translate(piece.x, y, piece.z);
            pose.mulPose(Axis.YP.rotationDegrees(piece.yaw));
            float rock = (float)Math.sin(piece.phase + piece.wander * 3) * 0.06f;
            float roll = (piece.over ? 1 : 0) + BrewLiquid.smooth(piece.tumble);
            pose.mulPose(Axis.XP.rotation(rock + roll * (float)Math.PI));
            pose.scale(1, dissolution.thickness * (0.65f + 0.35f * solidFraction), 1);
            if (dissolution == IngredientReactions.Dissolution.CRYSTALLINE) pose.scale(0.58f, 1.25f, 1.25f);
            FragmentSprite.render(pose, buffers, sprite, piece.region, size, light);
            pose.popPose();
            BrewEffects.dissolutionParticles(pose, buffers, dissolution, pigment,
                    piece.x, height + BrewLiquid.waveHeight(surface, piece.x, piece.z), piece.z, time, piece.phase, remaining);
        }
    }

    int count() { return pieces.size(); }
    float x(int index) { return pieces.get(index).x; }
    float z(int index) { return pieces.get(index).z; }

    private static final class Piece {
        float x, z, pigmentX, pigmentZ, vx, vz, yaw, grown, phase, cooldown = 0.38f;
        float angle, wayX, wayZ, rise, tumble, wakeX, wakeZ, wakeTime;
        boolean touching, over;
        final float size, shrinkExponent;
        final float reach, wander;
        final FragmentSprite.Region region;
        final int depth;

        Piece(FragmentSprite.Region region, int depth, float x, float z, float vx, float vz, float size, float yaw, float phase,
              float shrinkExponent, float wander) {
            this.region = region;
            this.depth = depth;
            this.x = pigmentX = wakeX = x; this.z = pigmentZ = wakeZ = z; this.vx = vx; this.vz = vz;
            this.size = size; this.yaw = yaw; this.phase = phase; this.shrinkExponent = shrinkExponent;
            this.wander = wander;
            angle = (float)Math.atan2(z - 0.5f, x - 0.5f);
            reach = Mth.clamp(Math.max(Math.abs(x - 0.5f), Math.abs(z - 0.5f)) / orbitRoom(), (float)Math.sqrt(0.06), 1);
            updateWay();
        }

        private float orbitRoom() {
            return 0.9f * ((float)BrewLiquid.BOUNDS.width() / 2 - size * 0.3f);
        }

        void updateWay() {
            float cos = (float)Math.cos(angle), sin = (float)Math.sin(angle);
            float stretch = reach * orbitRoom() / Math.max(Math.abs(cos), Math.abs(sin));
            wayX = 0.5f + cos * stretch;
            wayZ = 0.5f + sin * stretch;
        }
    }
}
