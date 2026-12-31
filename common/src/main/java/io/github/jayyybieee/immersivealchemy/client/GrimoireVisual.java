package io.github.jayyybieee.immersivealchemy.client;

import com.ibm.icu.text.RuleBasedNumberFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.jayyybieee.immersivealchemy.AlchemyDefinitions;
import io.github.jayyybieee.immersivealchemy.EssenceExtract;
import io.github.jayyybieee.immersivealchemy.GrimoireDiscoveries;
import io.github.jayyybieee.styxlib.api.PointerRay;
import net.minecraft.util.Mth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FastColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import net.minecraft.client.resources.model.BakedModel;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** A physical, player-local journal. Its pages and pointer share the same floating pose. */
final class GrimoireVisual {
    private static final float HALF_WIDTH = 0.36f, HALF_HEIGHT = 0.255f;
    private static final float PAGE_OUTER_EDGE = 0.337f, PAGE_INNER_EDGE = 0.006f;
    private static final float PAGE_Z = 0.042f;
    private static final float PAPER_Z = 0.040f;
    private static final float ICON_Z = PAGE_Z + 0.009f;
    private static final int CATALOG_COLUMNS = 3;
    private static final int CATALOG_SIZE = CATALOG_COLUMNS * 4;
    static final float WELL_HALF = 0.036f;
    private static final float CATALOG_ICON_SIZE = 0.063f;
    private static final float DETAIL_CENTER = 0.1715f;
    private static final float DETAIL_ICON_Y = 0.148f;
    private static final float DETAIL_ICON_HALF = 0.052f;
    private static final float DETAIL_TOP = DETAIL_ICON_Y + DETAIL_ICON_HALF;
    private static final float TITLE_Y = 0.082f;
    private static final float RECIPE_TITLE_X = DETAIL_CENTER + 0.017f;
    private static final float RECIPE_TITLE_WIDTH = 0.218f;
    private static final float NAME_STROKE = 0.45f;
    private static final float INGREDIENT_SLOT_HALF = 0.030f;
    private static final float INGREDIENT_ICON_SIZE = 0.055f;
    private static final float EFFECT_INGREDIENT_GAP = 0.005f;
    private static final float DIVIDER_HEIGHT = 0.002f;
    private static final float DIVIDER_GAP = 0.008f;
    static final float PAGE_CONTENT_HALF_HEIGHT = 0.20125f; // The four outer rows of the 64-pixel paper texture are the border.
    private static final float DETAIL_LIMIT = PAGE_CONTENT_HALF_HEIGHT - 0.006f;
    private static final float TAB_UNIT = 0.080f / 17;
    private static final float TAB_BASE = 0.23f;
    private static final float TAB_HALF = 8 * TAB_UNIT;
    private static final float TAB_HEIGHT = 14 * TAB_UNIT;
    private static final float TAB_DROP = 3 * TAB_UNIT;
    static final float CATALOG_FOOTER_Y = -0.186f;
    static final float PAGE_NUMBER_SCALE = 0.0023f;
    static final float FOOTER_HIT = -0.168f;
    private static final float CATALOG_ARROW_OFFSET = 0.060f;
    private static final float CATALOG_ARROW_HIT_HALF = 0.022f;
    private static final float PAGE_NUMBER_CAP_HEIGHT = 7;
    private static final float INK_SCALE = 0.0042f;
    private static final int LABEL_LINE_STEP = 10;
    private static final int INK = 0x211a19;
    private static final float SEARCH_LEFT = -0.341f;
    private static final float SEARCH_LATCH = SEARCH_LEFT + 0.062f;
    private static final float SEARCH_EXTENDED = SEARCH_LEFT + 0.75f * (PAGE_OUTER_EDGE - PAGE_INNER_EDGE);
    private static final float SEARCH_Y = 0.006f;
    static final float SEARCH_BOTTOM = SEARCH_Y - 0.023f, SEARCH_TOP = SEARCH_Y + 0.023f;
    private static final float SEARCH_Z = PAGE_Z + 0.007f;
    private static final float SEARCH_SCALE = 0.003f;
    private static final double SEARCH_SLIDE_SECONDS = 0.24;
    private static final int COVER_PURPLE = 0x402956, COVER_GOLD = 0xdab76f;
    private static final String[] SEARCH_ICON = {".##..", "#..#.", "#..#.", ".###.", "...##"};
    private static final String[] CLEAR_ICON = {"#...#", ".#.#.", "..#..", ".#.#.", "#...#"};
    private static final String[] RENAME_ICON = {
            "......##.", ".....####", "......##.", "...##....", "..####...",
            ".####....", ".#.#.....", "###......", "#...#####"
    };
    private static final float RENAME_HIT_HALF = 0.022f;
    private static final float BOOKMARK_X = 0.286f, BOOKMARK_Y = 0.165f, BOOKMARK_HIT_HALF = 0.022f;
    private static final String[] BOOKMARK_OUTLINE = {"#####", "#...#", "#...#", "#...#", "#.#.#", "##.##", "#...#"};
    private static final String[] BOOKMARK_FILLED = {"#####", "#####", "#####", "#####", "#####", "##.##", "#...#"};
    private static final int GOLD = 0xb48332;
    private static final int MAGIC_INK = 0xbe65ff;
    private static final RuleBasedNumberFormat ROMAN_LEVELS =
            new RuleBasedNumberFormat(Locale.ROOT, RuleBasedNumberFormat.NUMBERING_SYSTEM);
    private static final String[] QUILL = {
            ".........hh", "........hph", ".......hpdh", "......hppdh", ".....hppdd.",
            "....hppdd..", "...hppdd...", "..hppdd....", "..hpdd.....", ".hpd.......",
            "..g........", ".g.........", "g.........."
    };
    private static final int FADED_INK = 0x826b51;
    private static final ResourceLocation MOON = texture("grimoire_moon");
    private static final ResourceLocation COVER = texture("grimoire_cover");
    private static final ResourceLocation COVER_INSIDE = texture("grimoire_cover_inside");
    private static final ResourceLocation COVER_RIM = texture("grimoire_cover_rim");
    private static final ResourceLocation COVER_EDGE = texture("grimoire_cover_edge");
    private static final ResourceLocation PAPER = texture("grimoire_paper");
    private static final ResourceLocation PAPER_EDGE = texture("grimoire_paper_edge");
    private static final ResourceLocation WING_INNER = texture("grimoire_wing_inner");
    private static final ResourceLocation WING_OUTER = texture("grimoire_wing_outer");
    private static final ResourceLocation GLINT = texture("cauldron_glint");
    private static final ResourceLocation POOF = texture("grimoire_poof");
    private static final ResourceLocation ARROW = texture("grimoire_arrow");

    private static ResourceLocation texture(String name) {
        return new ResourceLocation("immersive_alchemy", "textures/misc/" + name + ".png");
    }

    private final long openedAt = System.nanoTime();
    private boolean playedOpeningRustle;
    private String search = "";
    private boolean searchOpen;
    private long searchSlideStarted = openedAt;
    private float searchSlideFrom;
    private float renderedSearchTip = SEARCH_LATCH;
    private boolean renderedSearchVisible;
    private List<GrimoireDiscoveries.Discovery> allDiscoveries = List.of();
    private List<GrimoireDiscoveries.IngredientDiscovery> allResearched = List.of();
    private List<GrimoireDiscoveries.Discovery> discoveries = List.of();
    private List<GrimoireDiscoveries.IngredientDiscovery> researched = List.of();
    private int ingredientPage;
    enum Tab {
        POTIONS("potions"), INGREDIENTS("ingredients"), BOOKMARKS("bookmarks");

        final ResourceLocation icon;
        final String labelKey;

        Tab(String name) {
            icon = texture("grimoire_tab_" + name);
            labelKey = "grimoire.immersive_alchemy.tab." + name;
        }
    }

    private Tab tab = Tab.POTIONS;
    private boolean initialIngredientSnapshot;
    private GrimoireDiscoveries.IngredientDiscovery writingIngredient;
    private long ingredientWritingStarted = Long.MIN_VALUE;
    private boolean initialSnapshot;



    void ingredients(List<GrimoireDiscoveries.IngredientDiscovery> entries) {
        var shown = selectedIngredient();
        String selected = shown == null ? "" : shown.item();
        if (initialIngredientSnapshot) {
            for (var entry : entries) {
                if (!allResearched.contains(entry)) {
                    search("");
                    selected = entry.item();
                    tab = Tab.INGREDIENTS;
                    turnStarted = Long.MIN_VALUE;
                    writingIngredient = entry;
                    ingredientWritingStarted = System.nanoTime();
                    break;
                }
            }
        }
        initialIngredientSnapshot = true;
        if (entries.isEmpty()) writingIngredient = null;
        allResearched = entries;
        researched = search.isBlank() ? entries : entries.stream().filter(this::matchesIngredient).toList();
        ingredientPage = Mth.clamp(ingredientPage, 0, Math.max(0, researched.size() - 1));
        for (int i = 0; i < researched.size(); i++) {
            if (researched.get(i).item().equals(selected)) ingredientPage = i;
        }
    }
    private int page;
    private List<GrimoireDiscoveries.Discovery> previousDiscoveries = List.of();
    private List<GrimoireDiscoveries.IngredientDiscovery> previousResearched = List.of();
    private int previousPage;
    private GrimoireDiscoveries.Discovery writingEntry;
    private long writingStarted = Long.MIN_VALUE;
    private long turnStarted = Long.MIN_VALUE;
    private boolean forwardTurn;
    private Vec3 renderedCenter;
    private Quaternionf renderedRotation;
    private float renderedOpen;

    void discoveries(List<GrimoireDiscoveries.Discovery> entries) {
        List<GrimoireDiscoveries.Discovery> updated = entries.stream().distinct().toList();
        GrimoireDiscoveries.Discovery old = selectedRecipe();
        String selected = old == null ? "" : old.key();
        if (initialSnapshot) {
            var knownKeys = new HashSet<String>();
            for (var known : allDiscoveries) knownKeys.add(known.key());
            for (var entry : updated) {
                String key = entry.key();
                if (!knownKeys.contains(key)) {
                    search("");
                    turnStarted = Long.MIN_VALUE;
                    tab = Tab.POTIONS;
                    writingEntry = entry;
                    writingStarted = System.nanoTime();
                    selected = key;
                    break;
                }
            }
        }
        if (updated.isEmpty()) {
            writingEntry = null;
            writingStarted = Long.MIN_VALUE;
            turnStarted = Long.MIN_VALUE;
        }
        initialSnapshot = true;
        allDiscoveries = updated;
        refreshRecipes(selected);
    }

