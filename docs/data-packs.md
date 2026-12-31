# Data packs

## Essence definitions

The server loads fixed profiles and effect rules from `data/immersive_alchemy/immersive_alchemy/essences/defaults.json`. The resolver accepts one to three ingredient profiles, including repetitions, and returns all effects sorted by registry ID with their combined points, zero-based amplifiers, and durations in ticks. Ingredients go directly into the cauldron for brewing and extraction. Unfinished element-based batches retain their original one-bottle collection process. A pre-update one-ingredient essence batch that has already filled its first potion can finish bottling the remaining potions. A one-ingredient essence batch awaiting its first fill produces three extracts from its saved essence profile. An older extract vial already filled when the cauldron emptied can still be corked. Existing potion IDs, saved potion effects, and journal entries retain compatibility. Older processed ingredient IDs resolve to their original ingredients. Placed mortars and their contents are removed when updating an existing world.

Data packs can add JSON files at `data/<namespace>/immersive_alchemy/essences/<file>.json`. For example:

```json
{
  "effects": {
    "minecraft:speed": { "category": "multi", "duration": 3600, "max_level": 2 }
  },
  "ingredients": {
    "minecraft:sugar": {
      "essences": [{ "effect": "minecraft:speed", "points": 4 }],
      "color": "#D8D8D5"
    }
  }
}
```

