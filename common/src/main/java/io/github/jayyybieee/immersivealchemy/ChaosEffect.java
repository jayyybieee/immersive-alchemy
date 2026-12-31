package io.github.jayyybieee.immersivealchemy;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.InstantenousMobEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

public final class ChaosEffect extends InstantenousMobEffect {
    private static final List<Holder<MobEffect>> OUTCOMES = List.of(MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST,
            MobEffects.REGENERATION, MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.POISON);

    ChaosEffect() {
        super(MobEffectCategory.NEUTRAL, 0xd65aa9);
    }

    @Override
    public boolean applyEffectTick(LivingEntity target, int amplifier) {
        applyFromPotion(target, amplifier, List.of());
        return true;
    }

    public void applyFromPotion(LivingEntity target, int amplifier, Iterable<MobEffectInstance> effects) {
        if (target.level().isClientSide) return;
        var outcomes = eligibleOutcomes(effects);
        var outcome = outcomes.get(target.getRandom().nextInt(outcomes.size()));
        target.addEffect(new MobEffectInstance(outcome, 20 * 20, amplifier));
    }

    static List<Holder<MobEffect>> eligibleOutcomes(Iterable<MobEffectInstance> effects) {
        var eligible = new ArrayList<>(OUTCOMES);
        for (var effect : effects) eligible.remove(effect.getEffect());
        return eligible.isEmpty() ? OUTCOMES : eligible;
    }
}
