package io.github.jayyybieee.immersivealchemy.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

/** The fixed cauldron's waves and wakes, adapted from Diegesis's MIT-licensed LiquidSim. */
final class CauldronSurface {
    private static final int GRID = 12;
    private static final float STEP = 1f / 60;
    private static final int WAKE_GRID = 64;
    private static final float WAKE_SPAN = 1.5f;
    private static final int SHADE_GRID = 16;

    private final float[] heights = new float[GRID * GRID];
    private final float[] speeds = new float[GRID * GRID];
    private float stepDebt, boilDebt;
    private boolean rippling;

    private float[] wakes;
    private float[] spareWakes;
    private boolean wakesVisible;
    private float blurClock;
    private float wakeLife = 1.2f, wakeContrast = 0.25f;
    private float cos = 1, sin;

    void advance(float dt, float phase, float mottle, float agitation) {
        cos = (float)Math.cos(phase);
        sin = (float)Math.sin(phase);
        wakeLife = BrewLiquid.lerp(1.2f, 9, mottle);
        wakeContrast = BrewLiquid.lerp(0.25f, 1, mottle);
        boilDebt += dt * agitation * 26;
        while (boilDebt >= 1) {
            boilDebt -= 1;
            var random = ThreadLocalRandom.current();
            ripple(random.nextFloat(0.05f, 0.95f), random.nextFloat(0.05f, 0.95f), 0.1f + 0.28f * agitation);
        }
        if (rippling) {
            stepDebt = Math.min(stepDebt + dt, 3 * STEP);
            while (stepDebt >= STEP) {
                stepDebt -= STEP;
                stepWaves();
            }
        }
        if (wakesVisible) updateWakes(dt);
    }

    /** Strength is in model pixels, positive for a downward impulse. */
    void ripple(double u, double v, float strength) {
        float cx = (float)u * (GRID - 1), cz = (float)v * (GRID - 1);
        for (int row = Math.max(0, (int)cz - 2); row <= Math.min(GRID - 1, (int)cz + 3); row++) {
            for (int col = Math.max(0, (int)cx - 2); col <= Math.min(GRID - 1, (int)cx + 3); col++) {
                float dx = col - cx, dz = row - cz;
                speeds[row * GRID + col] -= strength * 0.5f * (float)Math.exp(-(dx * dx + dz * dz) / 2.2f);
            }
        }
        rippling = true;
    }

    private void stepWaves() {
        for (int row = 0; row < GRID; row++) {
            int near = Math.max(0, row - 1) * GRID;
            int far = Math.min(GRID - 1, row + 1) * GRID;
            for (int col = 0; col < GRID; col++) {
                int cell = row * GRID + col;
                float pull = heights[row * GRID + Math.max(0, col - 1)]
                        + heights[row * GRID + Math.min(GRID - 1, col + 1)]
                        + heights[near + col] + heights[far + col] - 4 * heights[cell];
                speeds[cell] = (speeds[cell] + pull * 0.19f) * 0.972f;
            }
        }
        float mean = 0;
        for (int i = 0; i < heights.length; i++) {
            heights[i] = (heights[i] + speeds[i]) * 0.996f;
            mean += heights[i];
        }
        mean /= heights.length;
        float highest = 0;
        for (int i = 0; i < heights.length; i++) {
            heights[i] = Mth.clamp(heights[i] - mean, -4, 4);
            highest = Math.max(highest, Math.abs(heights[i]) + Math.abs(speeds[i]));
        }
        if (highest < 0.004f) {
            rippling = false;
            Arrays.fill(heights, 0);
            Arrays.fill(speeds, 0);
        }
    }

    boolean rippling() { return rippling; }

    float height(double u, double v) {
        if (!rippling) return 0;
        float x = (float)Mth.clamp(u, 0, 1) * (GRID - 1), z = (float)Mth.clamp(v, 0, 1) * (GRID - 1);
        return sample(heights, GRID, x, z) / 16;
    }

    Vec3 normal(double u, double v) {
        double step = 1.0 / (GRID - 1);
        double left = Math.max(0, u - step), right = Math.min(1, u + step);
        double near = Math.max(0, v - step), far = Math.min(1, v + step);
        double dx = (height(right, v) - height(left, v)) / (BrewLiquid.BOUNDS.width() * (right - left));
        double dz = (height(u, far) - height(u, near)) / (BrewLiquid.BOUNDS.depth() * (far - near));
        return new Vec3(-dx, 1, -dz).normalize();
    }

