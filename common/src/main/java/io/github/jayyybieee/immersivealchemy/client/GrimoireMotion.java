package io.github.jayyybieee.immersivealchemy.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Shared book hinge, page turn and facing calculations. */
final class GrimoireMotion {
    private GrimoireMotion() {}

    static final float OPEN_ANGLE = 8;
    static final double TURN_SECONDS = 0.53;
    static final double WRITING_DELAY = 0.12;
    static final double WRITING_SECONDS = 4.6;
    static final float OPEN_RUSTLE_AT = 0.40f;
    static final float OPEN_END = 0.86f;

    static float opening(double seconds) {
        return BrewLiquid.smooth(stage((float)seconds, 0.20f, OPEN_END));
    }

    static float summonRise(float age) {
        return 1.14f * BrewLiquid.smooth(stage(age, 0, 0.36f))
                - 0.14f * BrewLiquid.smooth(stage(age, 0.36f, 0.70f));
    }

    static float openingPageLift(float age) {
        float lift = BrewLiquid.smooth(stage(age, 0.28f, 0.47f));
        return lift * (1 - BrewLiquid.smooth(stage(age, 0.47f, 0.79f)));
    }

    static float leafAngle(float open) {
        return BrewLiquid.lerp(88, OPEN_ANGLE, open);
    }

    static float leafOffset(float open) {
        double angle = Math.toRadians(leafAngle(open));
        float paperReach = (float)(0.040 * Math.sin(angle) - 0.006 * Math.cos(angle));
        return Math.max(0.048f * (1 - open), paperReach + 0.001f);
    }

    static float sheetAngle(float progress, boolean forward) {
        float p = Mth.clamp(progress, 0, 1);
        float t = p * p * p * (p * (6 * p - 15) + 10);
        return forward ? BrewLiquid.lerp(-OPEN_ANGLE, -180 + OPEN_ANGLE, t)
                : BrewLiquid.lerp(-180 + OPEN_ANGLE, -OPEN_ANGLE, t);
    }

    static float sheetCurl(float progress, boolean forward) {
        if (progress <= 0 || progress >= 1) return 0;
        float lift = (float)Math.sin(Math.PI * progress);
        return (forward ? 1 : -1) * lift * (0.018f + 0.008f * (float)Math.sin(2 * Math.PI * progress));
    }

    static float stackArtworkDepth(float sheetAngle, boolean left) {
        float stackAngle = left ? -180 + OPEN_ANGLE : -OPEN_ANGLE;
        return BrewLiquid.lerp(0.10f, 1, BrewLiquid.smooth(Math.abs(sheetAngle - stackAngle) / 28));
    }

    static Quaternionf stationFacing(Vec3 cameraSide, Vec3 center, Vec3 camera) {
        Vec3 direction = camera.subtract(center);
        double stationYaw = Math.atan2(cameraSide.x, cameraSide.z);
        double sightYaw = Math.atan2(direction.x * cameraSide.z - direction.z * cameraSide.x,
                direction.x * cameraSide.x + direction.z * cameraSide.z);
        double offset = Mth.clamp(sightYaw * 0.28, Math.toRadians(-12), Math.toRadians(12));
        return new Quaternionf().rotationY((float)(stationYaw + offset)).rotateX((float)Math.toRadians(-48));
    }

    /** Place a raised effect along the same sight ray as its item to avoid parallax on tilted pages. */
    static Vec3 overlayCenter(Vec3 camera, Vec3 item, double z) {
        double distance = camera.z - item.z;
        if (Math.abs(distance) < 0.001) return new Vec3(item.x, item.y, z);
        return item.add(camera.subtract(item).scale((z - item.z) / distance));
    }
    static float writing(double seconds) {
        return Mth.clamp((float)((seconds - WRITING_DELAY) / WRITING_SECONDS), 0, 1);
    }

    static final float TITLE_END = 0.48f;
    static final float POTION_END = 0.63f;
    static final float INGREDIENTS_END = 0.85f;

    static float stage(float progress, float from, float to) {
        return Mth.clamp((progress - from) / (to - from), 0, 1);
    }

    record WingStroke(float sweep, float bank, float fold) {}

    static final double DOWNSTROKE_END = 0.255;

    static double wingCycle(double time) {
        return time * 0.042;
    }

    static double hoverHeight(double time) {
        return 0.012 * (2 * (15 - wingStroke(wingCycle(time)).bank()) / 33 - 1);
    }

    static WingStroke openingWingStroke(float age, WingStroke idle) {
        if (age >= OPEN_END) return idle;
        float spread = BrewLiquid.smooth(stage(age, 0, 0.17f));
        float downstroke = BrewLiquid.smooth(stage(age, 0.17f, 0.36f));
        float settle = BrewLiquid.smooth(stage(age, 0.36f, OPEN_END));
        return new WingStroke(
                BrewLiquid.lerp(72 - 58 * spread + 42 * downstroke, idle.sweep(), settle),
                BrewLiquid.lerp(6 + 19 * spread - 47 * downstroke, idle.bank(), settle),
                BrewLiquid.lerp(58 - 33 * spread - 17 * downstroke, idle.fold(), settle));
    }

    static WingStroke wingStroke(double cycle) {
        cycle -= Math.floor(cycle);
        // The broad downstroke sweeps back quickly; the smaller, bent wing recovers more slowly.
        float thrust = cycle < DOWNSTROKE_END
                ? BrewLiquid.smooth((float)(cycle / DOWNSTROKE_END))
                : 1 - BrewLiquid.smooth((float)((cycle - DOWNSTROKE_END) / (1 - DOWNSTROKE_END)));
        float fold = 8 + 19 * (1 - thrust);
        return new WingStroke(13 + 42 * thrust, 15 - 33 * thrust, fold);
    }
}
