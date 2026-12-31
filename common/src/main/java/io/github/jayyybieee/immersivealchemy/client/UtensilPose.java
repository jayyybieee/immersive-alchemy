package io.github.jayyybieee.immersivealchemy.client;

import io.github.jayyybieee.immersivealchemy.BrewingCauldron;
import io.github.jayyybieee.styxlib.api.PointerRay;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The same tool pivot and handle used by rendering and pointer picking. */
record UtensilPose(Vec3 bowl, float yaw, float tilt, float scale) {
    static UtensilPose spoon(BlockPos pos, float angle, float radius, float grip) {
        float safeRadius = Mth.clamp(radius, 0, BrewingCauldron.MAX_SPOON_RADIUS / 100f);
        double radians = Math.toRadians(angle);
        float y = 0.35f;
        Vec3 center = new Vec3(pos.getX() + 0.5 + Math.cos(radians) * safeRadius,
                pos.getY() + y, pos.getZ() + 0.5 + Math.sin(radians) * safeRadius);
        // The end stays near the floor; the long handle rests against a wall and straightens in the hand.
        // The rim is square: a diagonal lean has more room than a cardinal one.
        double directionExtent = Math.max(Math.abs(Math.cos(radians)), Math.abs(Math.sin(radians)));
        double halfHandle = 0.05325 + 0.01725 * Math.abs(Math.sin(radians * 2));
        float clearance = (float)((0.375 - halfHandle) / directionExtent - safeRadius);
        float allowed = (float)Math.toDegrees(Math.atan(Math.max(0, clearance) / (1 - y)));
        float heldTilt = 7 * safeRadius / (BrewingCauldron.MAX_SPOON_RADIUS / 100f);
        float tilt = -Math.min(allowed, BrewLiquid.lerp(Math.min(34, allowed), heldTilt, Mth.clamp(grip, 0, 1)));
        return new UtensilPose(center, angle, tilt, 1.40f);
    }

    /** Finds a legal pivot and lean whose original grab point lies on the mouse ray. */
    static UtensilPose held(BlockPos pos, PointerRay pointer, Vec3 anchor, UtensilPose previous, float resistance) {
        Vec3 center = Vec3.atLowerCornerOf(pos).add(0.5, 0.35, 0.5);
        double distance = Math.max(0.15, anchor.y);
        double reach = BrewingCauldron.MAX_SPOON_RADIUS / 100.0;
        UtensilPose best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        float preferredRadius = previous == null ? 0 : (float)previous.bowl().subtract(center).horizontalDistance();

        // Many combinations of submerged pivot and shaft tilt can reach the same cursor.
        // Sample legal pivot radii and prefer the upright solution with continuous motion.
        for (int sample = 0; sample <= 40; sample++) {
            double radius = reach * sample / 40;
            Vec3 requested = pointer.intersectPlane(center.add(0, distance, 0), new Vec3(0, 1, 0))
                    .orElse(center);
            UtensilPose candidate = null;
            for (int iteration = 0; iteration < 6; iteration++) {
                Vec3 horizontal = requested.subtract(center);
                double angle = Math.atan2(horizontal.z, horizontal.x);
                double wantedRadius = Math.hypot(horizontal.x, horizontal.z);
                double extent = Math.max(Math.abs(Math.cos(angle)), Math.abs(Math.sin(angle)));
                double halfHandle = 0.05325 + 0.01725 * Math.abs(Math.sin(angle * 2));
                double rimClearance = (0.375 - halfHandle) / extent - radius;
                double allowed = Math.atan(Math.max(0, rimClearance) / 0.65);
                double inclination = Mth.clamp(Math.asin(Mth.clamp((wantedRadius - radius) / distance, -1, 1)), 0, allowed);
                candidate = new UtensilPose(center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius),
                        (float)Math.toDegrees(angle), (float)-Math.toDegrees(inclination), 1.40f);
                Vec3 grab = candidate.anchorWorld(anchor);
                Vec3 sideOffset = grab.subtract(candidate.bowl.add(candidate.axis().scale(distance)));
                requested = pointer.intersectPlane(new Vec3(0, grab.y, 0), new Vec3(0, 1, 0))
                        .orElse(grab).subtract(sideOffset);
            }
            Vec3 grab = candidate.anchorWorld(anchor);
            Vec3 toGrab = grab.subtract(pointer.origin());
            double error = toGrab.cross(pointer.direction()).lengthSqr();
            double upright = Math.abs(candidate.tilt + 7 * radius / reach);
            double continuity = Math.abs(radius - preferredRadius);
            double drag = previous == null ? 0 : candidate.bowl.distanceTo(previous.bowl) * resistance;
            double score = error * 10000 + upright * 0.0008 + continuity * 0.015 + drag;
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }
    /** The same rotation used when rendering the stick, with local coordinates in block units. */
    Quaternionf rotation() {
        Vec3 axis = axis();
        return new Quaternionf().rotationTo(0, 1, 0, (float)axis.x, (float)axis.y, (float)axis.z);
    }