    String search() { return search; }

    void search(String query) {
        if (query.equals(search)) return;
        search = query;
        researched = query.isBlank() ? allResearched : allResearched.stream().filter(this::matchesIngredient).toList();
        page = ingredientPage = 0;
        refreshRecipes("");
        turnStarted = Long.MIN_VALUE;
    }

    private void refreshRecipes(String selected) {
        discoveries = allDiscoveries.stream()
                .filter(entry -> tab != Tab.BOOKMARKS || entry.notes().bookmarked())
                .filter(entry -> search.isBlank() || matchesRecipe(entry))
                .toList();
        page = Mth.clamp(page, 0, Math.max(0, discoveries.size() - 1));
        if (selected.isEmpty()) return;
        for (int i = 0; i < discoveries.size(); i++) {
            if (discoveries.get(i).key().equals(selected)) {
                page = i;
                break;
            }
        }
    }

    private boolean matchesRecipe(GrimoireDiscoveries.Discovery entry) {
        StringBuilder text = new StringBuilder(entry.title().getString()).append(' ').append(entry.potion());
        for (String ingredient : entry.ingredients()) {
            text.append(' ').append(AlchemyDefinitions.item(ingredient).getHoverName().getString()).append(' ').append(ingredient);
        }
        for (var effect : entry.effects()) appendEffect(text, effect.id());
        return matchesSearch(text.toString(), search);
    }

    private boolean matchesIngredient(GrimoireDiscoveries.IngredientDiscovery entry) {
        StringBuilder text = new StringBuilder(entry.stack().getHoverName().getString()).append(' ').append(entry.item());
        for (var element : entry.elements()) {
            if (element.name().contains(":")) appendEffect(text, element.name());
            else text.append(' ').append(element.name());
        }
        return matchesSearch(text.toString(), search);
    }

    private static void appendEffect(StringBuilder text, String id) {
        text.append(' ').append(id);
        ResourceLocation effect = ResourceLocation.tryParse(id);
        if (effect != null) text.append(' ').append(EssenceExtract.name(effect).getString());
    }

    private static boolean matchesSearch(String text, String query) {
        String normalized = text.toLowerCase(Locale.ROOT);
        for (String word : query.strip().toLowerCase(Locale.ROOT).split("\\s+")) {
            if (!normalized.contains(word)) return false;
        }
        return true;
    }

    private static double secondsSince(long timestamp) {
        return (System.nanoTime() - timestamp) / 1e9;
    }

    private Vec3 center(StirringFocus focus, double time, float summon, float rise) {
        return Vec3.atCenterOf(focus.pos()).add(StationAxes.side(focus.cameraAngle()).scale(-1.10 + 0.16 * (1 - summon)))
                .add(focus.cameraSide().scale(0.07))
                .add(0, 0.45 - 0.19 * (1 - rise) + GrimoireMotion.hoverHeight(time) * Math.min(rise, 1), 0);
    }

    private Vec3 hit(PointerRay ray) {
        if (renderedCenter == null || renderedRotation == null || renderedOpen < 0.97f) return null;
        for (int side : new int[]{-1, 1}) {
            Quaternionf rotation = new Quaternionf(renderedRotation).rotateY((float)Math.toRadians(-side * GrimoireMotion.leafAngle(renderedOpen)));
            Vec3 root = renderedCenter.add(new Vec3(renderedRotation.transform(new Vector3f(side * GrimoireMotion.leafOffset(renderedOpen), 0, 0))));
            Vec3 normal = new Vec3(rotation.transform(new Vector3f(0, 0, 1)));
            if (side < 0 && renderedSearchVisible) {
                Vec3 clasp = ray.intersectPlane(root.add(normal.scale(SEARCH_Z)), normal).orElse(null);
                if (clasp != null) {
                    Vec3 local = new Vec3(new Quaternionf(rotation).conjugate().transform(clasp.subtract(root).toVector3f()));
                    if (searchClaspContains(local.x, local.y, renderedSearchTip)) return local;
                }
            }
            Vec3 point = ray.intersectPlane(root.add(normal.scale(PAGE_Z)), normal).orElse(null);
            if (point == null) continue;
            Vec3 local = new Vec3(rotation.conjugate().transform(point.subtract(root).toVector3f()));
            boolean hitsTab = side < 0 && tabAt(local) != null;
            if (Math.abs(local.x) <= HALF_WIDTH && local.y >= -HALF_HEIGHT && (local.y <= HALF_HEIGHT || hitsTab) && local.x * side >= 0)
                return local;
        }
        return null;
    }

    boolean pointsAtBook(PointerRay ray) { return hit(ray) != null; }

    enum SearchHit { NONE, LATCH, FIELD, CLEAR }

    SearchHit searchAt(PointerRay ray) {
        if (!searchAvailable()) return SearchHit.NONE;
        Vec3 point = hit(ray);
        if (!onSearchClasp(point)) return SearchHit.NONE;
        if (renderedSearchTip == SEARCH_LATCH) return SearchHit.LATCH;
        if (!search.isEmpty() && renderedSearchTip == SEARCH_EXTENDED && point.x >= SEARCH_EXTENDED - 0.032f)
            return SearchHit.CLEAR;
        return SearchHit.FIELD;
    }

    boolean searchAvailable() {
        return renderedSearchVisible && turnProgress() >= 1 && writingProgress() >= 1;
    }

    boolean searchOpen() { return searchOpen; }

    void setSearchOpen(boolean open) {
        if (searchOpen == open) return;
        searchSlideFrom = searchSlide();
        searchSlideStarted = System.nanoTime();
        searchOpen = open;
    }

    private float searchSlide() {
        float progress = BrewLiquid.smooth((float)(secondsSince(searchSlideStarted) / SEARCH_SLIDE_SECONDS));
        return progress >= 1 ? (searchOpen ? 1 : 0)
                : searchSlideFrom + ((searchOpen ? 1 : 0) - searchSlideFrom) * progress;
    }

    static float searchTip(float slide) {
        return slide >= 1 ? SEARCH_EXTENDED : SEARCH_LATCH + (SEARCH_EXTENDED - SEARCH_LATCH) * slide;
    }

    static boolean searchClaspContains(double x, double y, float tip) {
        double height = Math.abs(y - SEARCH_Y);
        float inset = height <= 0.009f ? 0 : height <= 0.016f ? 0.008f : 0.016f;
        return y >= SEARCH_BOTTOM && y <= SEARCH_TOP && x >= SEARCH_LEFT && x <= tip - inset;
    }

    private static boolean onSearchClasp(Vec3 point) {
        return point != null && point.z > (PAGE_Z + SEARCH_Z) / 2;
    }

    GrimoireDiscoveries.Discovery recipeAt(PointerRay ray) {
        return recipeAt(hit(ray));
    }

    private GrimoireDiscoveries.Discovery recipeAt(Vec3 point) {
        return point != null && point.x > 0 && tab != Tab.INGREDIENTS && writingProgress() >= 1
                && turnProgress() >= 1
                ? selectedRecipe() : null;
    }

    GrimoireDiscoveries.Discovery bookmarkAt(PointerRay ray) {
        Vec3 point = hit(ray);
        return bookmarkHit(point) ? recipeAt(point) : null;
    }

    GrimoireDiscoveries.Discovery renameAt(PointerRay ray) {
        Vec3 point = hit(ray);
        var recipe = recipeAt(point);
        return recipe != null && renameHit(point, recipeLayout(recipe)) ? recipe : null;
    }

    GrimoireDiscoveries.Discovery recipeForRename(String key) {
        var recipe = selectedRecipe();
        return tab != Tab.INGREDIENTS && recipe != null && recipe.key().equals(key) ? recipe : null;
    }

    void positionNameCursor(PointerRay ray, StirringFocus.RecipeNameEdit edit, boolean extendSelection) {
        Vec3 point = hit(ray);
        var recipe = recipeAt(point);
        if (recipe == null || !recipe.key().equals(edit.key)) return;
        Font font = Minecraft.getInstance().font;
        float y = (float)point.y - recipeLayout(recipe).offset();
        if (y < TITLE_Y - font.lineHeight * INK_SCALE || y > TITLE_Y + 0.005f
                || Math.abs(point.x - RECIPE_TITLE_X) > RECIPE_TITLE_WIDTH / 2) return;

        NameWindow window = nameWindow(font, edit);
        int width = Math.max(0, (int)((point.x - window.left()) / INK_SCALE));
        int index = window.first() + font.getSplitter().plainIndexAtWidth(window.text(), width, Style.EMPTY);
        edit.input.setCursorPos(index, extendSelection);
    }

    private static boolean renameHit(Vec3 point, RecipeLayout layout) {
        return point != null && Math.abs(point.x - layout.renameX()) <= RENAME_HIT_HALF
                && Math.abs(point.y - layout.offset() - layout.renameY()) <= RENAME_HIT_HALF;
    }

    private static boolean bookmarkHit(Vec3 point) {
        return point != null && Math.abs(point.x - BOOKMARK_X) <= BOOKMARK_HIT_HALF
                && Math.abs(point.y - BOOKMARK_Y) <= BOOKMARK_HIT_HALF;
    }

    GrimoireDiscoveries.Discovery selectedRecipe() { return discoveries.isEmpty() ? null : discoveries.get(page); }
    GrimoireDiscoveries.IngredientDiscovery selectedIngredient() {
        return researched.isEmpty() ? null : researched.get(ingredientPage);
    }

    ItemStack recipeStackAt(PointerRay ray) {
        Vec3 point = hit(ray);
        var recipe = recipeAt(point);
        if (recipe == null) return ItemStack.EMPTY;
        RecipeLayout layout = recipeLayout(recipe);
        double y = point.y - layout.offset();
        if (Math.abs(point.x - DETAIL_CENTER) <= DETAIL_ICON_HALF && Math.abs(y - DETAIL_ICON_Y) <= DETAIL_ICON_HALF)
            return recipe.stack();
        for (int i = 0; i < recipe.ingredients().size(); i++) {
            if (Math.abs(point.x - ingredientX(i, recipe.ingredients().size())) <= INGREDIENT_SLOT_HALF
                    && Math.abs(y - ingredientY(i, layout.ingredientTop())) <= INGREDIENT_SLOT_HALF)
                return AlchemyDefinitions.item(recipe.ingredients().get(i));
        }
        return ItemStack.EMPTY;
    }

    Component catalogTooltip(PointerRay ray) {
        Vec3 point = hit(ray);
        if (point == null || point.x >= 0) return null;
        Tab option = tabAt(point);
        if (option != null) return Component.translatable(option.labelKey);
        if (!canBrowse()) return null;
        int index = catalogEntryAt(point);
        if (index < 0) return null;
        return tab == Tab.INGREDIENTS ? researched.get(index).stack().getHoverName() : discoveries.get(index).title();
    }

