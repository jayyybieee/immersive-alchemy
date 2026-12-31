package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A pixel-art item held face-on to the station, with its pouring lip as the pivot. */
final class BucketVisual {
    static final float ITEM_SIZE = 0.52f;
    static final double LIP_HEIGHT = 1.44;
    private static final float FLOW_START = 0.20f, FLOW_END = 0.65f;
    static final float STREAM_TRAVEL = 0.12f;
    static final float CONTACT_START = FLOW_START + STREAM_TRAVEL;
    static final float CONTACT_END = FLOW_END + STREAM_TRAVEL;
    private static final float PREVIEW_TILT = 12, POUR_TILT = 84;

    // Generated item models are centered on the 16-pixel sprite. The outlet is
    // the left edge of the blue water in Minecraft's water_bucket texture.
    static final Vec3 LIP = new Vec3(-4.75 * ITEM_SIZE / 16, 3.5 * ITEM_SIZE / 16, ITEM_SIZE / 32);
    static final double CENTER_HEIGHT = LIP_HEIGHT - rotatedLip(0, PREVIEW_TILT).y;

    private static Quaternionf rotation(float angle, float tilt) {
        return new Quaternionf().rotationY((float)Math.toRadians(-angle))
                .rotateZ((float)Math.toRadians(tilt));
    }

    private static Vec3 rotatedLip(float angle, float tilt) {
        return new Vec3(rotation(angle, tilt).transform(new Vector3f((float)LIP.x, (float)LIP.y, (float)LIP.z)));
    }

    record Pose(Vec3 lip, float angle, float tilt, float scale) {
        Quaternionf rotation() { return BucketVisual.rotation(angle, tilt); }

        Vec3 world(Vec3 local) {
            Vec3 relative = local.subtract(LIP).scale(scale);
            return lip.add(new Vec3(rotation().transform(new Vector3f((float)relative.x,
                    (float)relative.y, (float)relative.z))));
        }

        Vec3 center() { return world(Vec3.ZERO); }
    }

    /** Convert the cursor's center-plane hit to the same lip used by the committed pour. */
    static Vec3 targetFromCenter(Vec3 center, float angle) {
        Vec3 lip = center.add(rotatedLip(angle, PREVIEW_TILT));
        return new Vec3(lip.x, LIP_HEIGHT, lip.z);
    }

    static Pose preview(Vec3 hit, float angle, boolean aligned) {
        if (aligned) {
            Vec3 lip = new Vec3(Mth.clamp(hit.x, 0.24, 0.76), LIP_HEIGHT, Mth.clamp(hit.z, 0.24, 0.76));
            return new Pose(lip, angle, PREVIEW_TILT, 1);
        }
        // Off the basin the item remains upright and centered on the pointer.
        Vec3 center = hit.subtract(rotatedLip(angle, PREVIEW_TILT));
        return new Pose(center.add(rotatedLip(angle, 0)), angle, 0, 1);
    }

    static Pose pour(float x, float z, float angle, float progress) {
        Pose start = preview(new Vec3(x, LIP_HEIGHT, z), angle, true);
        float tip = BrewLiquid.smooth(progress / FLOW_START);
        float settle = 1 - remaining(progress);
        float recover = BrewLiquid.smooth((progress - FLOW_END) / 0.22f);
        float depart = BrewLiquid.smooth((progress - CONTACT_END) / (1 - CONTACT_END));
        float tilt = BrewLiquid.lerp(BrewLiquid.lerp(BrewLiquid.lerp(PREVIEW_TILT, 68, tip), POUR_TILT, settle), 0, recover);
        Vec3 lip = start.lip.add(0, 0.035 * tip + 0.14 * depart, 0)
                .add(StationAxes.sideNormal(angle).scale(0.32 * depart));
        return new Pose(lip, angle, tilt, 1 - depart * 0.98f);
    }

    static float fill(float progress) {
        return 1 - remaining(progress - STREAM_TRAVEL);
    }

    static float remaining(float progress) {
        return 1 - BrewLiquid.smooth((progress - FLOW_START) / (FLOW_END - FLOW_START));
    }

    static float streamHead(float progress) { return Mth.clamp((progress - FLOW_START) / STREAM_TRAVEL, 0, 1); }

    static float streamTail(float progress) { return Mth.clamp((progress - FLOW_END) / STREAM_TRAVEL, 0, 1); }

    static float flow(float progress) {
        return BrewLiquid.smooth((progress - FLOW_START) / 0.07f)
                * (1 - BrewLiquid.smooth((progress - FLOW_END + 0.08f) / 0.08f));
    }

    static Vec3 impact(double x, double z, float angle, float height) {
        Vec3 ahead = new Vec3(x, height, z).add(StationAxes.side(angle).scale(-0.045));
        return new Vec3(Mth.clamp(ahead.x, 0.24, 0.76), height, Mth.clamp(ahead.z, 0.24, 0.76));
    }

    static boolean empty(float remaining) { return remaining <= 0.001f; }

    static void render(PoseStack stack, MultiBufferSource buffers, int light, Pose bucket, float remaining) {
        Minecraft minecraft = Minecraft.getInstance();
        stack.pushPose();
        Vec3 center = bucket.center();
        stack.translate(center.x, center.y, center.z);
        stack.mulPose(bucket.rotation());
        float size = ITEM_SIZE * bucket.scale;
        stack.scale(size, size, size);
        // NONE leaves the generated sprite centered and at its native model scale.
        // Resource packs therefore continue to control the item art.
        minecraft.getItemRenderer().renderStatic(new ItemStack(empty(remaining) ? Items.BUCKET : Items.WATER_BUCKET),
                ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, stack, buffers, minecraft.level, 0);
        stack.popPose();
    }
}