    Vec3 anchorWorld(Vec3 local) {
        Vector3f transformed = rotation().transform(new Vector3f((float)local.x, (float)local.y, (float)local.z));
        return bowl.add(new Vec3(transformed));
    }

    /** Raycast the actual rectangular wooden handle and retain the clicked location in its local space. */
    Vec3 stickAnchor(PointerRay pointer, double minY) {
        Quaternionf inverse = rotation().conjugate();
        Vec3 relative = pointer.origin().subtract(bowl);
        Vec3 origin = new Vec3(inverse.transform(new Vector3f((float)relative.x, (float)relative.y, (float)relative.z)));
        Vec3 direction = new Vec3(inverse.transform(new Vector3f((float)pointer.direction().x,
                (float)pointer.direction().y, (float)pointer.direction().z)));
        double half = scale * 0.8 * 0.75 / 16.0;
        AABB box = new AABB(-half, scale * 0.5 / 16.0, -half, half, scale * 12.5 / 16.0, half);
        Vec3 exact = box.clip(origin, origin.add(direction.scale(8)))
                .filter(point -> anchorWorld(point).y >= minY).orElse(null);
        if (exact != null) return exact;

        // A small tolerance helps when the handle is almost edge-on.
        double minLocalY = Math.max(scale * 0.5 / 16.0, (minY - bowl.y) / axis().y);
        double maxLocalY = scale * 12.5 / 16.0;
        if (minLocalY > maxLocalY) return null;
        return new PointerRay(origin, direction).grabSegment(new Vec3(0, minLocalY, 0),
                new Vec3(0, maxLocalY, 0), half + 0.025).orElse(null);
    }

    Vec3 atHeight(double y) {
        Vec3 axis = axis();
        return bowl.add(axis.scale((y - bowl.y) / axis.y));
    }
    boolean hit(Vec3 origin, Vec3 ray) {
        return grabPoint(origin, ray) != null;
    }

    Vec3 axis() {
        double inclination = Math.toRadians(tilt);
        double rotation = Math.toRadians(yaw);
        return new Vec3(-Math.cos(rotation) * Math.sin(inclination), Math.cos(inclination),
                -Math.sin(rotation) * Math.sin(inclination));
    }

    Vec3 grabPoint(Vec3 origin, Vec3 ray) {
        return grabPoint(origin, ray, bowl.y, false);
    }

    Vec3 grabPoint(Vec3 origin, Vec3 ray, double minHeight, boolean stick) {
        Vec3 axis = axis();
        double startDistance = Math.max(0.06 * scale, (minHeight - bowl.y) / Math.max(0.1, axis.y));
        Vec3 start = bowl.add(axis.scale(startDistance));
        double endDistance = (stick ? 12.5 : 13.5) / 16.0 * scale;
        if (startDistance > endDistance) return null;
        Vec3 end = bowl.add(axis.scale(endDistance));
        return new PointerRay(origin, ray).grabSegment(start, end, 0.09).orElse(null);
    }
}