    boolean click(PointerRay ray) {
        Vec3 hit = hit(ray);
        if (hit == null) return false;
        clickPage(hit);
        return true;
    }

    void clickPage(Vec3 hit) {
        Tab clicked = tabAt(hit);
        if (clicked != null) {
            selectTab(clicked);
            return;
        }
        if (hit.x >= 0 || !canBrowse()) return;
        if (hit.y < FOOTER_HIT) {
            if (hit.y < 2 * CATALOG_FOOTER_Y - FOOTER_HIT) return;
            if (Math.abs(hit.x + DETAIL_CENTER + CATALOG_ARROW_OFFSET) <= CATALOG_ARROW_HIT_HALF) selectCatalog(-1, true);
            else if (Math.abs(hit.x + DETAIL_CENTER - CATALOG_ARROW_OFFSET) <= CATALOG_ARROW_HIT_HALF) selectCatalog(1, true);
            return;
        }

        int index = catalogEntryAt(hit);
        if (index >= 0) select(index);
    }

    private int catalogEntryAt(Vec3 point) {
        int start = selectedIndex() / CATALOG_SIZE * CATALOG_SIZE;
        for (int i = 0; i < Math.min(CATALOG_SIZE, catalogSize() - start); i++) {
            if (catalogHit(point, i)) return start + i;
        }
        return -1;
    }

    private static boolean catalogHit(Vec3 point, int cell) {
        return point != null && Math.abs(point.x - catalogX(cell)) <= WELL_HALF
                && Math.abs(point.y - catalogY(cell)) <= WELL_HALF;
    }

    void selectTab(Tab clicked) {
        if (clicked == tab || writingProgress() < 1) return;
        var selected = selectedRecipe();
        tab = clicked;
        refreshRecipes(selected == null ? "" : selected.key());
        turnStarted = Long.MIN_VALUE;
    }

    boolean scroll(PointerRay ray, double amount) {
        Vec3 hit = hit(ray);
        if (hit == null) return false;
        if (hit.x < 0 && !onSearchClasp(hit)) selectCatalog(amount > 0 ? -1 : 1, false);
        return true;
    }

    private boolean canBrowse() {
        return turnProgress() >= 1 && (tab == Tab.INGREDIENTS || writingProgress() >= 1);
    }

    private int selectedIndex() { return tab == Tab.INGREDIENTS ? ingredientPage : page; }

    private int catalogSize() { return tab == Tab.INGREDIENTS ? researched.size() : discoveries.size(); }

    void selectCatalog(int direction, boolean animate) {
        if (!canBrowse()) return;
        int next = (selectedIndex() / CATALOG_SIZE + direction) * CATALOG_SIZE;
        if (next < 0 || next >= catalogSize()) return;
        if (animate) {
            previousDiscoveries = discoveries;
            previousResearched = researched;
            previousPage = selectedIndex();
            forwardTurn = direction > 0;
            turnStarted = System.nanoTime();
            if (renderedCenter != null) {
                var level = Minecraft.getInstance().level;
                if (level != null) level.playLocalSound(renderedCenter.x, renderedCenter.y, renderedCenter.z,
                        SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.48f, forwardTurn ? 1.06f : 0.97f, false);
            }
        }
        select(next);
    }

    private void select(int index) {
        if (tab == Tab.INGREDIENTS) ingredientPage = index;
        else page = index;
    }

    float turnProgress() {
        return turnStarted == Long.MIN_VALUE ? 1 :
                Mth.clamp((float)(secondsSince(turnStarted) / GrimoireMotion.TURN_SECONDS), 0, 1);
    }

    static float catalogX(int i) { return -DETAIL_CENTER + (i % CATALOG_COLUMNS - 1) * 0.084f; }
    static float catalogY(int i) {
        return switch (i / CATALOG_COLUMNS) {
            case 0 -> 0.151f;
            case 1 -> 0.073f;
            case 2 -> -0.058f;
            default -> -0.131f;
        };
    }

    void render(StirringFocus focus, Vec3 camera, PoseStack pose, MultiBufferSource buffers, int light, double time) {
        float age = (float)secondsSince(openedAt);
        float open = GrimoireMotion.opening(age);
        float summon = BrewLiquid.smooth(GrimoireMotion.stage(age, 0, 0.42f));
        float rise = GrimoireMotion.summonRise(age);
        float pageLift = GrimoireMotion.openingPageLift(age);
        renderedOpen = open;
        renderedCenter = center(focus, time, summon, rise);
        renderedRotation = GrimoireMotion.stationFacing(focus.cameraSide(), renderedCenter, camera)
                .rotateY((float)Math.toRadians(30 * (1 - summon) + 40 * (1 - open)))
                .rotateZ((float)Math.toRadians(-10 * (1 - summon) + 16 * (rise - summon)));
        if (!playedOpeningRustle && age >= GrimoireMotion.OPEN_RUSTLE_AT && age < GrimoireMotion.OPEN_END) {
            playedOpeningRustle = true;
            var level = Minecraft.getInstance().level;
            if (level != null) level.playLocalSound(renderedCenter.x, renderedCenter.y, renderedCenter.z,
                    SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.33f, 0.90f, false);
        }
        light = LightTexture.pack(Math.max(13, LightTexture.block(light)), LightTexture.sky(light));

        pose.pushPose();
        Vec3 relative = renderedCenter.subtract(camera);
        pose.translate(relative.x, relative.y, relative.z);
        pose.mulPose(renderedRotation);

        TextureAtlasSprite cloth = BrewLiquid.sprite("block/purple_wool");
        TextureAtlasSprite flat = BrewLiquid.sprite("block/white_concrete");
        // A bound spine, backed by a pair of individually hinged leather boards.
        box(buffers, pose, cloth, light, 0x342442, -0.036f, -0.258f, -0.062f, 0.036f, 0.258f, 0.025f);
        box(buffers, pose, cloth, light, 0x49315c, -0.025f, -0.251f, -0.074f, 0.025f, 0.251f, -0.061f);
        for (float y : new float[]{-0.181f, 0, 0.181f}) {
            box(buffers, pose, flat, light, 0x98704a, -0.037f, y - 0.008f, -0.078f,
                    0.037f, y + 0.008f, -0.056f);
        }
        for (int side : new int[]{-1, 1}) {
            pose.pushPose();
            leafPose(pose, side, open);
            leafGeometry(pose, buffers, light, side);
            pose.popPose();
        }

        // An articulated pair of thin membranes, with a separate joint at each wingtip.
        var wings = GrimoireMotion.openingWingStroke(age, GrimoireMotion.wingStroke(GrimoireMotion.wingCycle(time)));
        for (int side : new int[]{-1, 1}) {
            pose.pushPose();
            leafPose(pose, side, open);
            wing(pose, buffers, light, side, wings);
            if (age < 1.08f) openingGlints(pose, buffers, side, age);
            pose.popPose();
        }

        float progress = turnProgress();
        boolean turning = progress < 1;
        boolean sheetVisible = turning && open > 0.96f;
        float angle = GrimoireMotion.sheetAngle(progress, forwardTurn);
        float writing = writingProgress();
        boolean inscribing = tab != Tab.INGREDIENTS && writingEntry != null && writing < 1 && writingEntry.equals(selectedRecipe());
        renderedSearchVisible = open >= 0.97f && !inscribing;
        float slide = searchSlide();
        renderedSearchTip = searchTip(slide);

        // Ink, item models and cursor picking use the same leaf transforms as the boards.
        pose.pushPose();
        leafPose(pose, -1, open);
        Vec3 pointer = open >= 0.97f && !turning && focus.bookHoverAllowed() ? hit(focus.grimoirePointer()) : null;
        tabs(pose, buffers, light, pointer);
        if (renderedSearchVisible)
            searchClasp(pose, buffers, light, slide, searchAvailable() && onSearchClasp(pointer), focus.searchCursor());
        if (sheetVisible) scaleStackArtwork(pose, GrimoireMotion.stackArtworkDepth(angle, true));
        pageCatalog(pose, buffers, light, turning && forwardTurn, inscribing ? writing : 1, pointer);
        pose.popPose();
        pose.pushPose();
        leafPose(pose, 1, open);
        if (sheetVisible) scaleStackArtwork(pose, GrimoireMotion.stackArtworkDepth(angle, false));
        pageDetail(pose, buffers, light, turning && !forwardTurn, inscribing ? writing : 1, pointer, focus.recipeNameEdit());
        pose.popPose();

        if (sheetVisible) {
            pose.pushPose();
            double rest = Math.toRadians(GrimoireMotion.OPEN_ANGLE);
            double radians = Math.toRadians(angle);
            // Match the paper stacks at both ends, with enough clearance for the moving sheet.
            double hingeX = GrimoireMotion.leafOffset(1) - PAPER_Z * Math.sin(rest);
            pose.translate(hingeX * Math.cos(radians) / Math.cos(rest), 0, PAPER_Z * Math.cos(rest) + 0.004f);
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            float curl = GrimoireMotion.sheetCurl(progress, forwardTurn);
            Vector3f cameraInSheet = new Matrix4f(pose.last().pose()).invert().transformPosition(new Vector3f()).normalize();
            boolean frontVisible = cameraInSheet.z > 0;
            loosePage(pose, buffers, light, 0, curl, 0.86f, frontVisible ? 1 : -1);
            // As the sheet turns edge-on, its illustrations should narrow with the paper.
            float facing = Math.abs(cameraInSheet.z);
            if (facing > 0.06f) {
                if (!frontVisible) pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.scale(1, 1, BrewLiquid.smooth(facing / 0.30f));
                pose.translate(0, 0, -PAGE_Z);
                if (frontVisible) pageDetail(pose, buffers, light, forwardTurn, 1, null, null);
                else pageCatalog(pose, buffers, light, !forwardTurn, 1, null);
            }
            pose.popPose();
            turnGlints(pose, buffers, progress, radians, forwardTurn);
        } else if (pageLift > 0) {
            pose.pushPose();
            leafPose(pose, 1, open);
            pose.mulPose(Axis.YP.rotationDegrees(-16 * pageLift));
            loosePage(pose, buffers, light, PAGE_Z + 0.003f, pageLift * 0.023f, 0.48f, 1);
            pose.popPose();
        }

        if (writingEntry != null && writing == 1 && secondsSince(writingStarted) < GrimoireMotion.WRITING_DELAY + GrimoireMotion.WRITING_SECONDS + 0.48) {
            float celebration = (float)((secondsSince(writingStarted) - GrimoireMotion.WRITING_DELAY - GrimoireMotion.WRITING_SECONDS) / 0.48);
            inscriptionGlints(pose, buffers, celebration);
        }
        pose.popPose();
    }

