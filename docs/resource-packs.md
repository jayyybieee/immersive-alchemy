# Resource packs

Resource packs can customize ingredient breakup, the color ingredients leave in the liquid, and the visual reactions during and after brewing.

## Ingredient reaction profiles

Every supported vanilla ingredient has a landing reaction category. The bundled categories are `fiery`, `frosty`, `luminous`, `crystalline`, `volatile`, `pungent`, `earthy`, `delicate`, and `aquatic`. Each category defines one shared burst. Ingredient breakup and pigment are set independently, so ice and snowballs share the frosty burst while ice melts and snowballs scatter into grains.

Define a category in a client resource pack at `assets/<namespace>/immersive_alchemy/ingredient_reaction_categories/<path>.json`. This example could be saved as `example:spore_cloud`.

```json
{
  "smoke": {
    "color": "#C46C94",
    "surface_count": 10,
    "air_count": 9,
    "size": 1.15
  },
  "sparkles": {
    "color": "#F3A6F5",
    "surface_count": 9,
    "air_count": 15,
    "size": 1.05
  },
  "fizz": {
    "color": "#E6B0D0",
    "count": 4,
    "size": 1
  },
  "surface_spread": 1,
  "air_height": 0.62,
  "duration": 1.15
}
```

Smoke, sparkles, and fireworks accept independent `surface_count` and `air_count` values. Fireworks are short, arcing sparks with pixel trails. Fizz takes one `count` for surface bubbles. Flames take one `count` and a `height` in blocks (0.15–1.2, default 0.65). All five emitters accept a hex RGB `color` and a `size` multiplier (0.1–3). The default size is 0.95 for fizz and 1 for the other emitters. In category files particle counts default to zero and can range from 0–64. `surface_spread` ranges from 0 for a localized effect to 1 for the whole bowl and defaults to 1. `air_height` ranges from 0.1–1.2 blocks above the liquid and defaults to 0.55. `duration` is a multiplier from 0.25–3 and defaults to 1.

The optional `landing_style` defaults to `default`. Use `quench` to make flames sputter into embers and steam, `frost` to add a melting surface ring and turn sparkles into snow, or `halo` to lift sparkles around a rising ring of light. Frost mist uses the surface smoke settings. Halo height uses `air_height`.

Assign an item in `assets/<item_namespace>/immersive_alchemy/ingredient_reactions/<item_path>.json`. The following assignment belongs at `assets/example/immersive_alchemy/ingredient_reactions/herb.json`.

```json
{
  "category": "example:spore_cloud",
  "dissolution": "soft",
  "liquid_color": "#A13B77"
}
```

The optional `liquid_color` overrides the saved ingredient pigment for the splash and the color that spreads through the liquid. The optional `dissolution` controls breakup, shrink rate, sinking, pigment spread, and ongoing particles. Available styles are `soft` (pulp), `granular` (fine grains), `organic` (irregular chunks, the default), `crystalline` (sparkling shards), `soluble` (a concentrated pigment swirl), and `magical` (embers and bubbles). These settings are cosmetic. The brewing system determines which items a player can add and what potion they produce.

Set an item tag default in `assets/<tag_namespace>/immersive_alchemy/ingredient_reaction_tags/<tag_path>.json` using the same assignment format. The bundled defaults map `#c:foods/berry` to luminous, `#c:foods/raw_fish` to aquatic, `#c:mushrooms` to pungent, and `#c:feathers` to delicate. Exact items take precedence. If several tags match, the higher-priority resource pack wins, then the lexicographically later tag ID within a pack. Ingredients with no match get a neutral splash and organic dissolution with their saved pigment.

Existing item profiles with inline emitter fields still load with their original landing defaults when `category` is absent. When a category is present, it supplies the entire landing burst. Invalid profiles are logged and ignored. Reload resource packs with F3+T after editing.

## Finished brew reactions

The finished cauldron and its bottles share a tint made by blending the registered effect colors in linear light. Each effect contributes in proportion to its essence points, including harmful effects. Bottles save those points so purification can blend the remaining effects even if a data pack later changes the ingredient profiles. Refinement and delivery conversion preserve the tint. Older bottles without saved points keep their existing color behavior.

Essence brews use client resource-pack profiles keyed by the registered status-effect ID, not by the potion ID or its name. Save a profile at `assets/<effect_namespace>/immersive_alchemy/effect_reactions/<effect_path>.json`. For example, vanilla Speed uses `assets/minecraft/immersive_alchemy/effect_reactions/speed.json` (not `swiftness.json`), and a modded effect `example:forest_ward` uses `assets/example/immersive_alchemy/effect_reactions/forest_ward.json`.

Each file has a required `completion` object and an optional `ambient` object. Both use the same emitter fields as ingredient reactions, with omitted layers disabled. For example:

```json
{
  "completion": {
    "sparkles": { "color": "#B8E89A", "surface_count": 16, "air_count": 8, "size": 0.8 },
    "duration": 1.15
  },
  "ambient": {
    "sparkles": { "color": "#B8E89A", "surface_count": 3, "air_count": 1, "size": 0.65 }
  },
  "ambient_interval": 60
}
```

All 38 bundled essence effects have completion and resting profiles. Single-effect batches play the full completion reaction. Mixed batches combine the completion layers of every effect, including harmful effects, with particle counts scaled by each effect's share of the saved essence points (minimum one particle for each enabled emitter count). Higher-point effects contribute more particles; colors, particle sizes and durations remain those of their profiles. After the longest completion burst finishes, effects with an ambient profile take turns in descending point order, breaking ties by namespaced effect ID. Each turn lasts at least its `ambient_interval` (20-240 ticks, default 60) and long enough for its burst to finish. This avoids repeatedly layering several full ambient bursts over the same cauldron.

Single-ingredient extract batches use the primary essence before the first fill and the locked selected essence thereafter. Secondary properties are not shown through extraction reactions before research. Unconfigured effects share a small completion fizz tinted to the finished liquid, proportional to their combined point share, with no ambient burst. Other configured effects continue to play normally. Normal resource-pack file replacement applies, invalid profiles are logged and ignored, and F3+T reloads the profiles for existing stations. These reactions only change visuals; they do not affect potion contents, research, balance, or persistence.

Unfinished legacy element-based batches continue using the existing potion-ID profiles at `assets/<potion_namespace>/immersive_alchemy/potion_reactions/<potion_path>.json`. No legacy resources need to be migrated.
