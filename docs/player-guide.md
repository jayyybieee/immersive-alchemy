# Player guide

## Brewing

One ingredient produces three essence extracts. Two or three ingredients produce three potions that carry the effects of the whole mixture. Repeating an ingredient concentrates its essences. The station hotbar pulls supplies from your inventory, and the grimoire records what you discover as you brew.

1. Craft a Stirring Stick with a plank and two sticks placed diagonally, or find one in Tools & Utilities in creative mode.
2. Right-click a vanilla cauldron with flint and steel to light a flame beneath it. Open the close-up with an empty hand or stirring stick. Flint and steel can also be used from the station hotbar. Drag a water bucket over the cauldron and release to tip it. The water level rises as the stream lands, and the empty bucket pulls back. You can also fill the cauldron with three water bottles. Let the cauldron heat for about three seconds until boiling. Stirring only advances the brew while the water is boiling.
3. Use the station hotbar to choose a stirring stick, and one to three ingredients, such as sugar, blaze powder, or ghast tears. Click an item and then the cauldron, or drag its visible model into the cauldron. Ingredients fall from the location where they are released towards the selected spot on the liquid. Scroll or use the number keys to change the selected item. The stick stays installed even when the cauldron is empty.
4. Grab the stick with the left mouse button and move it through the liquid. A short click also picks up the stick until the next click, so you can stir without holding the button. Liquid resistance and ingredient contact subtly resist the submerged end while the grabbed handle stays aligned with the cursor. Both circular and back-and-forth strokes advance the brew. Sustained circular stirring deepens the vortex, while movement and contact produce sloshes and taps. Ingredients break apart or melt according to their reaction profile. Contact with the moving, held stirring stick breaks up solid ingredients, and subsequent strikes split the fragments further. Releasing the stick does not count as a strike. Moving ingredients and fragments leave colored pigment ribbons that stretch with the stirring current. Broken pieces shrink, sink, and release more pigment with small dissolution bubbles and particles. As mixing finishes, the ribbons gradually blend into the potion's final color. You can add another ingredient before the first fill, even after the mixture settles. Stir again after adding it. A puff of smoke and a brewing sound indicate when the potion is finished. Remaining fragments finish shrinking as the potion becomes ready to collect.
5. Once the brew is finished, drag a glass bottle from the station hotbar over the cauldron opening. When the bottle tips and its mouth glints, release to scoop the brew. A one-ingredient batch gives three extracts. A two- or three-ingredient batch gives three potions. Fill and cork each bottle individually. The first fill locks the batch.
6. While a potion vial is open, you can drag a matching extract from the station hotbar onto it. The removed essence rises from the vial and the liquid takes on the color of the remaining effects. Place the floating cork into the vial to collect it. The locked batch and any purified open vial persist when you leave or save the world.
7. Press Escape or right-click to leave at any point. The camera eases back to the player view. To retrieve an installed stirring stick, sneak and right-click the cauldron with an empty hand from outside the close-up. Sneak and right-click again without a stick to discard an unfinished mixture. Sneak and right-click with flint and steel to extinguish the flame.

During brewing the vanilla cauldron becomes a visually identical active cauldron with a block entity, allowing the mixture, flame, and stirring stick to be saved and rendered in-world. The flame fits beneath the cauldron's legs and provides light without replacing the supporting block. The flame stays lit between batches. Fresh water needs time to boil. Removing the stick and extinguishing the flame when no mixture is present restores the ordinary cauldron. The stirring stick retains the original item identifier for existing worlds. Art direction is a cozy cottage apothecary with darker occult details and iron tools.

## Ingredient research and potion recipes

The flask tab shows discovered potions, the sprig tab shows researched ingredients, and the ribbon tab shows bookmarked potions. Hover over a tab or entry to see its name. Click an entry on the left to read it on the right. An underline marks the selected entry. Click the arrows beside the Roman numerals to turn to the next or previous catalog page. Scroll over the catalog to change pages instantly. The paper tabs are inspired by the [Hands-On Delight recipe book](https://github.com/Pocky-l/handson-delight/blob/main/common/src/main/java/com/pockyl/handson_delight/client/RecipeBook.java).

Click the magnifying-glass clasp near the left edge of the grimoire or press Ctrl+F to open search. Type a potion name, ingredient, or effect to filter the catalog as you type. Press Enter to stop typing. Press Escape or click outside the field to fold it away. The filter stays active until you clear it with the ×. The stick, cork, and vial show a small glint when you can interact with them, and grimoire tabs brighten under the pointer.

Sealing an essence potion records its actual brewing ingredients, including repeated ingredients, effect levels and durations. Hover over the potion or ingredient illustrations for item tooltips. Brewing the same combination in a different order does not create a duplicate. Sealing a purified vial records a separate recipe with the remaining effects and the extract used. Recipe history travels with the bottled potion through splash and lingering conversions.

Click the ribbon in the upper-right corner of a potion recipe to add or remove its bookmark. Click the pencil beside the potion name and start typing in the title on the page. Press Enter to save or Escape to cancel. Clear the name and save to restore the default. Bookmarked recipes have a star in the catalog. Hover over an ingredient in the station hotbar to see its item tooltip. Below its name, you'll see the essences you've researched and their strengths, or `?` if you haven't researched the ingredient. Ingredient pages record researched essences.

Station ingredient tooltips use the standard Forge item tooltip hooks.

When you make a potion from a recipe you've named, the bottle takes that name. It keeps the name when dropped, picked up by another player, or processed at a cauldron. Grimoire edits apply to future bottles, and anvil names take priority.

To extract an essence, stir one raw ingredient in a full, heated cauldron. Fill and seal three glass bottles. An unresearched ingredient gives its primary essence, and the first sealed extract records the full profile in your grimoire. For a researched ingredient, click an effect icon above the hotbar before the first fill to choose the essence for all three bottles. Extract again after a definition change to refresh the journal entry.

Each open potion vial accepts one matching essence extract. Purification removes that effect from the vial and costs one extract. Removing the last effect leaves a mundane potion. A mismatched extract stays in your inventory.

To refine or convert a corked potion, hold it in your main hand and the modifier in your offhand, then right-click a cauldron with no open vial or fill in progress. The brewing stand uses ordinary vanilla recipes, fuel, timing, hopper access, and brewing events.

- Redstone extends each timed effect by 50%, rounded down to whole ticks.
- Glowstone raises eligible effects by one level up to their caps and halves the duration of timed effects it strengthens, to a minimum of one tick. Instant effects and effects already at their cap retain their duration.
- Gunpowder converts drinkable potions to splash. Dragon's breath converts splash potions to lingering and returns a glass bottle. Both conversions preserve the effects, durations, color, and processing history. Lingering clouds apply the normal quarter-duration rule to custom timed effects as well.

Each bottle permits one refinement after corking. A successful operation uses one modifier for one bottle. An ineffective operation leaves both items intact. The grimoire records successful refinements for potions with a recorded brewing origin.

Chaos rolls once per application for each target. It grants Speed, Strength, Regeneration, Slowness, Weakness, or Poison for 20 seconds. The six outcomes are equally likely after excluding effects already in the potion. If the potion contains all six, Chaos uses the full pool.

Run /grimoire reset in chat to erase your own potion discoveries and ingredient research. The next successful brew will trigger the discovery inscription again.