    private void searchClasp(PoseStack pose, MultiBufferSource buffers, int light, float slide, boolean hovered, int cursor) {
        float tip = renderedSearchTip;
        boolean focused = cursor >= 0;
        claspFace(pose, buffers, light, tip, 0, SEARCH_Z, 0x251936);
        claspFace(pose, buffers, light, tip, 0.003f, SEARCH_Z + 0.001f, hovered || focused ? 0xffd68b : COVER_GOLD);
        int face = FastColor.ARGB32.lerp(slide, COVER_PURPLE, 0xecdbb9);
        claspFace(pose, buffers, light, tip, 0.006f, SEARCH_Z + 0.002f, face);
        if (slide < 0.6f) {
            int glass = hovered || !search.isBlank() ? 0xffd68b : COVER_GOLD;
            pixelMotif(pose, buffers, light, SEARCH_ICON, SEARCH_LEFT + 0.027f, SEARCH_Y, 0.005f,
                    FastColor.ARGB32.lerp(slide / 0.6f, glass, face), SEARCH_Z + 0.004f);
        }
        if (slide <= 0.6f) return;

        float reveal = (slide - 0.6f) / (1 - 0.6f);
        boolean hasQuery = !search.isEmpty();
        if (hasQuery) {
            pixelMotif(pose, buffers, light, CLEAR_ICON,
                    tip - 0.024f, SEARCH_Y, 0.0031f, FastColor.ARGB32.lerp(reveal, face, FADED_INK), SEARCH_Z + 0.004f);
        }

        float left = SEARCH_LEFT + 0.013f;
        int width = (int)((tip - (hasQuery ? 0.036f : 0.022f) - left) / SEARCH_SCALE);
        if (width <= 1) return;
        Font font = Minecraft.getInstance().font;
        float baseline = SEARCH_Y + 0.012f;
        int first = 0;
        if (focused) {
            cursor = Math.min(cursor, search.length());
            String before = search.substring(0, cursor);
            first = before.length() - font.plainSubstrByWidth(before, width - 1, true).length();
        }
        String value = search.isEmpty() ? Component.translatable("grimoire.immersive_alchemy.search").getString()
                : search.substring(first);
        String shown = font.plainSubstrByWidth(value, width);
        if (focused && (System.nanoTime() / 500_000_000L) % 2 == 0) {
            float caret = left + font.width(search.substring(first, cursor)) * SEARCH_SCALE;
            inkRect(pose, buffers, light, caret, SEARCH_Y - 0.011f, caret + 0.002f,
                    SEARCH_Y + 0.012f, SEARCH_Z + 0.004f, FastColor.ARGB32.lerp(reveal, face, INK));
        }
        pose.pushPose();
        pose.translate(left, baseline, SEARCH_Z + 0.005f);
        pose.scale(SEARCH_SCALE, -SEARCH_SCALE, SEARCH_SCALE);
        font.drawInBatch(shown, 0, 0, FastColor.ARGB32.lerp(reveal, face, hasQuery ? INK : FADED_INK), false,
                pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
        pose.popPose();
    }

    private static void claspFace(PoseStack pose, MultiBufferSource buffers, int light,
                                  float tip, float inset, float z, int color) {
        float left = SEARCH_LEFT + inset;
        float right = tip - inset;
        inkRect(pose, buffers, light, left, SEARCH_BOTTOM + inset, right - 0.016f, SEARCH_TOP - inset, z, color);
        inkRect(pose, buffers, light, right - 0.016f, SEARCH_Y - 0.016f, right - 0.008f, SEARCH_Y + 0.016f, z, color);
        inkRect(pose, buffers, light, right - 0.008f, SEARCH_Y - 0.009f, right, SEARCH_Y + 0.009f, z, color);
    }

    private static void leafPose(PoseStack pose, int side, float open) {
        pose.translate(side * GrimoireMotion.leafOffset(open), 0, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-side * GrimoireMotion.leafAngle(open)));
    }

    private static void scaleStackArtwork(PoseStack pose, float depth) {
        // Keep the covered stack's ink and item models under the turning sheet.
        pose.translate(0, 0, PAPER_Z * (1 - depth));
        pose.scale(1, 1, depth);
    }

    private static void leafGeometry(PoseStack pose, MultiBufferSource buffers, int light,
                                     int side) {
        float coverLeft = side < 0 ? -0.36f : 0;
        float coverRight = side < 0 ? 0 : 0.36f;
        float left = side < 0 ? -PAGE_OUTER_EDGE : PAGE_INNER_EDGE;
        float right = side < 0 ? -PAGE_INNER_EDGE : PAGE_OUTER_EDGE;
        // Paint the brass corners onto the leather boards and their edges.
        float outside = side * HALF_WIDTH;
        face(pose, buffers, COVER_INSIDE, light, outside, -HALF_HEIGHT, 0, HALF_HEIGHT, -0.030f, 1);
        face(pose, buffers, COVER, light, coverRight, -HALF_HEIGHT, coverLeft, HALF_HEIGHT, -0.050f, -1);
        for (int end : new int[]{-1, 1}) {
            pose.pushPose();
            pose.translate(0, end * HALF_HEIGHT, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-end * 90));
            face(pose, buffers, COVER_RIM, light, outside, end * 0.030f, 0, end * 0.050f, 0, 1);
            pose.popPose();
        }
        pose.pushPose();
        pose.translate(outside, 0, 0);
        pose.mulPose(Axis.YP.rotationDegrees(side * 90));
        face(pose, buffers, COVER_EDGE, light, side * 0.030f, -HALF_HEIGHT, side * 0.050f, HALF_HEIGHT, 0, 1);
        pose.popPose();