- `essences` is an ordered list of one or two distinct registered status-effect IDs, each with 1–5 integer points. The first entry is the primary essence, including when the points tie. A three-ingredient batch can reach 15 points per effect.
- `category` is `multi`, `single`, `instant` or `chaos` (reserved for Immersive Alchemy's Chaos effect). Timed durations are ticks at four points. Instant and Chaos rules use one tick. `max_level` uses displayed levels, capped at II for multi and Chaos, I for single, and III for instant. All referenced effects need an explicit rule.
- `color` is the ingredient pigment as six-digit hexadecimal RGB.

### Potion scaling

Duration percentages multiply the effect's standard duration. Fractional ticks round down to a minimum of one tick. Timed effects capped at level I use the single-level curve.

| Combined points | Multi-level timed | Single-level timed | Instant |
| --- | --- | --- | --- |
| 1 | I, 25% | I, 25% | I |
| 2 | I, 50% | I, 50% | I |
| 3 | I, 75% | I, 75% | I |
| 4 | I, 100% | I, 100% | I |
| 5 | I, 110% | I, 112% | I |
| 6 | II, 50% | I, 125% | II |
| 7 | II, 62% | I, 137% | II |
| 8 | II, 75% | I, 150% | II |
| 9 | II, 87% | I, 162% | II |
| 10 | II, 100% | I, 175% | III |
| 11 | II, 125% | I, 187% | III |
| 12 | II, 150% | I, 200% | III |
| 13 | II, 160% | I, 210% | III |
| 14 | II, 170% | I, 220% | III |
| 15 | II, 180% | I, 230% | III |

Chaos is level I at 1–5 points and level II at 6–15 points. Researched ingredient tooltips and grimoire pages show essence points in Roman numerals, such as Speed (IV). Extracts store the effect ID for purification.

Data packs using the former 1–2 point scale still load. Doubling the old ingredient values maps them to the equivalent thresholds on the new curves for standard effects. If an ingredient's recorded points changed, extract it again to refresh its grimoire entry.

### Ingredient compatibility

Exact item profiles win over tags. For a tag profile, use a selector such as `#c:foods/berry` in place of the item ID. Pack makers can define their own eligibility tags and profiles. The `#immersive_alchemy:essence_excluded` item tag suppresses tag matches, with deliberate exact profiles taking precedence. For conflicting rules, item selectors, or overlapping tags, higher-priority data packs win. Within a pack, the lexicographically later file ID wins, followed by the later tag ID within the same file. Duplicate definitions and overlapping tag matches are logged. Minecraft's normal resource replacement applies when two packs use the same file path.

The bundled `tag_compatibility.json` lets you brew with items that use the following common tags. The Forge build fills them from matching Forge tags and vanilla items. This includes modded items and vanilla ingredients such as sweet berries, cod, brown mushrooms, beetroot, carrots, cocoa beans, and sugar cane.

| Item tag | Essence per item |
| --- | --- |
| `#c:foods/berry` | Night Vision 2 |
| `#c:foods/raw_fish` | Water Breathing 2 |
| `#c:mushrooms` | Nausea 2 |
| `#c:feathers` | Slow Falling 2 |
| `#c:crops/beetroot` | Regeneration 1 |
| `#c:crops/carrot` | Night Vision 1 |
| `#c:crops/cocoa_bean` | Speed 1 |
| `#c:crops/sugar_cane` | Speed 1 |
| `#c:gems/quartz` | Haste 1 |
| `#c:ingots/copper` | Haste 1 |

Vanilla quartz and copper ingots keep their exact profiles of Haste 3 and Haste 2, respectively. Other modded herbs, crops and effects can be added through exact profiles or additional curated tag profiles. Modded effects must have a registered status-effect ID and an explicit effect rule. Use optional item-tag entries for compatibility with mods that may be absent.

The bundled `tag_compatibility_mods.json` gives selected items from Regions Unexplored, Oh The Biomes We've Gone, and Biomes O' Plenty fixed profiles. Its `#immersive_alchemy:compat/…` tags use optional entries such as `{"id":"regions_unexplored:salmonberry","required":false}`. Missing mods leave those tags empty. Other items can still qualify through the common tags above.

A reload validates JSON syntax, item IDs, registered effects, effect categories, point bounds and effect-rule coverage before publishing the new definitions. Invalid files fail the essence reload rather than silently dropping their profiles; malformed JSON and file-read errors identify the offending file and pack in the log. Existing resolved batches, bottled potions and grimoire records retain their saved effects. An unfinished batch whose consumed ingredients no longer resolve to its saved effects can still be stirred and bottled. Further ingredients are rejected until the batch is finished or discarded, without consuming the attempted ingredient. If a referenced effect is unavailable when materializing potion contents, it is omitted from the materialized contents while its batch snapshot remains available.

Hover over a finished essence brew in the cauldron to preview its bottle name. The effect with the most saved essence points names the potion. If the second effect has at least 60% as many points, both names appear. Ties use namespaced effect ID order. The bottle tooltip lists every effect. Purification updates the name from the remaining effects, and removing the last effect produces a mundane potion. Splash and lingering bottles use their own name templates. Anvil names take priority and survive processing. New grimoire entries use the same naming rule. Click the pencil to give the grimoire entry its own name.

## Legacy element formulas

Unfinished element-based batches use the legacy formulas. Current batches use [essence definitions](#essence-definitions). The legacy defaults live in `data/immersive_alchemy/immersive_alchemy/alchemy/defaults.json`. Data packs can override that file or add JSON files beneath the same directory in their own namespace. Reopen the cauldron after reloading data packs to update the station hotbar.

Each ingredient has one or more positive integer element quantities and a pigment color. The starter definitions contain Water, Fire, Earth, Air, Life, Death, Light, Shadow, Frost, Metal, Spirit, Arcane, and Chaos. Element names are data-driven and may be extended by data packs. The number beside each element in the grimoire is its strength in one ingredient. For example, one nether wart contributes Earth 1 and one glistering melon contributes Life 2. The player still adds one item at a time. Both ingredient contributions are added regardless of order. A formula matches when all its minimum element quantities have been reached. Higher priority wins among matching formulas, followed by the largest total required quantity. Ties are resolved deterministically by potion ID and color. Formulas specify the registered potion and its final liquid color.

For example, the existing healing combination requires one point of Earth and two points of Life. Item tags can define shared profiles for many items using a key such as "#c:fruits". Direct item definitions take precedence, followed by matching tag definitions in alphabetical order. Older packs may continue using the "attributes" property.

```json
{
  "ingredients": {
    "minecraft:nether_wart": { "elements": { "earth": 1 }, "color": "#A13B77" },
    "minecraft:glistering_melon_slice": { "elements": { "life": 2 }, "color": "#F0AC4B" }
  },
  "formulas": {
    "immersive_alchemy:healing": {
      "potion": "minecraft:healing",
      "requires": { "earth": 1, "life": 2 },
      "color": "#E64E73"
    }
  }
}
```

Legacy formula mixtures that do not match a formula produce a mundane potion. Existing legacy potion discoveries preserve their original successful combination and color. The starter definitions include alternate Earth ingredients, multi-element ingredients, and concentrated mixtures. Legacy element research is retained until the corresponding ingredient is researched again. New essence research stores effect IDs and strengths.

### Expanded elements

| Element | Effects |
| --- | --- |
| Shadow | Invisibility and blindness |
| Frost | Slowness and Frostbite, which keeps susceptible creatures frozen |
| Metal | Resistance and Toughness (+4 armor toughness) |
| Spirit | Spectral Sight, which outlines nearby mobs, and levitation |
| Arcane | Arcane Power (+50% direct and indirect magic damage) and stronger healing, strength, swiftness, regeneration, and leaping potions |
| Chaos | Randomly grants speed, strength, regeneration, slowness, weakness, or poison for 20 seconds when consumed |

Spectral Sight uses the vanilla glowing effect on nearby mobs within 12 blocks, which other players can also see. Frostbite respects vanilla freezing immunity. All of the new effects and potion results are registered by the mod and have resource-pack reaction profiles.