    void wake(double u, double v, float width, float strength) {
        if (strength <= 0) return;
        if (wakes == null) {
            wakes = new float[WAKE_GRID * WAKE_GRID];
            spareWakes = new float[wakes.length];
        }
        float x = (float)u - 0.5f, z = (float)v - 0.5f;
        float cx = sheetCell(x * cos + z * sin), cz = sheetCell(z * cos - x * sin);
        float radius = Math.max(2.7f, width / WAKE_SPAN * WAKE_GRID);
        int reach = (int)radius + 1;
        for (int row = Math.max(0, (int)cz - reach); row <= Math.min(WAKE_GRID - 1, (int)cz + reach); row++) {
            for (int col = Math.max(0, (int)cx - reach); col <= Math.min(WAKE_GRID - 1, (int)cx + reach); col++) {
                float dx = col + 0.5f - cx, dz = row + 0.5f - cz;
                float near = 1 - (dx * dx + dz * dz) / (radius * radius);
                int cell = row * WAKE_GRID + col;
                wakes[cell] = Math.max(wakes[cell], strength * near);
            }
        }
        wakesVisible = true;
    }

    private void updateWakes(float dt) {
        float keep = (float)Math.exp(-dt * 3 / wakeLife);
        float highest = 0;
        for (int i = 0; i < wakes.length; i++) {
            wakes[i] *= keep;
            highest = Math.max(highest, wakes[i]);
        }
        wakesVisible = highest > 0.01f;
        if (!wakesVisible) {
            Arrays.fill(wakes, 0);
            Arrays.fill(spareWakes, 0);
            return;
        }
        blurClock -= dt;
        if (blurClock > 0) return;
        blurClock = 0.12f;
        for (int row = 1; row < WAKE_GRID - 1; row++) {
            for (int col = 1; col < WAKE_GRID - 1; col++) {
                int i = row * WAKE_GRID + col;
                float around = (wakes[i - 1] + wakes[i + 1] + wakes[i - WAKE_GRID] + wakes[i + WAKE_GRID]) / 4;
                spareWakes[i] = BrewLiquid.lerp(wakes[i], around, 0.1f);
            }
        }
        float[] spare = wakes;
        wakes = spareWakes;
        spareWakes = spare;
    }

    float trail(double u, double v) {
        if (!wakesVisible) return 0;
        float x = (float)u - 0.5f, z = (float)v - 0.5f;
        float cx = sheetCell(x * cos + z * sin) - 0.5f, cz = sheetCell(z * cos - x * sin) - 0.5f;
        if (cx < 0 || cz < 0 || cx >= WAKE_GRID - 1 || cz >= WAKE_GRID - 1) return 0;
        return sample(wakes, WAKE_GRID, cx, cz);
    }

    float wakeShade(double u, double v) {
        if (!wakesVisible) return 0;
        double step = 1.0 / SHADE_GRID;
        float dx = trail(u + step, v) - trail(u - step, v);
        float dz = trail(u, v + step) - trail(u, v - step);
        float shade = (dx * -0.6f + dz * -0.8f) * 1.1f - trail(u, v) * 0.22f;
        return Mth.clamp(shade * wakeContrast, -0.5f, 0.5f);
    }

    private static float sheetCell(float offset) {
        return (offset / WAKE_SPAN + 0.5f) * WAKE_GRID;
    }

    private static float sample(float[] grid, int size, float x, float z) {
        int col = Math.min((int)x, size - 2), row = Math.min((int)z, size - 2);
        int i = row * size + col;
        float near = BrewLiquid.lerp(grid[i], grid[i + 1], x - col);
        float far = BrewLiquid.lerp(grid[i + size], grid[i + size + 1], x - col);
        return BrewLiquid.lerp(near, far, z - row);
    }

    void clear() {
        if (rippling) {
            Arrays.fill(heights, 0);
            Arrays.fill(speeds, 0);
        }
        if (wakesVisible) {
            Arrays.fill(wakes, 0);
            Arrays.fill(spareWakes, 0);
        }
        stepDebt = boilDebt = blurClock = sin = 0;
        cos = 1;
        rippling = wakesVisible = false;
    }
}
