package io.github.jayyybieee.immersivealchemy.client;

import net.minecraft.world.phys.Vec3;

final class StationAxes {
    private StationAxes() {}

    static Vec3 side(float angle) {
        double radians = Math.toRadians(angle);
        return new Vec3(Math.cos(radians), 0, Math.sin(radians));
    }

    static Vec3 sideNormal(float angle) {
        Vec3 side = side(angle);
        return new Vec3(-side.z, 0, side.x);
    }
}
