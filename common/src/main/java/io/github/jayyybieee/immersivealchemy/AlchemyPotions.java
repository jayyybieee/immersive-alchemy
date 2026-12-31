package io.github.jayyybieee.immersivealchemy;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.alchemy.Potion;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Supplier;

public final class AlchemyPotions {
    private static Supplier<MobEffect> arcanePower;

    static void register(BiFunction<String, Supplier<MobEffect>, Supplier<MobEffect>> effect,
                         BiConsumer<String, Supplier<Potion>> potion) {
        var frostbite = effect.apply("frostbite", Frostbite::new);
        var toughness = effect.apply("toughness", () ->
                new Passive(MobEffectCategory.BENEFICIAL, 0xa9b6bc).addAttributeModifier(Attributes.ARMOR_TOUGHNESS,
                        "8be6998a-8a57-4b0a-81b4-574693c4af33", 4, AttributeModifier.Operation.ADDITION));
        var spectralSight = effect.apply("spectral_sight", SpectralSight::new);
        arcanePower = effect.apply("arcane_power", () -> new Passive(MobEffectCategory.BENEFICIAL, 0xb16fea));
        var chaos = effect.apply("chaos", ChaosEffect::new);

        potion(potion, "blindness", () -> MobEffects.BLINDNESS, 20 * 20);
        potion(potion, "frostbite", frostbite, 20 * 12);
        potion(potion, "resistance", () -> MobEffects.DAMAGE_RESISTANCE, 20 * 90);
        potion(potion, "toughness", toughness, 20 * 90);
        potion(potion, "spectral_sight", spectralSight, 20 * 60);
        potion(potion, "levitation", () -> MobEffects.LEVITATION, 20 * 8);
        potion(potion, "arcane_power", arcanePower, 20 * 90);
        potion(potion, "chaos", chaos, 1);
    }

    private static void potion(BiConsumer<String, Supplier<Potion>> registry, String name, Supplier<MobEffect> effect, int duration) {
        registry.accept(name, () -> new Potion(ImmersiveAlchemy.MOD_ID + "." + name, new MobEffectInstance(effect.get(), duration)));
    }

    public static float amplifyMagic(DamageSource source, float damage) {
        if (arcanePower != null && (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC))
                && source.getEntity() instanceof LivingEntity caster) {
            MobEffectInstance arcane = caster.getEffect(arcanePower.get());
            if (arcane != null) return damage * (1 + 0.5f * (arcane.getAmplifier() + 1));
        }
        return damage;
    }

    private static final class Passive extends MobEffect {
        private Passive(MobEffectCategory category, int color) { super(category, color); }
    }

    private static final class Frostbite extends MobEffect {
        private Frostbite() { super(MobEffectCategory.HARMFUL, 0x9bd7f2); }

        @Override
        public boolean isDurationEffectTick(int duration, int amplifier) { return true; }

        @Override
        public void applyEffectTick(LivingEntity entity, int amplifier) {
            if (!entity.level().isClientSide && entity.canFreeze()) {
                // Maintain full freezing despite the two ticks of thawing applied outside powdered snow.
                entity.setTicksFrozen(Math.max(entity.getTicksFrozen(), entity.getTicksRequiredToFreeze() + 2));
            }
        }
    }

    private static final class SpectralSight extends MobEffect {
        private SpectralSight() { super(MobEffectCategory.BENEFICIAL, 0x8ed9cb); }

        @Override
        public boolean isDurationEffectTick(int duration, int amplifier) { return duration % 20 == 0; }

        @Override
        public void applyEffectTick(LivingEntity entity, int amplifier) {
            if (!entity.level().isClientSide) {
                double radius = 12 + amplifier * 4;
                for (Mob mob : entity.level().getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(radius),
                        target -> target != entity && target.isAlive() && target.distanceToSqr(entity) <= radius * radius)) {
                    mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 25, 0, true, false));
                }
            }
        }
    }

}