        // One painted page stack, with the individual sheets and worn edges drawn into the texture.
        for (int end : new int[]{-1, 1}) {
            pose.pushPose();
            pose.translate(0, end * 0.23f, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-end * 90));
            face(pose, buffers, PAPER_EDGE, light, left, end * 0.030f, right, -end * 0.040f, 0, 1);
            pose.popPose();
        }
        for (int edge : new int[]{-1, 1}) {
            pose.pushPose();
            pose.translate(edge < 0 ? left : right, 0, 0);
            pose.mulPose(Axis.YP.rotationDegrees(edge * 90));
            pose.mulPose(Axis.ZP.rotationDegrees(edge * 90));
            face(pose, buffers, PAPER_EDGE, light, -0.23f, -0.030f, 0.23f, 0.040f, 0, 1);
            pose.popPose();
        }
        face(pose, buffers, PAPER, light, left, -0.23f, right, 0.23f, PAPER_Z, 1);
        // Three narrow bands shade the gutter on both pages. The printed content stays outside them.
        for (int i = 0; i < 3; i++) {
            float start = side * (0.006f + 0.008f * i), end = side * (0.014f + 0.008f * i);
            int color = switch (i) { case 0 -> 0xb09a79; case 1 -> 0xc9b593; default -> 0xe1cfaa; };
            inkRect(pose, buffers, light, Math.min(start, end), -0.23f,
                    Math.max(start, end), 0.23f, PAGE_Z - 0.001f, color);
        }
    }

    private float writingProgress() {
        return writingStarted == Long.MIN_VALUE ? 1 : GrimoireMotion.writing(secondsSince(writingStarted));
    }

    private void pageCatalog(PoseStack pose, MultiBufferSource buffers, int light,
                             boolean previous, float writing, Vec3 pointer) {
        if (!canBrowse()) pointer = null;
        if (tab == Tab.INGREDIENTS) {
            ingredientCatalog(pose, buffers, light, previous ? previousResearched : researched,
                    previous ? previousPage : ingredientPage, pointer);
        } else {
            catalog(pose, buffers, light, previous ? previousDiscoveries : discoveries,
                    previous ? previousPage : page, writing, pointer);
        }
    }

    private void pageDetail(PoseStack pose, MultiBufferSource buffers, int light,
                            boolean previous, float writing, Vec3 pointer, StirringFocus.RecipeNameEdit edit) {
        if (tab == Tab.INGREDIENTS) {
            var ingredient = previous ? previousResearched.get(previousPage) : selectedIngredient();
            if (ingredient == null) moon(pose, buffers, light);
            else ingredientDetail(pose, buffers, light, ingredient, ingredientWriting(ingredient));
        } else {
            var recipe = previous ? previousDiscoveries.get(previousPage) : selectedRecipe();
            if (recipe == null) moon(pose, buffers, light);
            else if (writing < 1) writeDetail(pose, buffers, light, recipe, writing);
            else detail(pose, buffers, light, recipe, pointer, edit);
        }
    }

    private void catalog(PoseStack pose, MultiBufferSource buffers, int light,
                                List<GrimoireDiscoveries.Discovery> entries, int selected, float progress, Vec3 pointer) {
        if (entries.isEmpty()) {
            String message = !search.isBlank() ? "grimoire.immersive_alchemy.no_matches"
                    : tab == Tab.BOOKMARKS ? "grimoire.immersive_alchemy.empty_bookmarks" : "grimoire.immersive_alchemy.empty";
            centeredLabel(pose, buffers, light, Component.translatable(message),
                    -DETAIL_CENTER, 0.126f, FADED_INK, INK_SCALE, 0.25f);
            return;
        }
        float reveal = GrimoireMotion.stage(progress, GrimoireMotion.INGREDIENTS_END, 1);
        if (reveal == 0 && entries.size() == 1) return;
        int start = selected / CATALOG_SIZE * CATALOG_SIZE;
        int count = Math.min(CATALOG_SIZE, entries.size() - start);
        for (int i = 0; i < count; i++) {
            var entry = entries.get(start + i);
            boolean active = start + i == selected;
            float stampProgress = active ? reveal : 1;
            catalogStamp(pose, buffers, light, entry.stack(), i, active, catalogHit(pointer, i), stampProgress);
            if (entry.notes().bookmarked() && stampProgress >= 1)
                pixelMotif(pose, buffers, light, BOOKMARK_FILLED, catalogX(i) + 0.028f,
                        catalogY(i) + 0.022f, 0.002f, GOLD, ICON_Z + 0.008f);
        }
        if (reveal == 0) return;
        catalogFooter(pose, buffers, light, start, entries.size());
    }

    private static void catalogFooter(PoseStack pose, MultiBufferSource buffers, int light, int start, int count) {
        int currentPage = start / CATALOG_SIZE + 1;
        int pages = (count + CATALOG_SIZE - 1) / CATALOG_SIZE;
        String number = catalogPageNumber(currentPage, pages);
        Font font = Minecraft.getInstance().font;
        float scale = Math.min(PAGE_NUMBER_SCALE, 0.075f / (font.width(number) + 1));
        float halfHeight = PAGE_NUMBER_CAP_HEIGHT * scale / 2;
        centeredLabel(pose, buffers, light, Component.literal(number), -DETAIL_CENTER,
                CATALOG_FOOTER_Y + halfHeight, INK, scale, 0.078f);
        if (start > 0) navigationGlyph(pose, buffers, light, false, -DETAIL_CENTER - CATALOG_ARROW_OFFSET, halfHeight);
        if (start + CATALOG_SIZE < count)
            navigationGlyph(pose, buffers, light, true, -DETAIL_CENTER + CATALOG_ARROW_OFFSET, halfHeight);
    }

    static String catalogPageNumber(int currentPage, int pages) {
        String current = ROMAN_LEVELS.format(currentPage, "%roman-upper");
        return pages == 1 ? current : current + "/" + ROMAN_LEVELS.format(pages, "%roman-upper");
    }

    static Component essenceLabel(Component name, int points) {
        return Component.translatable("tooltip.immersive_alchemy.essence_points", name,
                ROMAN_LEVELS.format(points, "%roman-upper"));
    }

    private static float tabX(Tab option) { return catalogX(0) - WELL_HALF + TAB_HALF + option.ordinal() * 18 * TAB_UNIT; }

    private Tab tabAt(Vec3 point) {
        if (point == null || point.x >= 0 || point.y < TAB_BASE - TAB_UNIT) return null;
        for (Tab option : Tab.values()) {
            boolean active = option == tab;
            float top = TAB_BASE + TAB_HEIGHT - (active ? 0 : TAB_DROP);
            if (Math.abs(point.x - tabX(option)) <= TAB_HALF
                    && point.y >= TAB_BASE - (active ? TAB_UNIT : 0) && point.y <= top) return option;
        }
        return null;
    }

    private void tabs(PoseStack pose, MultiBufferSource buffers, int light, Vec3 pointer) {
        // Hands-On Delight's paper tabs use a 16 x 14 unit shape, lower inactive tabs, and a continuous active page edge.
        Tab hoveredTab = tabAt(pointer);
        for (Tab option : Tab.values()) {
            boolean active = option == tab;
            boolean hovered = option == hoveredTab;
            float x = tabX(option), left = x - TAB_HALF, right = x + TAB_HALF;
            float top = TAB_BASE + TAB_HEIGHT - (active ? 0 : TAB_DROP);
            float bottom = TAB_BASE - (active ? TAB_UNIT : 0);
            float z = PAGE_Z + (active ? 0.001f : -0.001f);
            int tint = active ? 0xffffff : hovered ? 0xffedcf : 0xd6c9ac;
            VertexConsumer paper = buffers.getBuffer(RenderType.entityCutoutNoCull(PAPER));
            PoseStack.Pose matrix = pose.last();
            tabPaperRect(paper, matrix, light, tint, left, bottom, right, top, z, left, top);
            // The source book shades the paper itself along its top and two sides, leaving the foot unlined.
            int edge = hovered ? 0xb18358 : active ? 0x9a8d7d : 0x887658;
            tabPaperRect(paper, matrix, light, edge, left + TAB_UNIT, top - TAB_UNIT, right - TAB_UNIT, top,
                    z + 0.001f, left, top);
            tabPaperRect(paper, matrix, light, edge, left, TAB_BASE, left + TAB_UNIT, top - TAB_UNIT,
                    z + 0.001f, left, top);
            tabPaperRect(paper, matrix, light, edge, right - TAB_UNIT, TAB_BASE, right, top - TAB_UNIT,
                    z + 0.001f, left, top);
            float y = (top + bottom) / 2;
            float pixel = TAB_UNIT * (hovered ? 1.0f : 0.94f);
            int iconTint = hovered || active ? 0xffffff : 0xcfbfae;
            VertexConsumer icon = buffers.getBuffer(RenderType.entityCutoutNoCull(option.icon));
            quad(icon, pose, light, iconTint, 255, x - 5.5f * pixel, x + 5.5f * pixel,
                    y - 4.5f * pixel, y + 4.5f * pixel, ICON_Z, ICON_Z, 0, 1, 0, 1);
        }
    }
    private static void tabPaperRect(VertexConsumer paper, PoseStack.Pose matrix, int light, int tint,
                                     float left, float bottom, float right, float top, float z,
                                     float tabLeft, float tabTop) {
        float u0 = (8 + (left - tabLeft) / TAB_UNIT) / 48;
        float u1 = (8 + (right - tabLeft) / TAB_UNIT) / 48;
        float v0 = (8 + (tabTop - top) / TAB_UNIT) / 64;
        float v1 = (8 + (tabTop - bottom) / TAB_UNIT) / 64;
        vertex(paper, matrix, light, tint, 255, left, bottom, z, u0, v1, 0, 1);
        vertex(paper, matrix, light, tint, 255, right, bottom, z, u1, v1, 0, 1);
        vertex(paper, matrix, light, tint, 255, right, top, z, u1, v0, 0, 1);
        vertex(paper, matrix, light, tint, 255, left, top, z, u0, v0, 0, 1);
    }

    private void ingredientCatalog(PoseStack pose, MultiBufferSource buffers, int light,
                                   List<GrimoireDiscoveries.IngredientDiscovery> entries, int selected, Vec3 pointer) {
        if (entries.isEmpty()) {
            centeredLabel(pose, buffers, light, Component.translatable(search.isBlank()
                            ? "grimoire.immersive_alchemy.empty_ingredients" : "grimoire.immersive_alchemy.no_matches"),
                    -DETAIL_CENTER, 0.126f, FADED_INK, INK_SCALE, 0.25f);
            return;
        }
        int start = selected / CATALOG_SIZE * CATALOG_SIZE;
        int count = Math.min(CATALOG_SIZE, entries.size() - start);
        for (int i = 0; i < count; i++) {
            var entry = entries.get(start + i);
            catalogStamp(pose, buffers, light, entry.stack(), i, start + i == selected, catalogHit(pointer, i),
                    GrimoireMotion.stage(ingredientWriting(entry), 0.72f, 1));
        }
        catalogFooter(pose, buffers, light, start, entries.size());
    }

    private static void catalogStamp(PoseStack pose, MultiBufferSource buffers, int light,
                                     ItemStack stack, int cell, boolean active, boolean hovered, float progress) {
        float x = catalogX(cell), y = catalogY(cell);
        float size = hovered ? 2 * WELL_HALF : active ? 0.069f : CATALOG_ICON_SIZE;
        stamp(pose, buffers, light, stack, x, y + (hovered ? 0.003f : 0), size, progress);
        if (active && progress >= 1)
            inkRect(pose, buffers, light, x - 0.014f, y - 0.038f, x + 0.014f, y - 0.035f,
                    PAGE_Z + 0.002f, hovered ? GOLD : 0x8b623d);
    }

    private float ingredientWriting(GrimoireDiscoveries.IngredientDiscovery entry) {
        return entry.equals(writingIngredient) ? Mth.clamp((float)(secondsSince(ingredientWritingStarted) / 2.0), 0, 1) : 1;
    }

    private static void ingredientDetail(PoseStack pose, MultiBufferSource buffers, int light,
                                         GrimoireDiscoveries.IngredientDiscovery entry, float progress) {
        ItemStack stack = entry.stack();
        Font font = Minecraft.getInstance().font;
        TextLayout title = detailTitleLayout(stack.getHoverName(), 0.252f);
        float dividerY = detailDividerY(title);
        boolean legacy = entry.preparation().isEmpty();
        float dividerBottom = dividerY - DIVIDER_HEIGHT;
        float notesY = dividerBottom - DIVIDER_GAP;
        int count = entry.elements().size();
        float firstRowY = notesY - (legacy ? 0.031f : 0);
        float spacing = detailRowSpacing(firstRowY, count, 0.028f);
        float bottom = count > 0 ? firstRowY - count * spacing
                : legacy ? notesY - 0.030f : dividerBottom;

        pose.pushPose();
        pose.translate(0, detailOffset(bottom), 0);
        stamp(pose, buffers, light, stack, DETAIL_CENTER, DETAIL_ICON_Y, 2 * DETAIL_ICON_HALF,
                GrimoireMotion.stage(progress, 0, 0.30f));
        if (progress > 0.10f) detailTitle(pose, buffers, light, title, DETAIL_CENTER, dividerY,
                GrimoireMotion.stage(progress, 0.10f, 0.40f));
        if (legacy && progress >= 0.40f) centeredLabel(pose, buffers, light,
                Component.translatable("grimoire.immersive_alchemy.legacy_elements"),
                DETAIL_CENTER, notesY, FADED_INK, 0.0032f, 0.245f);
        for (int i = 0; i < count; i++) {
            var element = entry.elements().get(i);
            var name = element.name().contains(":")
                    ? io.github.jayyybieee.immersivealchemy.EssenceExtract.name(new ResourceLocation(element.name())).copy()
                    : Component.translatableWithFallback("element.immersive_alchemy." + element.name(), element.name(), new Object[0]);
            Component label = legacy ? name.append("  " + element.amount())
                    : essenceLabel(name, element.amount());
            float start = 0.40f + i * 0.45f / count;
            float end = 0.40f + (i + 1) * 0.45f / count;
            float scale = Math.min(spacing / LABEL_LINE_STEP, 0.245f / (font.width(label) + 1));
            if (progress > start) writeLabel(pose, buffers, light, label, DETAIL_CENTER, firstRowY - i * spacing,
                    INK, scale, 0.245f, GrimoireMotion.stage(progress, start, end));
        }
        pose.popPose();
    }

    private static float ingredientX(int index, int count) {
        int rowCount = Math.min(3, count - (index / 3) * 3);
        return DETAIL_CENTER + (index % 3 - (rowCount - 1) * 0.5f) * 0.072f;
    }

    private static float ingredientY(int index, float top) {
        return top - INGREDIENT_SLOT_HALF - (index / 3) * 0.072f;
    }

    private void detail(PoseStack pose, MultiBufferSource buffers, int light, GrimoireDiscoveries.Discovery entry,
                        Vec3 pointer, StirringFocus.RecipeNameEdit edit) {
        RecipeLayout layout = recipeLayout(entry);
        pose.pushPose();
        pose.translate(0, layout.offset(), 0);
        icon(pose, buffers, light, entry.stack(), DETAIL_CENTER, DETAIL_ICON_Y, 2 * DETAIL_ICON_HALF);
        if (edit != null && edit.key.equals(entry.key())) {
            nameEditor(pose, buffers, light, entry, edit);
            detailDivider(pose, buffers, light, layout.dividerY());
        } else {
            detailTitle(pose, buffers, light, layout.title(), RECIPE_TITLE_X, layout.dividerY(), 1);
            pixelMotif(pose, buffers, light, RENAME_ICON, layout.renameX(), layout.renameY(), INK_SCALE / 2,
                    renameHit(pointer, layout) ? GOLD : FADED_INK, ICON_Z);
        }
        int count = entry.ingredients().size();
        for (int i = 0; i < count; i++) {
            float x = ingredientX(i, count), y = ingredientY(i, layout.ingredientTop());
            icon(pose, buffers, light, AlchemyDefinitions.item(entry.ingredients().get(i)), x, y, INGREDIENT_ICON_SIZE);
        }
        recipeEffects(pose, buffers, light, entry, layout);
        pose.popPose();
        boolean bookmarked = entry.notes().bookmarked();
        pixelMotif(pose, buffers, light, bookmarked ? BOOKMARK_FILLED : BOOKMARK_OUTLINE,
                BOOKMARK_X, BOOKMARK_Y, 0.0045f, bookmarkHit(pointer) || bookmarked ? GOLD : FADED_INK, ICON_Z);
    }

    private static void writeDetail(PoseStack pose, MultiBufferSource buffers, int light, GrimoireDiscoveries.Discovery entry, float progress) {
        RecipeLayout layout = recipeLayout(entry);
        pose.pushPose();
        pose.translate(0, layout.offset(), 0);
        detailTitle(pose, buffers, light, layout.title(), RECIPE_TITLE_X, layout.dividerY(),
                GrimoireMotion.stage(progress, 0, GrimoireMotion.TITLE_END));
        stamp(pose, buffers, light, entry.stack(), DETAIL_CENTER, DETAIL_ICON_Y, 2 * DETAIL_ICON_HALF,
                GrimoireMotion.stage(progress, GrimoireMotion.TITLE_END, GrimoireMotion.POTION_END));
        int count = entry.ingredients().size();
        for (int i = 0; i < count; i++) {
            float span = GrimoireMotion.INGREDIENTS_END - GrimoireMotion.POTION_END;
            float start = GrimoireMotion.POTION_END + span * i / count;
            float end = GrimoireMotion.POTION_END + span * (i + 1) / count;
            float stage = GrimoireMotion.stage(progress, start, end);
            float x = ingredientX(i, count), y = ingredientY(i, layout.ingredientTop());
            stamp(pose, buffers, light, AlchemyDefinitions.item(entry.ingredients().get(i)), x, y, INGREDIENT_ICON_SIZE, stage);
        }
        if (progress >= GrimoireMotion.INGREDIENTS_END) recipeEffects(pose, buffers, light, entry, layout);
        pose.popPose();
    }

    private record NameWindow(int first, String text, float left) {
        float cursorX(Font font, int index) {
            int visibleIndex = Mth.clamp(index - first, 0, text.length());
            return left + font.getSplitter().stringWidth(text.substring(0, visibleIndex)) * INK_SCALE;
        }
    }

    private static NameWindow nameWindow(Font font, StirringFocus.RecipeNameEdit edit) {
        int width = (int)(RECIPE_TITLE_WIDTH / INK_SCALE);
        var splitter = font.getSplitter();
        int cursor = edit.input.getCursorPos();
        String visibleBeforeCursor = splitter.plainTailByWidth(edit.value.substring(0, cursor), width - 1, Style.EMPTY);
        int first = Mth.clamp(edit.firstVisible, cursor - visibleBeforeCursor.length(), cursor);
        edit.firstVisible = first;
        String text = splitter.plainHeadByWidth(edit.value.substring(first), width - 1, Style.EMPTY);
        float left = RECIPE_TITLE_X - (splitter.stringWidth(text) + NAME_STROKE) * INK_SCALE / 2;
        return new NameWindow(first, text, left);
    }

    private static void nameEditor(PoseStack pose, MultiBufferSource buffers, int light,
                                   GrimoireDiscoveries.Discovery entry, StirringFocus.RecipeNameEdit edit) {
        Font font = Minecraft.getInstance().font;
        NameWindow window = nameWindow(font, edit);
        float scale = INK_SCALE;
        float caret = window.cursorX(font, edit.input.getCursorPos());
        float selection = window.cursorX(font, edit.input.getSelectionPos());
        if (edit.value.isEmpty() && entry.notes().name().isEmpty()) {
            Component fallback = entry.stack().getHoverName().copy().withStyle(style -> style.withBold(false).withColor(FADED_INK));
            TextLayout title = textLayout(font, fallback, INK_SCALE, RECIPE_TITLE_WIDTH, NAME_STROKE);
            centeredLabel(pose, buffers, light, font, title, RECIPE_TITLE_X, TITLE_Y, FADED_INK);
            scale = title.scale();
            if (!title.lines().isEmpty()) caret -= (font.width(title.lines().get(0)) + NAME_STROKE) * scale / 2;
            selection = caret;
        } else {
            pose.pushPose();
            pose.translate(window.left(), TITLE_Y, PAGE_Z + 0.004f);
            pose.scale(scale, -scale, scale);
            drawInk(pose, buffers, light, font, Component.literal(window.text()).getVisualOrderText(), 0, 0, INK, NAME_STROKE);
            pose.popPose();
        }
        float bottom = TITLE_Y - font.lineHeight * scale;
        if (caret != selection) {
            inkRect(pose, buffers, light, Math.min(caret, selection), bottom,
                    Math.max(caret, selection), TITLE_Y, PAGE_Z + 0.003f, 0xc9acd9);
        } else if ((System.nanoTime() / 500_000_000L) % 2 == 0) {
            inkRect(pose, buffers, light, caret, bottom, caret + 0.002f, TITLE_Y, PAGE_Z + 0.005f, INK);
        }
    }

    private record RecipeLayout(TextLayout title, float dividerY, float effectY, float effectSpacing, float ingredientTop,
                                float offset, float renameX, float renameY) {}

    private static RecipeLayout recipeLayout(GrimoireDiscoveries.Discovery entry) {
        Font font = Minecraft.getInstance().font;
        TextLayout title = detailTitleLayout(entry.title(), RECIPE_TITLE_WIDTH);
        float titleWidth = title.lines().stream().mapToInt(font::width).max().orElse(0) + NAME_STROKE;
        float renameX = RECIPE_TITLE_X - titleWidth * title.scale() / 2 - RENAME_HIT_HALF - 0.002f;
        float renameY = TITLE_Y - font.lineHeight * title.scale() / 2;
        float dividerY = detailDividerY(title);
        int ingredients = entry.ingredients().size();
        float ingredientHeight = ingredients == 0 ? 0 : INGREDIENT_SLOT_HALF - ingredientY(ingredients - 1, 0);
        int rows = entry.modern() ? entry.effects().size() + (entry.purified().isEmpty() ? 0 : 1)
                + (entry.refinement().isEmpty() ? 0 : 1) : 0;
        float effectY = dividerY - DIVIDER_HEIGHT - DIVIDER_GAP;
        float gap = ingredients > 0 && rows > 0 ? EFFECT_INGREDIENT_GAP : 0;
        float spacing = detailRowSpacing(effectY - gap - ingredientHeight, rows, 0.032f);
        float ingredientTop = effectY - rows * spacing - gap;
        float bottom = ingredients == 0 && rows == 0 ? dividerY - DIVIDER_HEIGHT : ingredientTop - ingredientHeight;
        return new RecipeLayout(title, dividerY, effectY, spacing, ingredientTop, detailOffset(bottom), renameX, renameY);
    }

    static float detailOffset(float bottom) {
        return Math.min(-(DETAIL_TOP + bottom) / 2, DETAIL_LIMIT - DETAIL_TOP);
    }

    static float detailRowSpacing(float firstRowY, int rows, float preferred) {
        float available = firstRowY - DETAIL_TOP + 2 * DETAIL_LIMIT;
        return Math.min(preferred, available / Math.max(1, rows));
    }

    private static TextLayout detailTitleLayout(Component title, float width) {
        Component ink = title.copy().withStyle(style -> style.withBold(false).withColor(INK));
        return textLayout(Minecraft.getInstance().font, ink, INK_SCALE, width, NAME_STROKE);
    }

    private static float detailDividerY(TextLayout title) {
        int lastLine = Math.max(0, title.lines().size() - 1);
        int lineHeight = Minecraft.getInstance().font.lineHeight;
        return TITLE_Y - (lastLine * LABEL_LINE_STEP + lineHeight) * title.scale() - DIVIDER_GAP;
    }

    private static void detailTitle(PoseStack pose, MultiBufferSource buffers, int light, TextLayout title,
                                    float x, float dividerY, float progress) {
        writeLabel(pose, buffers, light, Minecraft.getInstance().font, title, x, TITLE_Y, INK, progress);
        if (progress >= 1) detailDivider(pose, buffers, light, dividerY);
    }

    private static void detailDivider(PoseStack pose, MultiBufferSource buffers, int light, float y) {
        inkRect(pose, buffers, light, DETAIL_CENTER - 0.119f, y - DIVIDER_HEIGHT,
                DETAIL_CENTER + 0.119f, y, PAGE_Z + 0.002f, INK);
    }

    private static void recipeEffects(PoseStack pose, MultiBufferSource buffers, int light,
                                      GrimoireDiscoveries.Discovery entry, RecipeLayout layout) {
        if (!entry.modern()) return;
        List<Component> rows = new ArrayList<>();
        for (var effect : entry.effects()) {
            Component name = EssenceExtract.name(new ResourceLocation(effect.id()));
            String level = ROMAN_LEVELS.format((long) effect.amplifier() + 1, "%roman-upper");
            rows.add(name.copy().append(" " + level + effectDurationSuffix(effect.duration())));
        }
        if (!entry.refinement().isEmpty()) {
            rows.add(Component.translatable("grimoire.immersive_alchemy.refined_" + entry.refinement()));
        }
        if (!entry.purified().isEmpty()) {
            Component removed = EssenceExtract.name(new ResourceLocation(entry.purified()));
            rows.add(Component.translatable("grimoire.immersive_alchemy.purified", removed));
        }
        if (rows.isEmpty()) return;

        Font font = Minecraft.getInstance().font;
        float width = 0.282f;
        int widest = rows.stream().mapToInt(font::width).max().orElse(0);
        float scale = Math.min(0.0032f, layout.effectSpacing() / font.lineHeight);
        scale = Math.min(scale, width / (widest + 1));
        float lineSpacing = layout.effectSpacing() / scale;
        pose.pushPose();
        pose.translate(DETAIL_CENTER - width / 2, layout.effectY(), PAGE_Z + 0.004f);
        pose.scale(scale, -scale, scale);
        for (int i = 0; i < rows.size(); i++) {
            int color = i < entry.effects().size() ? INK : FADED_INK;
            font.drawInBatch(rows.get(i), 0, i * lineSpacing, color, false,
                    pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
        }
        pose.popPose();
    }

    static String effectDurationSuffix(int ticks) {
        if (ticks <= 1) return "";
        int seconds = ticks / 20;
        if (seconds == 0) return " (<1s)";
        if (seconds < 60) return " (" + seconds + "s)";
        int minutes = seconds / 60;
        int remainder = seconds % 60;
        return remainder == 0 ? " (" + minutes + "m)" : " (" + minutes + "m " + remainder + "s)";
    }

    private static void navigationGlyph(PoseStack pose, MultiBufferSource buffers, int light,
                                        boolean next, float x, float halfHeight) {
        float halfWidth = halfHeight * (13f / 9);
        VertexConsumer arrow = buffers.getBuffer(RenderType.entityTranslucent(ARROW));
        float z = PAGE_Z + 0.002f;
        quad(arrow, pose, light, GOLD, 255, x - halfWidth, x + halfWidth,
                CATALOG_FOOTER_Y - halfHeight, CATALOG_FOOTER_Y + halfHeight, z, z, next ? 0 : 1, next ? 1 : 0, 0, 1);
    }

    private static void pixelMotif(PoseStack pose, MultiBufferSource buffers, int light, String[] pixels,
                                   float x, float y, float step, int color, float z) {
        float size = Math.abs(step);
        for (int row = 0; row < pixels.length; row++) {
            String line = pixels[row];
            for (int col = 0; col < line.length(); col++) {
                if (line.charAt(col) == '.') continue;
                float px = x + (col - (line.length() - 1) / 2f) * step;
                float py = y + ((pixels.length - 1) / 2f - row) * size;
                inkRect(pose, buffers, light, px - size / 2, py - size / 2,
                        px + size / 2, py + size / 2, z, color);
            }
        }
    }

    private static void inkRect(PoseStack pose, MultiBufferSource buffers, int light,
                                float x0, float y0, float x1, float y1, float z, int color) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite texture = BrewLiquid.sprite("block/white_concrete");
        float u = (texture.getU0() + texture.getU1()) * 0.5f;
        float v = (texture.getV0() + texture.getV1()) * 0.5f;
        PoseStack.Pose matrix = pose.last();
        vertex(consumer, matrix, light, color, 255, x0, y0, z, u, v, 0, 1);
        vertex(consumer, matrix, light, color, 255, x1, y0, z, u, v, 0, 1);
        vertex(consumer, matrix, light, color, 255, x1, y1, z, u, v, 0, 1);
        vertex(consumer, matrix, light, color, 255, x0, y1, z, u, v, 0, 1);
    }

    private static int glyphCount(FormattedCharSequence text) {
        int[] count = {0};
        text.accept((index, style, codePoint) -> {
            count[0]++;
            return true;
        });
        return count[0];
    }

    private static FormattedCharSequence prefix(FormattedCharSequence text, int limit) {
        return sink -> {
            int[] count = {0};
            return text.accept((index, style, codePoint) -> count[0]++ < limit && sink.accept(index, style, codePoint));
        };
    }

    private static void writeLabel(PoseStack pose, MultiBufferSource buffers, int light, Component text,
                                   float x, float y, int color, float scale, float width, float progress) {
        Font font = Minecraft.getInstance().font;
        writeLabel(pose, buffers, light, font, textLayout(font, text, scale, width), x, y, color, progress);
    }

    /** Lay ink onto the final wrapped lines, keeping their positions fixed as each glyph appears. */
    private static void writeLabel(PoseStack pose, MultiBufferSource buffers, int light, Font font,
                                   TextLayout layout, float x, float y, int color, float progress) {
        if (progress >= 1) {
            centeredLabel(pose, buffers, light, font, layout, x, y, color);
            return;
        }
        List<FormattedCharSequence> lines = layout.lines();
        float scale = layout.scale();
        int total = lines.stream().mapToInt(GrimoireVisual::glyphCount).sum();
        float written = Math.min(1, progress / 0.84f) * total;
        int remaining = (int) written;
        int consumed = 0;
        float cursorX = x, cursorY = y - 0.012f;
        pose.pushPose();
        pose.translate(x, y, PAGE_Z + 0.004f);
        pose.scale(scale, -scale, scale);
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            int length = glyphCount(line);
            int visibleCount = Math.min(remaining, length);
            FormattedCharSequence visible = prefix(line, visibleCount);
            float start = -(font.width(line) + layout.stroke()) / 2f;
            int first = consumed;
            FormattedCharSequence glowing = sink -> {
                int[] offset = {first};
                return visible.accept((index, style, codePoint) -> {
                    float glow = Mth.clamp(1 - (written - ++offset[0]) / 5f, 0, 1)
                            * (1 - GrimoireMotion.stage(progress, 0.84f, 1));
                    int ink = FastColor.ARGB32.lerp(glow, color, MAGIC_INK);
                    return sink.accept(index, style.withColor(ink), codePoint);
                });
            };
            if (visibleCount > 0) drawInk(pose, buffers, LightTexture.FULL_BRIGHT, font,
                    glowing, start, i * LABEL_LINE_STEP, color, layout.stroke());
            consumed += visibleCount;
            cursorX = x + scale * (start + font.width(visible));
            if (visibleCount < length) {
                float advance = font.width(prefix(line, visibleCount + 1)) - font.width(visible);
                cursorX += advance * scale * (written - (int) written);
            }
            cursorY = y - (i * LABEL_LINE_STEP + 7) * scale;
            remaining -= visibleCount;
            if (remaining == 0 && visibleCount < length) break;
        }
        pose.popPose();
        if (progress < 0.84f) {
            float pulse = 0.70f + 0.30f * (float)Math.sin(progress * 110);
            writingGlint(pose, buffers, cursorX, cursorY, 0.089f, 0.012f * pulse, MAGIC_INK, 220);
            quill(pose, buffers, cursorX, cursorY, progress);
        }
    }

    private static void quill(PoseStack pose, MultiBufferSource buffers, float x, float y, float progress) {
        pose.pushPose();
        pose.translate(x, y, 0.020f);
        pose.mulPose(Axis.ZP.rotationDegrees(-9 + 7 * (float)Math.sin(progress * 110)));
        float pixel = 0.006f;
        for (int row = 0; row < QUILL.length; row++) {
            for (int col = 0; col < QUILL[row].length(); col++) {
                int color = switch (QUILL[row].charAt(col)) {
                    case 'h' -> 0xe9caff;
                    case 'p' -> 0xa96bed;
                    case 'd' -> 0x603487;
                    case 'g' -> 0xf2c36d;
                    default -> 0;
                };
                if (color == 0) continue;
                float px = col * pixel, py = (QUILL.length - 1 - row) * pixel;
                inkRect(pose, buffers, LightTexture.FULL_BRIGHT, px, py, px + pixel, py + pixel,
                        PAGE_Z + 0.015f, color);
            }
        }
        pose.popPose();
    }

    private static void stamp(PoseStack pose, MultiBufferSource buffers, int light, ItemStack item,
                              float x, float y, float size, float progress) {
        if (progress <= 0) return;
        float eased = BrewLiquid.smooth(Math.min(1, progress * 2.5f));
        icon(pose, buffers, light, item, x, y, size * (0.08f + 0.92f * eased));
        if (progress < 1) {
            float burst = (float)Math.sin(Math.PI * progress);
            float effectZ = ICON_Z + size * 0.12f + 0.002f;
            Vec3 camera = new Vec3(new Matrix4f(pose.last().pose()).invert().transformPosition(new Vector3f()));
            Vec3 center = GrimoireMotion.overlayCenter(camera, new Vec3(x, y, ICON_Z), effectZ);
            float cloudX = (float)center.x, cloudY = (float)center.y;
            VertexConsumer puff = buffers.getBuffer(RenderType.entityTranslucentEmissive(POOF));
            float cloud = size * (0.30f + 0.70f * progress);
            quad(puff, pose, LightTexture.FULL_BRIGHT, 0xd7a8ff, (int)(195 * burst),
                    cloudX - cloud, cloudX + cloud, cloudY - cloud, cloudY + cloud, effectZ, effectZ, 0, 1, 0, 1);
            writingGlint(pose, buffers, cloudX, cloudY, effectZ, size * 0.5f * burst, 0xc082ff, (int)(220 * burst));
            for (int i = 0; i < 7; i++) {
                double angle = i * Math.PI * 2 / 7;
                float radius = size * (0.18f + progress * 0.48f);
                writingGlint(pose, buffers, cloudX + (float)Math.cos(angle) * radius,
                        cloudY + (float)Math.sin(angle) * radius, effectZ, size * 0.17f * burst,
                        i % 3 == 0 ? 0xf5d697 : 0xc082ff, (int)(220 * burst));
            }
        }
    }

    private static void writingGlint(PoseStack pose, MultiBufferSource buffers, float x, float y, float z,
                                     float size, int color, int alpha) {
        if (size <= 0.001f || alpha <= 0) return;
        VertexConsumer glint = buffers.getBuffer(RenderType.entityTranslucentEmissive(GLINT));
        quad(glint, pose, LightTexture.FULL_BRIGHT, color, alpha, x - size, x + size, y - size, y + size,
                z, z, 0, 1, 0, 1);
    }

    private static void moon(PoseStack pose, MultiBufferSource buffers, int light) {
        face(pose, buffers, MOON, light, DETAIL_CENTER - 0.108f, -0.108f,
                DETAIL_CENTER + 0.108f, 0.108f, PAGE_Z + 0.002f, 1);
    }

    /** Thin, gently curled sheets follow the hinge from one stack to the other. */
    private static void loosePage(PoseStack pose, MultiBufferSource buffers, int light,
                                  float base, float curl, float bendStart, float normal) {
        VertexConsumer page = buffers.getBuffer(RenderType.entityCutoutNoCull(PAPER));
        int strips = 16;
        for (int i = 0; i < strips; i++) {
            float a = i / (float)strips, b = (i + 1) / (float)strips;
            float x0 = 0.006f + a * 0.331f, x1 = 0.006f + b * 0.331f;
            float bendA = GrimoireMotion.stage(a, bendStart, 1), bendB = GrimoireMotion.stage(b, bendStart, 1);
            float z0 = base + curl * bendA * bendA, z1 = base + curl * bendB * bendB;
            float slope = (z1 - z0) / (x1 - x0);
            quad(page, pose, light, 0xfff4df, 255,
                    x0, x1, -0.23f, 0.23f, z0, z1, a, b, -slope * normal, normal);
        }
    }

    private static void turnGlints(PoseStack pose, MultiBufferSource buffers, float progress,
                                   double angle, boolean forward) {
        float side = forward ? -1 : 1;
        float edgeX = 0.337f * (float)Math.abs(Math.cos(angle));
        float edgeZ = PAPER_Z - 0.337f * (float)Math.sin(angle);
        for (int i = 0; i < 4; i++) {
            float delay = i * 0.045f;
            float drift = GrimoireMotion.stage(progress, 0.54f + delay, 0.86f + delay);
            float fade = (float)Math.sin(Math.PI * drift);
            if (fade <= 0.01f) continue;
            float x = side * (edgeX + 0.018f + 0.039f * drift);
            float y = 0.18f - i * 0.11f + 0.037f * drift;
            writingGlint(pose, buffers, x, y, edgeZ + 0.035f + 0.015f * drift, (0.013f - i * 0.0013f) * fade,
                    i == 0 ? 0xffd48c : 0xd2a2ff, (int)(215 * fade));
        }
    }

    private static void wing(PoseStack pose, MultiBufferSource buffers, int light, int side, GrimoireMotion.WingStroke stroke) {
        // The membrane emerges from behind the cover, concealing its pivot.
        pose.pushPose();
        pose.translate(side * 0.326f, 0.068f, -0.050f);
        pose.mulPose(Axis.YP.rotationDegrees(side * stroke.sweep()));
        pose.mulPose(Axis.ZP.rotationDegrees(side * stroke.bank()));
        face(pose, buffers, WING_INNER, light, 0, -0.090f, side * 0.146f, 0.090f, 0, 1);
        pose.translate(side * 0.139f, 0, 0);
        pose.mulPose(Axis.YP.rotationDegrees(side * stroke.fold()));
        pose.mulPose(Axis.ZP.rotationDegrees(side * -7));
        face(pose, buffers, WING_OUTER, light, 0, -0.090f, side * 0.174f, 0.090f, 0.001f, 1);
        pose.popPose();
    }

    private static void openingGlints(PoseStack pose, MultiBufferSource buffers, int side, float age) {
        for (int i = 0; i < 4; i++) {
            float start = GrimoireMotion.OPEN_RUSTLE_AT + i * 0.065f + (side < 0 ? 0.045f : 0);
            float drift = GrimoireMotion.stage(age, start, start + 0.44f);
            float fade = (float)Math.sin(Math.PI * drift);
            float x = side * (PAGE_OUTER_EDGE + 0.070f * drift);
            float y = 0.17f - i * 0.11f + 0.055f * drift;
            writingGlint(pose, buffers, x, y, PAGE_Z + 0.018f + 0.038f * drift,
                    (0.016f - 0.002f * i) * fade, i == 0 ? 0xffe1a2 : 0xd8b5ff, (int)(200 * fade));
        }
    }

    private static void inscriptionGlints(PoseStack pose, MultiBufferSource buffers, float progress) {
        float alpha = (float)Math.sin(Math.PI * Mth.clamp(progress, 0, 1));
        if (alpha <= 0.01f) return;
        VertexConsumer glint = buffers.getBuffer(RenderType.entityTranslucentEmissive(GLINT));
        for (int i = 0; i < 6; i++) {
            double angle = Math.PI * 2 * i / 6 + progress * 1.4;
            float radius = 0.26f + 0.14f * progress;
            float x = (float)Math.cos(angle) * radius, y = (float)Math.sin(angle) * radius * 0.75f;
            float size = (0.009f + i % 3 * 0.006f) * alpha;
            quad(glint, pose, LightTexture.FULL_BRIGHT, i % 2 == 0 ? 0xffe1a2 : 0xd8b5ff,
                    (int)(220 * alpha), x - size, x + size, y - size, y + size,
                    0.10f, 0.10f, 0, 1, 0, 1);
        }
    }

    private static void face(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture, int light,
                             float x0, float y0, float x1, float y1, float z, float normal) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        quad(consumer, pose, light, 0xffffff, 255, x0, x1, y0, y1, z, z, 0, 1, 0, normal);
    }

    private static void quad(VertexConsumer consumer, PoseStack pose, int light, int color, int alpha,
                             float x0, float x1, float y0, float y1, float z0, float z1,
                             float u0, float u1, float nx, float nz) {
        PoseStack.Pose p = pose.last();
        vertex(consumer, p, light, color, alpha, x0, y0, z0, u0, 1, nx, nz);
        vertex(consumer, p, light, color, alpha, x1, y0, z1, u1, 1, nx, nz);
        vertex(consumer, p, light, color, alpha, x1, y1, z1, u1, 0, nx, nz);
        vertex(consumer, p, light, color, alpha, x0, y1, z0, u0, 0, nx, nz);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, int light, int color, int alpha,
                               float x, float y, float z, float u, float v, float nx, float nz) {
        vertex(consumer, pose, light, color, alpha, x, y, z, u, v, nx, 0, nz);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, int light, int color, int alpha,
                               float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        consumer.vertex(pose.pose(), x, y, z).color(color >> 16 & 255, color >> 8 & 255, color & 255, alpha)
                .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), nx, ny, nz).endVertex();
    }

    private static void box(MultiBufferSource buffers, PoseStack pose, TextureAtlasSprite sprite, int light, int color,
                            float x0, float y0, float z0, float x1, float y1, float z1) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose matrix = pose.last();
        Vec3 bottomNW = new Vec3(x0, y0, z0), bottomNE = new Vec3(x1, y0, z0);
        Vec3 bottomSW = new Vec3(x0, y0, z1), bottomSE = new Vec3(x1, y0, z1);
        Vec3 topNW = new Vec3(x0, y1, z0), topNE = new Vec3(x1, y1, z0);
        Vec3 topSW = new Vec3(x0, y1, z1), topSE = new Vec3(x1, y1, z1);
        boxFace(consumer, matrix, sprite, light, color, 0, -1, 0, bottomNW, bottomNE, bottomSE, bottomSW);
        boxFace(consumer, matrix, sprite, light, color, 0, 1, 0, topNW, topSW, topSE, topNE);
        boxFace(consumer, matrix, sprite, light, color, 0, 0, -1, bottomNE, bottomNW, topNW, topNE);
        boxFace(consumer, matrix, sprite, light, color, 0, 0, 1, bottomSW, bottomSE, topSE, topSW);
        boxFace(consumer, matrix, sprite, light, color, -1, 0, 0, bottomNW, bottomSW, topSW, topNW);
        boxFace(consumer, matrix, sprite, light, color, 1, 0, 0, bottomSE, bottomNE, topNE, topSE);
    }

    private static void boxFace(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, int light,
                                int color, float nx, float ny, float nz, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        vertex(consumer, pose, light, color, 255, (float)a.x, (float)a.y, (float)a.z, sprite.getU0(), sprite.getV1(), nx, ny, nz);
        vertex(consumer, pose, light, color, 255, (float)b.x, (float)b.y, (float)b.z, sprite.getU1(), sprite.getV1(), nx, ny, nz);
        vertex(consumer, pose, light, color, 255, (float)c.x, (float)c.y, (float)c.z, sprite.getU1(), sprite.getV0(), nx, ny, nz);
        vertex(consumer, pose, light, color, 255, (float)d.x, (float)d.y, (float)d.z, sprite.getU0(), sprite.getV0(), nx, ny, nz);
    }

    private record TextLayout(List<FormattedCharSequence> lines, float scale, float stroke) {}

    private static TextLayout textLayout(Font font, Component text, float scale, float width) {
        return textLayout(font, text, scale, width, 0);
    }

    private static TextLayout textLayout(Font font, Component text, float scale, float width, float stroke) {
        List<FormattedCharSequence> lines = font.split(text, Math.max(1, (int)(width / scale - stroke)));
        if (lines.size() > 2) {
            scale *= 2f / lines.size();
            lines = font.split(text, Math.max(1, (int)(width / scale - stroke)));
        }
        scale = Math.min(scale, 0.085f / (LABEL_LINE_STEP * Math.max(1, lines.size())));
        return new TextLayout(lines, scale, stroke);
    }

    private static void centeredLabel(PoseStack pose, MultiBufferSource buffers, int light, Component text,
                                      float x, float y, int color, float scale, float width) {
        Font font = Minecraft.getInstance().font;
        centeredLabel(pose, buffers, light, font, textLayout(font, text, scale, width), x, y, color);
    }

    private static void centeredLabel(PoseStack pose, MultiBufferSource buffers, int light, Font font,
                                      TextLayout layout, float x, float y, int color) {
        pose.pushPose();
        pose.translate(x, y, PAGE_Z + 0.004f);
        pose.scale(layout.scale(), -layout.scale(), layout.scale());
        int line = 0;
        for (FormattedCharSequence part : layout.lines()) {
            drawInk(pose, buffers, light, font, part, -(font.width(part) + layout.stroke()) / 2f,
                    line * LABEL_LINE_STEP, color, layout.stroke());
            line++;
        }
        pose.popPose();
    }

    private static void drawInk(PoseStack pose, MultiBufferSource buffers, int light, Font font,
                                FormattedCharSequence line, float x, float y, int color, float stroke) {
        font.drawInBatch(line, x, y, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
        // Build up the title stroke by less than one glyph pixel while keeping the regular advances.
        if (stroke > 0)
            font.drawInBatch(line, x + stroke, y, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
    }

    private static void icon(PoseStack pose, MultiBufferSource buffers, int light, ItemStack item, float x, float y, float size) {
        if (item.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        var renderer = minecraft.getItemRenderer();
        BakedModel model = renderer.getModel(item, minecraft.level, null, 0);
        pose.pushPose();
        pose.translate(x, y, ICON_Z);
        // Inventory poses with reduced depth keep the ingredients readable as illustrations on the page.
        Matrix3f facing = new Matrix3f(pose.last().normal());
        pose.scale(size, size, size * (model.isGui3d() ? 0.08f : 0.20f));
        pose.last().normal().set(facing);
        BakedModel shown = ClientPresentation.applyGuiTransform(model, pose);
        renderer.render(item, ItemDisplayContext.NONE, false, pose, buffers, light,
                OverlayTexture.NO_OVERLAY, shown);
        pose.popPose();
    }
}
