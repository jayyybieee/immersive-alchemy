package io.github.jayyybieee.immersivealchemy.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import io.github.jayyybieee.immersivealchemy.BrewingCauldron;
import io.github.jayyybieee.immersivealchemy.EssenceDefinitions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Cosmetic completion and resting profiles. New brews use status effects; legacy brews use potion IDs. */
final class PotionReactions extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile Map<ResourceLocation, Profile> profiles = Map.of();
    private static volatile Map<ResourceLocation, Profile> effectProfiles = Map.of();
    private static final double BURST_TICKS = 34;
    private final boolean effects;

    record Profile(IngredientReactions.Reaction completion, IngredientReactions.Reaction ambient, int interval) {}
    record Layer(IngredientReactions.Reaction reaction, long salt) {}
    record Resting(Layer layer, double interval) {}
    record Frame(Layer layer, double age, long cycle) {}

    record Plan(List<Layer> completion, List<Resting> ambient, double completionTicks, double cycleTicks) {
        Plan {
            completion = List.copyOf(completion);
            ambient = List.copyOf(ambient);
        }

        Frame ambientAt(double age) {
            if (age < completionTicks || ambient.isEmpty()) return null;
            double elapsed = age - completionTicks;
            long cycle = (long)(elapsed / cycleTicks);
            double phase = elapsed % cycleTicks;
            for (Resting resting : ambient) {
                if (phase < resting.interval())
                    return phase < BURST_TICKS * resting.layer().reaction().duration()
                            ? new Frame(resting.layer(), phase, cycle) : null;
                phase -= resting.interval();
            }
            return null;
        }
    }

    /** Per-station cache avoids rebuilding particle layers on each rendered frame. */
    static final class Cache {
        private Map<ResourceLocation, Profile> previousProfiles;
        private List<EssenceDefinitions.ResolvedEffect> previousEffects;
        private String previousPotion;
        private ResourceLocation previousExtract;
        private int previousColor;
        private Plan plan;

        Plan forBrew(BrewingCauldron brew) {
            // Do not advertise an ingredient's undiscovered secondary essence during extraction.
            // Older single-ingredient batches already bottling potions still show all their effects.
            ResourceLocation extract = brew.extractionReady() ? brew.primaryEssence() : brew.bottledEssence();
            return forResult(brew.result().potion(), brew.resolvedEffects(), extract, brew.resultColor());
        }

        Plan forResult(String potion, List<EssenceDefinitions.ResolvedEffect> resolved, ResourceLocation extract, int color) {
            boolean essence = !resolved.isEmpty();
            var current = essence ? effectProfiles : profiles;
            if (plan == null || current != previousProfiles || !resolved.equals(previousEffects)
                    || !potion.equals(previousPotion) || color != previousColor || !Objects.equals(extract, previousExtract)) {
                plan = essence ? forEffects(resolved, extract, color, current) : single(findPotion(potion, color, current));
                previousProfiles = current;
                previousEffects = resolved;
                previousPotion = potion;
                previousColor = color;
                previousExtract = extract;
            }
            return plan;
        }
    }

    PotionReactions() {
        this(false);
    }

    PotionReactions(boolean effects) {
        super(new Gson(), effects ? "immersive_alchemy/effect_reactions" : "immersive_alchemy/potion_reactions");
        this.effects = effects;
    }

    static Profile forPotion(String potion, int color) {
        return findPotion(potion, color, profiles);
    }

    private static Profile findPotion(String potion, int color, Map<ResourceLocation, Profile> current) {
        ResourceLocation id = ResourceLocation.tryParse(potion);
        Profile profile = id == null ? null : current.get(id);
        return profile == null ? fallback(color) : profile;
    }

    private static Profile fallback(int color) {
        return new Profile(IngredientReactions.Reaction.empty(color, 10), null, 60);
    }

    static Plan single(Profile profile) {
        List<Layer> completion = List.of(new Layer(profile.completion(), 0));
        List<Resting> ambient = new ArrayList<>();
        addAmbient(ambient, profile, 0);
        return plan(completion, ambient);
    }

    static Plan forEffects(List<EssenceDefinitions.ResolvedEffect> effects, ResourceLocation extract, int color,
                           Map<ResourceLocation, Profile> current) {
        var ordered = effects.stream().filter(effect -> extract == null || extract.equals(effect.effect()))
                .sorted(Comparator.comparingInt(EssenceDefinitions.ResolvedEffect::points).reversed()
                        .thenComparing(effect -> effect.effect().toString())).toList();
        int total = ordered.stream().mapToInt(EssenceDefinitions.ResolvedEffect::points).sum();
        if (total <= 0) return single(fallback(color));
        List<Layer> completion = new ArrayList<>();
        List<Resting> ambient = new ArrayList<>();
        int unknown = 0;
        for (var effect : ordered) {
            Profile profile = current.get(effect.effect());
            if (profile == null) {
                unknown += effect.points();
                continue;
            }
            long salt = effect.effect().toString().hashCode() * 7919L;
            completion.add(new Layer(scale(profile.completion(), effect.points(), total), salt));
            addAmbient(ambient, profile, salt);
        }
        // Unconfigured effects share a small liquid-colored fizz, rather than adding
        // one entire fallback burst for every unknown effect in a modded mixture.
        if (unknown > 0) completion.add(new Layer(scale(fallback(color).completion(), unknown, total), 0));
        return plan(completion, ambient);
    }

    private static void addAmbient(List<Resting> ambient, Profile profile, long salt) {
        if (profile.ambient() != null) ambient.add(new Resting(new Layer(profile.ambient(), salt),
                Math.max(profile.interval(), BURST_TICKS * profile.ambient().duration())));
    }

    private static Plan plan(List<Layer> completion, List<Resting> ambient) {
        return new Plan(completion, ambient,
                completion.stream().mapToDouble(layer -> BURST_TICKS * layer.reaction().duration()).max().orElse(0),
                ambient.stream().mapToDouble(Resting::interval).sum());
    }

    // Divide the full-sized completion burst among the effects by saved point share.
    // Preserve a minimum of one particle for every explicitly enabled layer.
    private static IngredientReactions.Reaction scale(IngredientReactions.Reaction r, int points, int total) {
        if (points == total) return r;
        var fizz = r.fizz();
        var flames = r.flames();
        return new IngredientReactions.Reaction(scale(r.smoke(), points, total), scale(r.sparkles(), points, total),
                scale(r.fireworks(), points, total),
                new IngredientReactions.Fizz(fizz.color(), share(fizz.count(), points, total), fizz.size()),
                new IngredientReactions.Flames(flames.color(), share(flames.count(), points, total), flames.size(), flames.height()),
                r.surfaceSpread(), r.airHeight(), r.duration(), r.landingStyle());
    }

    private static IngredientReactions.Emitter scale(IngredientReactions.Emitter e, int points, int total) {
        return new IngredientReactions.Emitter(e.color(), share(e.surfaceCount(), points, total),
                share(e.airCount(), points, total), e.size());
    }

    private static int share(int count, int points, int total) {
        return count == 0 ? 0 : Math.max(1, count * points / total);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, Profile> loaded = new HashMap<>();
        resources.forEach((id, json) -> {
            try {
                loaded.put(id, parse(json.getAsJsonObject()));
            } catch (RuntimeException exception) {
                LOGGER.warn("Ignoring invalid {} reaction {}: {}", effects ? "status effect" : "potion", id, exception.getMessage());
            }
        });
        if (effects) effectProfiles = Map.copyOf(loaded);
        else profiles = Map.copyOf(loaded);
    }

    static Profile parse(JsonObject json) {
        IngredientReactions.Reaction empty = IngredientReactions.Reaction.empty(0xffffff, 0);
        IngredientReactions.Reaction completion = IngredientReactions.parseReaction(GsonHelper.getAsJsonObject(json, "completion"), empty);
        IngredientReactions.Reaction ambient = json.has("ambient")
                ? IngredientReactions.parseReaction(GsonHelper.getAsJsonObject(json, "ambient"), empty) : null;
        int interval = GsonHelper.getAsInt(json, "ambient_interval", 60);
        if (interval < 20 || interval > 240) throw new IllegalArgumentException("ambient_interval must be 20–240");
        return new Profile(completion, ambient, interval);
    }

}
