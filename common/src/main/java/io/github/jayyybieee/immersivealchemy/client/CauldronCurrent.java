package io.github.jayyybieee.immersivealchemy.client;

import net.minecraft.world.phys.Vec3;

/** Spoon-driven circulation adapted from Hands-On Delight's MIT-licensed PotBehavior. */
final class CauldronCurrent {
    private float swirl;
    private float direction = 1;
    private float phase;

    void advance(float dt, float x, float z, float dx, float dz, boolean immersed) {
        if (immersed && dt > 0) {
            // Hands-On Delight measures the tip's path in model pixels.
            float moved = (float)Math.hypot(dx, dz) * 16;
            float cross = (x * dz - z * dx) * 256;
            if (moved > 0.02f && Math.abs(cross) > 0.001f) {
                direction = BrewLiquid.lerp(direction, Math.signum(cross), Math.min(1, dt * 1.5f));
            }
            float wanted = Math.min(1, moved / dt / 7);
            if (wanted > swirl) swirl = BrewLiquid.lerp(swirl, wanted, Math.min(1, dt * 2.5f));
        }
        swirl *= (float)Math.pow(0.5, dt / 0.9f);
        phase += angularVelocity() * dt;
    }

    float angularVelocity() { return (0.05f + swirl * 1.5f) * direction; }
    float phase() { return phase; }

    Vec3 velocityAt(double x, double z) {
        float angular = angularVelocity();
        return new Vec3(-z * angular, 0, x * angular);
    }

    void clear() {
        swirl = phase = 0;
        direction = 1;
    }
}
