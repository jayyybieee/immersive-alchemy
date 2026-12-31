package io.github.jayyybieee.immersivealchemy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;
import java.util.Optional;

final class EssenceColor {
    static final String POINTS = "immersive_alchemy:essence_points";

    private EssenceColor() {}

    static CompoundTag points(List<EssenceDefinitions.ResolvedEffect> effects) {
        var points = new CompoundTag();
        for (var effect : effects) points.putInt(effect.effect().toString(), effect.points());
        return points;
    }

    static Optional<Integer> blend(List<MobEffectInstance> effects, CompoundTag points) {
        double red = 0, green = 0, blue = 0;
        int total = 0;
        for (var effect : effects) {
            int weight = effect.getEffect().unwrapKey()
                    .map(key -> points.getInt(key.location().toString())).orElse(0);
            if (weight < 1 || weight > 6) return Optional.empty();
            int color = effect.getEffect().value().getColor();
            red += weight * toLinear(color >> 16 & 255);
            green += weight * toLinear(color >> 8 & 255);
            blue += weight * toLinear(color & 255);
            total += weight;
        }
        if (total == 0) return Optional.empty();
        int r = toSrgb(red / total);
        int g = toSrgb(green / total);
        int b = toSrgb(blue / total);
        return Optional.of(r << 16 | g << 8 | b);
    }

    private static double toLinear(int channel) {
        double srgb = channel / 255.0;
        return srgb <= 0.04045 ? srgb / 12.92 : Math.pow((srgb + 0.055) / 1.055, 2.4);
    }

    private static int toSrgb(double linear) {
        double srgb = linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow(linear, 1 / 2.4) - 0.055;
        return (int) Math.round(255 * Math.clamp(srgb, 0, 1));
    }
}
