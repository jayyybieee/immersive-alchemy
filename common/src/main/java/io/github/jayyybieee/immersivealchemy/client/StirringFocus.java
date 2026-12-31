package io.github.jayyybieee.immersivealchemy.client;

import io.github.jayyybieee.immersivealchemy.AlchemyDefinitions;
import io.github.jayyybieee.immersivealchemy.BrewingAction;
import io.github.jayyybieee.immersivealchemy.BrewingCauldron;
import io.github.jayyybieee.immersivealchemy.BrewingCauldronBlock;
import io.github.jayyybieee.immersivealchemy.BrewingNetwork;
import io.github.jayyybieee.immersivealchemy.EssenceExtract;
import io.github.jayyybieee.immersivealchemy.GrimoireDiscoveries;
import io.github.jayyybieee.styxlib.api.HotbarLayout;
import io.github.jayyybieee.styxlib.api.GrabGesture;
import io.github.jayyybieee.styxlib.api.PointerRay;
import io.github.jayyybieee.styxlib.api.StationCamera;
import io.github.jayyybieee.styxlib.api.SpringMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The world stays visible; the small station hotbar exposes only brewing supplies. */
public final class StirringFocus extends Screen {
    private final List<BrewingAction> actions;
    private static final int SLOT = 22;
    private static final ResourceLocation SPOON_ICON = ResourceLocation.fromNamespaceAndPath(
            "immersive_alchemy", "textures/item/stirring_spoon.png");
    private final BlockPos pos;
    private List<GrimoireDiscoveries.IngredientDiscovery> researchedIngredients = List.of();
    private GrimoireDiscoveries.IngredientDiscovery selectedExtraction;
    private String selectedEssence = "";
    private RecipeNameEdit recipeNameEdit;
    private EditBox grimoireSearch;

    private final GrimoireVisual grimoire = new GrimoireVisual();
    private final Vec3 cameraSide;
    private final StationCamera.Transition cameraTransition;
    private BrewingAction selected;
    private List<BrewingAction> visible = List.of();
    private Map<BrewingAction, Integer> hotbarCounts = Map.of();
    private final GrabGesture spoonGrip = new GrabGesture();
    private boolean draggingItem;
    private long extractTarget;
    private float targetX;
    private float targetZ;
    private float sentX, sentZ;
    private double focusFov = 44;
    private double frameDistance = 2.3;
    private long lastStirSent = Long.MIN_VALUE;
    private UtensilPose visibleSpoon;
    private Vec3 gripAnchor = new Vec3(0, 1, 0);
    private boolean latchAllowed;

    private UtensilPose desiredSpoon;
    private float spoonResistance;
    private Matrix4f renderView, renderProjection;
    private Vec3 renderCamera;
    private double pointerX, pointerY;
    private boolean corkHeld;
    private long corkTarget;
    private Vec3 corkPosition, corkOffset, corkPlane;
    private double corkReturnAt = Double.NEGATIVE_INFINITY;
    private long sealSentAt = Long.MIN_VALUE;
    private SpringMotion dragMotion;
    private DraggedIngredient renderedIngredient;
    private long dragFrame;

    private StirringFocus(BlockPos pos, List<GrimoireDiscoveries.Discovery> discoveries, List<String> ingredients, List<GrimoireDiscoveries.IngredientDiscovery> researched) {
        super(Component.translatable("screen.immersive_alchemy.cauldron"));
        this.pos = pos.immutable();
        cameraTransition = exiting != null && exiting.pos.equals(pos)
                ? exiting.cameraTransition : new StationCamera.Transition(0.30);
        exiting = null;
        cameraTransition.focus(true, now());
        actions = BrewingAction.available(ingredients);
        grimoire.discoveries(discoveries);
        researchedIngredients = researched;
        grimoire.ingredients(researched);
        Vec3 offset = Minecraft.getInstance().player.position().subtract(Vec3.atCenterOf(pos));
        cameraSide = Math.abs(offset.x) > Math.abs(offset.z)
                ? new Vec3(Math.copySign(1, offset.x), 0, 0)
                : new Vec3(0, 0, Math.copySign(1, offset.z));
    }

    public static void open(BlockPos pos, List<GrimoireDiscoveries.Discovery> discoveries, List<String> ingredients, List<GrimoireDiscoveries.IngredientDiscovery> researched) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null && minecraft.level != null && BrewingCauldronBlock.isStation(minecraft.level.getBlockState(pos))) {
            minecraft.setScreen(new StirringFocus(pos, discoveries, ingredients, researched));
        }
    }

    public static void updateDiscoveries(List<GrimoireDiscoveries.Discovery> discoveries, List<GrimoireDiscoveries.IngredientDiscovery> researched) {
        StirringFocus current = current();
        if (current != null) {
            current.grimoire.discoveries(discoveries);
            current.researchedIngredients = researched;
            current.grimoire.ingredients(researched);
            if (current.recipeNameEdit != null && current.grimoire.recipeForRename(current.recipeNameEdit.key) == null) {
                current.recipeNameEdit = null;
            }
            if (current.grimoireSearch != null && !current.grimoireSearch.getValue().equals(current.grimoire.search())) {
                current.grimoireSearch.setFocused(false);
                current.grimoireSearch.setValue(current.grimoire.search());
            }
        }
    }

    GrimoireVisual grimoire() { return grimoire; }
    PointerRay grimoirePointer() { return pointerRay(pointerX, pointerY); }

    public BlockPos pos() { return pos; }
    public float targetX() { return targetX; }
    public float targetZ() { return targetZ; }
    public boolean isStirring() { return spoonGrip.held(); }
    public Vec3 cameraSide() { return cameraSide; }
    float cameraAngle() { return (float)Math.toDegrees(Math.atan2(cameraSide.z, cameraSide.x)) - 90; }
    boolean requestedSeal(long filledAt) {
        return corkTarget == filledAt && sealSentAt != Long.MIN_VALUE;
    }

    Vec3 corkPosition(BottleVisual.Vial vial, double time) {
        if (sealSentAt != Long.MIN_VALUE) return vial.entry();
        if (corkHeld) {
            double distance = corkPosition.distanceTo(vial.mouth());
            float pull = BrewLiquid.smooth((float)((0.16 - distance) / (0.16 - BottleVisual.CORK_REACH)));
            return corkPosition.lerp(vial.entry(), pull);
        }
        Vec3 rest = vial.restingCork(time);
        if (time - corkReturnAt >= 7) return rest;
        return corkPosition.lerp(rest, BrewLiquid.smooth((float)((time - corkReturnAt) / 7)));
    }

    private double bottleTime(BrewingCauldron current) {
        return (double) current.getLevel().getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(false);
    }

    private void moveCork(double x, double y, BrewingCauldron current) {
        Vec3 normal = StationAxes.sideNormal(current.toolAngle());
        pointerRay(x, y).intersectPlane(corkPlane, normal).ifPresent(hit -> {
            corkPosition = hit.subtract(Vec3.atLowerCornerOf(pos)).add(corkOffset);
        });
    }

    private boolean grabCork(double x, double y, BrewingCauldron current) {
        double time = bottleTime(current);
        var vial = BottleVisual.hover(current.toolAngle(), time, current.pourStarted());
        Vec3 local = corkPosition(vial, time);
        Vec3 bottom = Vec3.atLowerCornerOf(pos).add(local);
        PointerRay ray = pointerRay(x, y);
        Vec3 hit = corkHit(ray, vial, local);
        if (hit == null) return false;
        corkPlane = hit;
        Vec3 picked = ray.intersectPlane(hit, StationAxes.sideNormal(current.toolAngle())).orElse(hit);
        corkOffset = bottom.subtract(picked);
        corkPosition = local;
        corkTarget = current.pourStarted();
        corkReturnAt = Double.NEGATIVE_INFINITY;
        corkHeld = true;
        return true;
    }

    private Vec3 corkHit(PointerRay ray, BottleVisual.Vial vial, Vec3 local) {
        Vec3 bottom = Vec3.atLowerCornerOf(pos).add(local);
        Vec3 top = bottom.add(vial.axis().scale(BottleVisual.CORK.tipToTop()));
        return ray.grabSegment(bottom, top, 0.10).orElse(null);
    }

    void setVisibleSpoon(UtensilPose pose) { visibleSpoon = pose; }
    void setSpoonResistance(float resistance) { spoonResistance = resistance; }
    UtensilPose desiredSpoon() { return desiredSpoon; }

    void captureRenderMatrices(Vec3 camera, Matrix4fc view, Matrix4fc projection) {
        renderCamera = camera;
        renderView = new Matrix4f(view);
        renderProjection = new Matrix4f(projection);
    }

    record DraggedIngredient(ItemStack stack, Vec3 position, Vec3 velocity) {}

    void updateDraggedIngredient() { renderedIngredient = carryDraggedIngredient(); }

    DraggedIngredient draggedIngredient() { return renderedIngredient; }

    private DraggedIngredient carryDraggedIngredient() {
        if (!draggingItem || !isIngredient(selected)
                || minecraft == null || minecraft.player == null) return null;
        pointerX = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth();
        pointerY = minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
        if (pointerY >= barY()) { dragMotion = null; return null; }
        ItemStack stack = selected.find(minecraft.player.getInventory());
        if (stack.isEmpty()) return null;
        return carryItem(stack, dropPoint(pointerX, pointerY));
    }

    private DraggedIngredient carryItem(ItemStack stack, Vec3 target) {
        Vec3 carried = moveCarriedItem(target);
        return new DraggedIngredient(stack.copyWithCount(1), carried, dragMotion.velocity());
    }

    private Vec3 moveCarriedItem(Vec3 target) {
        long now = System.nanoTime();
        if (dragMotion == null) {
            dragMotion = new SpringMotion(target, 11);
            dragFrame = now;
        }
        Vec3 carried = dragMotion.update(target, Math.clamp((now - dragFrame) / 1e9, 0, 0.05));
        dragFrame = now;
        return carried;
    }

    Vec3 dragLanding() {
        if (!draggingItem || !isIngredient(selected) || waterLevel() == 0 || !overCauldron(pointerX, pointerY)) return null;
        BrewingCauldron current = brew();
        if (current != null && !current.canAddIngredients()) return null;
        Vec3 hit = pointOnPlane(pointerX, pointerY, liquidPlane()).subtract(Vec3.atLowerCornerOf(pos));
        return new Vec3(Math.clamp(hit.x, 0.24, 0.76), hit.y, Math.clamp(hit.z, 0.24, 0.76));
    }

    private boolean canPourBucket() {
        BrewingCauldron current = brew();
        return selected == BrewingAction.WATER_BUCKET && count(selected) > 0 && waterLevel() < 3
                && (current == null || current.stage() == 0 && !current.pouring() && !current.unsealedBottle());
    }

    private Vec3 bucketTarget(double x, double y) {
        Vec3 hit = pointOnPlane(x, y, pos.getY() + BucketVisual.CENTER_HEIGHT).subtract(Vec3.atLowerCornerOf(pos));
        return BucketVisual.targetFromCenter(hit, cameraAngle());
    }

    private BucketVisual.Pose pendingBucket;
    private BucketVisual.Pose heldBucket;
    private long pendingBucketAt = Long.MIN_VALUE;

    BucketVisual.Pose bucketPreview() {
        if (pendingBucket != null) {
            if (waterLevel() == 3 || minecraft.level.getGameTime() - pendingBucketAt > 10 || draggingItem) {
                pendingBucket = null;
            } else {
                return pendingBucket;
            }
        }
        return draggingItem && canPourBucket() && pointerY < barY() ? heldBucket : null;
    }

    void updateBucketPreview() {
        if (!draggingItem || selected != BrewingAction.WATER_BUCKET) return;
        if (!canPourBucket() || pointerY >= barY()) {
            heldBucket = null;
            dragMotion = null;
            return;
        }
        Vec3 hit = moveCarriedItem(bucketTarget(pointerX, pointerY));
        heldBucket = BucketVisual.preview(hit, cameraAngle(), overCauldron(pointerX, pointerY));
    }

    record BottlePreview(BottleVisual.Vial vial, boolean aimed) {}

    private BottleVisual.Vial pendingBottle;
    private long pendingBottleAt;

    private BottleVisual.Vial pendingBottle(BrewingCauldron current) {
        if (pendingBottle != null && (current == null || current.unsealedBottle()
                || !current.ready() || minecraft.level.getGameTime() - pendingBottleAt >= 20)) {
            pendingBottle = null;
        }
        return pendingBottle;
    }

    private boolean canFillBottle(BrewingCauldron current) {
        return current != null && current.stage() == 2 && current.ready() && !current.unsealedBottle()
                && !current.pouring() && waterLevel() > 0 && count(BrewingAction.BOTTLE) > 0;
    }

    private Vec3 bottleAim(double x, double y) {
        // Keep the last portion targetable through the opening, above the near wall.
        return pointOnPlane(x, y, Math.max(liquidPlane(), pos.getY() + 0.77)).subtract(Vec3.atLowerCornerOf(pos));
    }

    BottlePreview bottlePreview() {
        if (!draggingItem && pendingBottle == null) return null;
        BrewingCauldron current = brew();
        var pending = pendingBottle(current);
        if (pending != null) return new BottlePreview(pending, true);
        if (!draggingItem || selected != BrewingAction.BOTTLE || pointerY >= barY() || !canFillBottle(current)) return null;

        Vec3 hit = bottleAim(pointerX, pointerY);
        Vec3 target = new Vec3(Math.clamp(hit.x, 0.13, 0.87), hit.y, Math.clamp(hit.z, 0.13, 0.87));
        float angle = Math.round(cameraAngle());
        var preview = BottleVisual.scoopPreview(target.x, target.z, angle);
        float approach = BrewLiquid.smooth(1 - (float)(hit.distanceTo(target) / 0.20))
                * BrewLiquid.smooth((float)((barY() - pointerY) / 12));
        Vec3 mouth = pointOnPlane(pointerX, pointerY, pos.getY() + BottleVisual.CARRY_HEIGHT)
                .subtract(Vec3.atLowerCornerOf(pos));
        return new BottlePreview(BottleVisual.carry(mouth, preview, approach), insideCauldron(hit) && pointerY < barY() - 12);
    }

    public double focusFov(double normalFov) {
        double aspect = width > 0 && height > 0 ? (double)width / height : 16.0 / 9;
        double stationFov = StationCamera.framingFov(1.76, 1.0, frameDistance, aspect, 44);
        focusFov = normalFov + (stationFov - normalFov) * cameraBlend();
        return focusFov;
    }

    public void frameDistance(double distance) { frameDistance = Math.max(0.35, distance); }

    public double cameraBlend() {
        return cameraTransition.amount(now());
    }

    private static StirringFocus exiting;
    private static double now() { return System.nanoTime() / 1e9; }

    public static StirringFocus cameraFocus() {
        StirringFocus current = current();
        if (current != null) return current;
        if (exiting != null && (exiting.cameraBlend() <= 0 || Minecraft.getInstance().level == null)) exiting = null;
        return exiting;
    }

    @Override
    public void removed() {
        releaseSpoon();
        cameraTransition.focus(false, now());
        exiting = this;
        super.removed();
    }

    public static StirringFocus current() {
        return Minecraft.getInstance().screen instanceof StirringFocus focus ? focus : null;
    }

    @Override
    protected void init() {
        refreshHotbar();
        boolean focused = grimoireSearch != null && grimoireSearch.isFocused();
        grimoireSearch = new EditBox(font, 0, 0, 160, 16, Component.translatable("grimoire.immersive_alchemy.search"));
        grimoireSearch.setMaxLength(80);
        grimoireSearch.setValue(grimoire.search());
        grimoireSearch.setResponder(grimoire::search);
        grimoireSearch.setFocused(focused);
    }

    @Override
    public void tick() {
        if (minecraft == null || minecraft.player == null || minecraft.level == null
                || !minecraft.player.canInteractWithBlock(pos, 0)
                || !BrewingCauldronBlock.isStation(minecraft.level.getBlockState(pos))) {
            onClose();
            return;
        }
        refreshHotbar();
        BrewingCauldron current = brew();
        if (current == null || !current.extractionReady()) {
            selectedEssence = "";
            selectedExtraction = null;
        }
        if (current == null || current.pourStarted() != corkTarget) {
            corkHeld = false;
            sealSentAt = Long.MIN_VALUE;
            corkReturnAt = Double.NEGATIVE_INFINITY;
        } else if (!current.unsealedBottle()) {
            corkHeld = false;
        } else if (requestedSeal(current.pourStarted()) && minecraft.level.getGameTime() - sealSentAt > 40) {
            corkReturnAt = bottleTime(current);
            corkPosition = BottleVisual.hover(current.toolAngle(), corkReturnAt, current.pourStarted()).entry();
            sealSentAt = Long.MIN_VALUE;
        }
        if (!canStir()) spoonGrip.clear();
        if (spoonGrip.held() && visibleSpoon != null) {
            long tick = minecraft.level.getGameTime();
            Vec3 tip = visibleSpoon.bowl().subtract(Vec3.atCenterOf(pos));
            if ((lastStirSent == Long.MIN_VALUE || tick - lastStirSent >= 2)
                    && Math.hypot(tip.x - sentX, tip.z - sentZ) >= 0.012) {
                sendStir((float)tip.x, (float)tip.z, true);
                lastStirSent = tick;
            }
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        pointerX = mouseX;
        pointerY = mouseY;
        HotbarLayout layout = hotbar();
        int top = layout.y();
        int hovered = layout.slotAt(mouseX, mouseY);
        int start = barStart();
        for (int i = 0; i < barCapacity(); i++) {
            BrewingAction action = visible.get(start + i);
            int x = layout.x(i);
            int raised = i == hovered && !draggingItem ? 2 : 0;
            int count = hotbarCounts.getOrDefault(action, 0);
            graphics.fill(x, top - raised, x + SLOT - 2, top + SLOT - 2 - raised, action.equals(selected) ? 0xd8b89a67 : 0x88342d2b);
            graphics.fill(x + 1, top + 1 - raised, x + SLOT - 3, top + SLOT - 3 - raised, 0xc71b1818);
            renderIcon(graphics, action, x + 2, top + 2 - raised);
            if (count > 1) {
                String amount = Integer.toString(count);
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.drawString(font, amount, x + SLOT - 3 - font.width(amount), top + 11 - raised, 0xffe8dfd3);
                graphics.pose().popPose();
            }
        }

        BrewingCauldron current = brew();
        if (current != null && current.unsealedBottle()) {
            if (!visible.isEmpty() && current.canPurifyBottle())
                graphics.drawCenteredString(font, Component.translatable("screen.immersive_alchemy.purification_hint"),
                        width / 2, top - 14, 0xffe7d8ba);
        } else if ((current == null || current.stage() == 0) && visible.stream().noneMatch(BrewingAction::isIngredient)) {
            graphics.drawCenteredString(font, Component.translatable("screen.immersive_alchemy.no_brew_ready_ingredients"),
                    width / 2, top - 14, 0xffe7d8ba);
        }
        if (draggingItem && selected != null && (!isIngredient(selected) || mouseY >= barY()) && count(selected) > 0 && bottlePreview() == null && bucketPreview() == null) renderIcon(graphics, selected, mouseX + 6, mouseY + 5);
        if (!draggingItem && hovered >= 0 && hovered < barCapacity()) {
            BrewingAction action = visible.get(start + hovered);
            if (action.isExtract()) graphics.renderTooltip(font, action.icon(), mouseX, mouseY);
            else if (action.isIngredient()) renderIngredientTooltip(graphics, action, mouseX, mouseY);
        }
        renderRecipeControls(graphics, mouseX, mouseY);
        renderExtractionChoices(graphics, mouseX, mouseY);
    }

    private void renderRecipeControls(GuiGraphics graphics, int x, int y) {
        if (!bookHoverAllowed() || searchCursor() >= 0) return;
        var ray = pointerRay(x, y);
        var search = grimoire.searchAt(ray);
        if (search != GrimoireVisual.SearchHit.NONE) {
            if (search == GrimoireVisual.SearchHit.LATCH)
                graphics.renderTooltip(font, Component.translatable("grimoire.immersive_alchemy.search"), x, y);
            return;
        }
        Component catalog = grimoire.catalogTooltip(ray);
        if (catalog != null) {
            graphics.renderTooltip(font, catalog, x, y);
            return;
        }
        if (grimoire.recipeAt(ray) == null) {
            BrewingCauldron current = brew();
            if (current != null && current.essenceBatch() && current.ready()
                    && !current.pouring() && waterLevel() > 0 && overCauldron(x, y)) {
                Component name = current.extractionReady() || current.bottledEssence() != null
                        ? Component.translatable("item.immersive_alchemy.essence_extract") : current.resultStack().getHoverName();
                graphics.renderTooltip(font, name, x, y);
            }
            return;
        }
        var bookmark = grimoire.bookmarkAt(ray);
        if (bookmark != null) {
            graphics.renderTooltip(font, Component.translatable(bookmark.notes().bookmarked()
                    ? "grimoire.immersive_alchemy.remove_bookmark" : "grimoire.immersive_alchemy.add_bookmark"), x, y);
        } else if (grimoire.renameAt(ray) != null) {
            graphics.renderTooltip(font, Component.translatable("grimoire.immersive_alchemy.rename_hint"), x, y);
        } else {
            ItemStack stack = grimoire.recipeStackAt(ray);
            if (!stack.isEmpty()) graphics.renderTooltip(font, stack, x, y);
        }
    }

    private void renderIngredientTooltip(GuiGraphics graphics, BrewingAction action, int mouseX, int mouseY) {
        if (minecraft.player == null) return;
        ItemStack stack = action.find(minecraft.player.getInventory());
        if (stack.isEmpty()) return;

        var discovery = researchedIngredients.stream()
                .filter(entry -> entry.item().equals(action.id()) && !entry.preparation().isEmpty())
                .findFirst().orElse(null);
        List<Component> lines = new ArrayList<>(getTooltipFromItem(minecraft, stack));
        if (lines.isEmpty()) lines.add(stack.getHoverName());
        int nextLine = 1;
        if (discovery == null || discovery.elements().isEmpty()) {
            lines.add(nextLine, Component.literal("?"));
        } else {
            for (var essence : discovery.elements()) {
                Component name = EssenceExtract.name(ResourceLocation.parse(essence.name()));
                lines.add(nextLine++, GrimoireVisual.essenceLabel(name, essence.amount()));
            }
        }
        ClientPresentation.renderTooltip(graphics, font, lines, stack, mouseX, mouseY);
    }

    private GrimoireDiscoveries.IngredientDiscovery knownExtraction() {
        BrewingCauldron current = brew();
        if (current == null || !current.extractionReady()) return null;
        var discovery = current.extractDiscovery();
        return researchedIngredients.contains(discovery) ? discovery : null;
    }

    private int extractionChoice(double x, double y, int count) {
        int left = width / 2 - count * 11;
        int top = barY() - 29;
        return y >= top && y < top + 20 && x >= left && x < left + count * 22 ? (int)(x - left) / 22 : -1;
    }

    private void renderExtractionChoices(GuiGraphics graphics, int mouseX, int mouseY) {
        var discovery = knownExtraction();
        int top = barY() - 29;
        if (discovery != null) {
            var effects = discovery.elements();
            int left = width / 2 - effects.size() * 11;
            String chosen = discovery.equals(selectedExtraction) ? selectedEssence : brew().primaryEssence().toString();
            for (var essence : effects) {
                var effect = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(essence.name()));
                graphics.fill(left, top, left + 20, top + 20, essence.name().equals(chosen) ? 0xd8b89a67 : 0xe71b1818);
                if (effect.isPresent()) graphics.blit(left + 1, top + 1, 0, 18, 18, minecraft.getMobEffectTextures().get(effect.get()));
                left += 22;
            }
            int hovered = extractionChoice(mouseX, mouseY, effects.size());
            if (!draggingItem && hovered >= 0) graphics.renderTooltip(font,
                    EssenceExtract.name(ResourceLocation.parse(effects.get(hovered).name())), mouseX, mouseY);
        }
    }

    private boolean overVial(double x, double y, BrewingCauldron current) {
        var vial = BottleVisual.hover(current.toolAngle(), bottleTime(current), current.pourStarted());
        Vec3 origin = Vec3.atLowerCornerOf(pos);
        Vec3 base = origin.add(vial.base()).add(vial.axis().scale(0.06));
        return y < barY() && pointerRay(x, y).grabSegment(base, origin.add(vial.mouth()), 0.13).isPresent();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (recipeNameEdit != null) {
            if (button == 0) grimoire.positionNameCursor(pointerRay(x, y), recipeNameEdit, hasShiftDown());
            else if (button == 1) recipeNameEdit = null;
            return true;
        }
        if (button == 1) {
            onClose();
            return true;
        }
        if (button != 0) return false;
        pointerX = x;
        pointerY = y;
        int slot = hoveredSlot(x, y);
        if (bookHoverAllowed() && slot < 0) {
            PointerRay ray = pointerRay(x, y);
            var search = grimoire.searchAt(ray);
            if (search != GrimoireVisual.SearchHit.NONE) {
                if (search == GrimoireVisual.SearchHit.CLEAR) grimoireSearch.setValue("");
                focusSearch(true);
                return true;
            }
            var bookmark = grimoire.bookmarkAt(ray);
            if (bookmark != null) {
                focusSearch(false);
                toggleBookmark(bookmark);
                return true;
            }
            var recipe = grimoire.renameAt(ray);
            if (recipe != null) {
                focusSearch(false);
                recipeNameEdit = new RecipeNameEdit(minecraft, recipe);
                return true;
            }
        }
        focusSearch(false);
        var discovery = knownExtraction();
        if (discovery != null && !spoonGrip.held() && !corkHeld) {
            int choice = extractionChoice(x, y, discovery.elements().size());
            if (choice >= 0) {
                selectedExtraction = discovery;
                selectedEssence = discovery.elements().get(choice).name();
                return true;
            }
        }
        BrewingCauldron current = brew();
        if (current != null && current.unsealedBottle() && slot >= 0) {
            BrewingAction action = visible.get(slot);
            if (action.isExtract() && current.canPurifyBottle() && sealSentAt == Long.MIN_VALUE) {
                selected = action;
                draggingItem = true;
                extractTarget = current.pourStarted();
            }
            return true;
        }
        if (!spoonGrip.held() && !corkHeld
                && grimoire.click(pointerRay(x, y))) return true;
        if (current != null && current.unsealedBottle() && !current.pouring()) {
            if (sealSentAt == Long.MIN_VALUE) grabCork(x, y, current);
            return true;
        }
        if (spoonGrip.latched()) {
            releaseSpoon();
            if (hoveredSlot(x, y) < 0 && (current == null || !current.ready())) return true;
        }
        if (slot >= 0) {
            selected = visible.get(slot);
            draggingItem = true;
            dragMotion = null;
            heldBucket = null;
            return true;
        }
        if (canStir() && hitsSpoon(x, y)) {
            startStirring(x, y, true);
            return true;
        }
        if (!overCauldron(x, y)) return false;
        if (selected == BrewingAction.SPOON && canStir()) {
            startStirring(x, y, false);
        } else {
            useSelected(x, y);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dragX, double dragY) {
        if (button != 0) return false;
        pointerX = x;
        pointerY = y;
        if (corkHeld) {
            BrewingCauldron current = brew();
            if (current != null) moveCork(x, y, current);
            return true;
        }
        if (draggingItem) {
            if (selected == BrewingAction.SPOON && canStir() && overCauldron(x, y)) {
                draggingItem = false;
                startStirring(x, y, false);
            }
            return true;
        }
        return spoonGrip.held();
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button != 0) return false;
        if (corkHeld) {
            BrewingCauldron current = brew();
            if (current != null && current.unsealedBottle() && current.pourStarted() == corkTarget) {
                moveCork(x, y, current);
                double time = bottleTime(current);
                var vial = BottleVisual.hover(current.toolAngle(), time, current.pourStarted());
                if (corkPosition.distanceTo(vial.mouth()) < BottleVisual.CORK_REACH) {
                    sealSentAt = minecraft.level.getGameTime();
                    BrewingNetwork.sendToServer(new BrewingNetwork.Seal(pos, corkTarget));
                } else {
                    corkPosition = corkPosition(vial, time);
                    corkReturnAt = time;
                }
            }
            corkHeld = false;
            return true;
        }
        if (draggingItem && selected != null && selected.isExtract()) {
            BrewingCauldron current = brew();
            if (current != null && current.canPurifyBottle() && current.pourStarted() == extractTarget && overVial(x, y, current))
                BrewingNetwork.sendToServer(new BrewingNetwork.Purify(pos, extractTarget, selected.extractEffect()));
        } else if (draggingItem && overCauldron(x, y)) useSelected(x, y);
        if (spoonGrip.held() && !spoonGrip.latched()
                && !spoonGrip.release(x, y, System.nanoTime(), latchAllowed)) {
            finishSpoon();
        }
        draggingItem = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (recipeNameEdit != null || draggingItem) return true;
        if (!spoonGrip.held() && scrollY != 0 && grimoire.scroll(pointerRay(x, y), scrollY)) return true;
        if (grimoireSearch.isFocused()) return true;
        if (scrollY != 0 && !spoonGrip.held() && !visible.isEmpty()) {
            int index = selected == null ? 0 : visible.indexOf(selected);
            selected = visible.get(Math.floorMod(index + (scrollY > 0 ? -1 : 1), visible.size()));
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (recipeNameEdit != null) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                var recipe = grimoire.recipeForRename(recipeNameEdit.key);
                if (recipe != null) BrewingNetwork.sendToServer(new BrewingNetwork.RecipeEdit(recipe.key(),
                        new GrimoireDiscoveries.RecipeNotes(recipeNameEdit.value, recipe.notes().bookmarked())));
                recipeNameEdit = null;
            } else if (key == GLFW.GLFW_KEY_ESCAPE) {
                recipeNameEdit = null;
            } else recipeNameEdit.input.keyPressed(key);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && grimoire.searchOpen()) {
            focusSearch(false);
            return true;
        }
        if (grimoireSearch.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                grimoireSearch.setFocused(false);
            } else grimoireSearch.keyPressed(key, scanCode, modifiers);
            return true;
        }
        if (key == GLFW.GLFW_KEY_F && hasControlDown() && bookHoverAllowed() && grimoire.searchAvailable()) {
            focusSearch(true);
            return true;
        }
        int slot = key - GLFW.GLFW_KEY_1;
        if (slot >= 0 && slot < Math.min(9, barCapacity()) && !spoonGrip.held() && !draggingItem) {
            selected = visible.get(barStart() + slot);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    private void focusSearch(boolean open) {
        grimoire.setSearchOpen(open);
        grimoireSearch.setFocused(open);
    }

    private void toggleBookmark(GrimoireDiscoveries.Discovery recipe) {
        BrewingNetwork.sendToServer(new BrewingNetwork.RecipeEdit(recipe.key(),
                new GrimoireDiscoveries.RecipeNotes(recipe.notes().name(), !recipe.notes().bookmarked())));
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (recipeNameEdit != null) {
            recipeNameEdit.input.charTyped(codePoint);
            return true;
        }
        if (grimoireSearch.isFocused()) {
            grimoireSearch.charTyped(codePoint, modifiers);
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    int searchCursor() {
        return grimoireSearch != null && grimoireSearch.isFocused() ? grimoireSearch.getCursorPosition() : -1;
    }

    RecipeNameEdit recipeNameEdit() { return recipeNameEdit; }

    static final class RecipeNameEdit {
        final String key;
        final TextFieldHelper input;
        String value;
        int firstVisible;

        RecipeNameEdit(Minecraft minecraft, GrimoireDiscoveries.Discovery recipe) {
            key = recipe.key();
            value = recipe.notes().name();
            input = new TextFieldHelper(() -> value, text -> value = text,
                    () -> StringUtil.filterText(TextFieldHelper.getClipboardContents(minecraft)),
                    TextFieldHelper.createClipboardSetter(minecraft), text -> text.length() <= 40);
            input.selectAll();
        }
    }

    boolean bookHoverAllowed() {
        return recipeNameEdit == null && !draggingItem && !spoonGrip.held() && !corkHeld;
    }

    enum HoverTarget { NONE, STICK, CORK, VIAL }

    HoverTarget hoverTarget(BrewingCauldron current, UtensilPose spoon, BottleVisual.Vial vial, double time) {
        if (recipeNameEdit != null || searchCursor() >= 0 || pointerY >= barY() || spoonGrip.held()) return HoverTarget.NONE;
        PointerRay ray = grimoirePointer();
        if (grimoire.pointsAtBook(ray)) return HoverTarget.NONE;
        if (current.unsealedBottle() && !current.pouring() && sealSentAt == Long.MIN_VALUE) {
            if (corkHeld) {
                return corkPosition.distanceTo(vial.mouth()) < BottleVisual.CORK_REACH ? HoverTarget.VIAL : HoverTarget.NONE;
            }
            if (!draggingItem && corkHit(ray, vial, corkPosition(vial, time)) != null) return HoverTarget.CORK;
            if (overVial(pointerX, pointerY, current)) {
                boolean matchingExtract = draggingItem ? selected != null && selected.isExtract()
                        && current.canPurifyBottleWith(selected.extractEffect())
                        : visible.stream().anyMatch(action -> action.isExtract() && current.canPurifyBottleWith(action.extractEffect()));
                if (matchingExtract) return HoverTarget.VIAL;
            }
        } else if (!draggingItem && spoon != null && canStir() && spoon.stickAnchor(ray, liquidPlane()) != null) {
            return HoverTarget.STICK;
        }
        return HoverTarget.NONE;
    }

    private void startStirring(double x, double y, boolean modelGrab) {
        spoonGrip.begin(x, y, System.nanoTime());
        latchAllowed = modelGrab;
        gripAnchor = new Vec3(0, 12.5 / 16.0 * 1.4, 0);

        desiredSpoon = visibleSpoon;
        spoonResistance = 0;
        if (modelGrab && visibleSpoon != null) {
            Vec3 anchor = visibleSpoon.stickAnchor(pointerRay(x, y), liquidPlane());
            if (anchor != null) gripAnchor = anchor;
        }
        updateSpoon(x, y);
        if (visibleSpoon != null) {
            Vec3 tip = visibleSpoon.bowl().subtract(Vec3.atCenterOf(pos));
            sendStir((float)tip.x, (float)tip.z, false);
        }
        lastStirSent = minecraft.level.getGameTime();
    }

    private void releaseSpoon() {
        if (spoonGrip.held()) finishSpoon();
    }

    private void finishSpoon() {
        if (visibleSpoon != null && minecraft != null && minecraft.getConnection() != null) {
            Vec3 tip = visibleSpoon.bowl().subtract(Vec3.atCenterOf(pos));
            sendStir((float)tip.x, (float)tip.z, false);
        }

        spoonGrip.clear();
    }

    void updatePointer() {
        pointerX = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth();
        pointerY = minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
        if (spoonGrip.held()) updateSpoon(pointerX, pointerY);
    }
    private void sendStir(float x, float z, boolean advance) {
        sentX = x;
        sentZ = z;
        BrewingNetwork.sendToServer(new BrewingNetwork.Stir(pos, Math.round(x * 100), Math.round(z * 100), advance));
    }

    private void useSelected(double x, double y) {
        if (selected == null || selected.isExtract()) return;
        BrewingCauldron current = brew();
        if (isIngredient(selected) && current != null && !current.canAddIngredients()) return;
        if (selected == BrewingAction.BOTTLE) {
            if (draggingItem && canFillBottle(current) && pendingBottle(current) == null) {
                Vec3 hit = bottleAim(x, y);
                int angle = Math.round(cameraAngle());
                int landX = (int)Math.round(hit.x * 100), landZ = (int)Math.round(hit.z * 100);
                pendingBottle = BottleVisual.scoopPreview(landX / 100f, landZ / 100f, angle);
                pendingBottleAt = minecraft.level.getGameTime();
                BrewingNetwork.sendToServer(new BrewingNetwork.Fill(pos, angle, landX, landZ,
                        selectedExtraction != null && selectedExtraction.equals(knownExtraction()) ? selectedEssence : ""));
            }
            return;
        }
        if (selected == BrewingAction.WATER_BUCKET && !canPourBucket()) return;
        if (count(selected) > 0 && (current == null || !current.pouring())) {
            Vec3 drop = isIngredient(selected) ? (draggingItem && dragMotion != null ? dragMotion.position() : dropPoint(x, y)) : Vec3.atCenterOf(pos);
            Vec3 landing = isIngredient(selected) ? pointOnPlane(x, y, liquidPlane()) : Vec3.atCenterOf(pos);
            if (selected == BrewingAction.WATER_BUCKET) {
                Vec3 target = draggingItem && heldBucket != null && heldBucket.tilt() > 0
                        ? heldBucket.lip() : bucketTarget(x, y);
                landing = Vec3.atLowerCornerOf(pos).add(target);
                // Hold the released bucket in place until the authoritative fill arrives.
                pendingBucket = BucketVisual.preview(target, cameraAngle(), true);
                pendingBucketAt = minecraft.level.getGameTime();
            }
            BrewingNetwork.sendToServer(new BrewingNetwork.Use(pos, selected.id(),
                    (int)Math.round((drop.x - pos.getX()) * 100), (int)Math.round((drop.z - pos.getZ()) * 100),
                    (int)Math.round((landing.x - pos.getX()) * 100), (int)Math.round((landing.z - pos.getZ()) * 100)));
        }
    }

    private static boolean isIngredient(BrewingAction action) {
        return action != null && action.isIngredient();
    }

    private boolean hitsSpoon(double x, double y) {
        PointerRay pointer = pointerRay(x, y);
        return visibleSpoon != null && visibleSpoon.stickAnchor(pointer, liquidPlane()) != null;
    }

    private void refreshHotbar() {
        if (minecraft == null || minecraft.player == null) return;
        var inventory = minecraft.player.getInventory();
        var counts = new LinkedHashMap<BrewingAction, Integer>();
        BrewingCauldron current = brew();
        if (current != null && current.unsealedBottle()) {
            if (current.canPurifyBottle()) {
                for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                    ItemStack stack = inventory.getItem(slot);
                    ResourceLocation effect = EssenceExtract.effect(stack);
                    if (effect != null) counts.merge(BrewingAction.extract(effect), stack.getCount(), Integer::sum);
                }
            }
        } else {
            var ingredientCounts = new HashMap<String, Integer>();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.isEmpty()) ingredientCounts.merge(AlchemyDefinitions.id(stack.getItem()), stack.getCount(), Integer::sum);
            }
            for (BrewingAction action : actions) {
                if (action == BrewingAction.SPOON && current != null && current.hasSpoon()) continue;
                int count = action.isIngredient() ? ingredientCounts.getOrDefault(action.id(), 0) : action.count(inventory);
                if (count > 0) counts.put(action, count);
            }
        }
        hotbarCounts = counts;
        List<BrewingAction> supplies = List.copyOf(counts.keySet());
        if (supplies.equals(visible)) return;
        int previousSlot = selected == null ? 0 : Math.max(0, visible.indexOf(selected));
        visible = supplies;
        if (selected == null || !visible.contains(selected)) {
            selected = visible.isEmpty() ? null : visible.get(Math.min(previousSlot, visible.size() - 1));
            draggingItem = false;
        }
    }

    private static void renderIcon(GuiGraphics graphics, BrewingAction action, int x, int y) {
        if (action == BrewingAction.SPOON) {
            graphics.blit(SPOON_ICON, x, y, 0, 0, 16, 16, 16, 16);
        } else {
            graphics.renderItem(action.icon(), x, y);
        }
    }

    private BrewingCauldron brew() {
        return minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof BrewingCauldron brew ? brew : null;
    }

    private boolean canStir() {
        BrewingCauldron current = brew();
        return current != null && current.hasSpoon() && !current.ready() && current.stage() != 3 && !current.pouring() && !current.unsealedBottle() && waterLevel() > 0;
    }
    private int waterLevel() { return minecraft == null || minecraft.level == null ? 0 : BrewingCauldronBlock.waterLevel(minecraft.level.getBlockState(pos)); }
    private int count(BrewingAction action) { return minecraft != null && minecraft.player != null ? action.count(minecraft.player.getInventory()) : 0; }

    private int barCapacity() { return Math.min(visible.size(), Math.max(1, (width - 12) / SLOT)); }
    private int barStart() {
        return barStart(visible, selected, barCapacity());
    }
    static int barStart(List<BrewingAction> supplies, BrewingAction selection, int capacity) {
        int current = selection == null ? 0 : Math.max(0, supplies.indexOf(selection));
        return Math.clamp(current - capacity / 2, 0, Math.max(0, supplies.size() - capacity));
    }
    private HotbarLayout hotbar() { return new HotbarLayout(width, height, barCapacity(), SLOT, 7); }
    private int barY() { return hotbar().y(); }
    private int hoveredSlot(double x, double y) {
        int slot = hotbar().slotAt(x, y);
        return slot < 0 ? -1 : barStart() + slot;
    }
    private boolean overCauldron(double x, double y) {
        if (selected == BrewingAction.WATER_BUCKET) {
            Vec3 lip = bucketTarget(x, y);
            Vec3 rim = pointOnPlane(x, y, pos.getY() + 1).subtract(Vec3.atLowerCornerOf(pos));
            return y < barY() - 12 && (insideCauldron(lip) || insideCauldron(rim));
        }
        if (selected == BrewingAction.BOTTLE) return y < barY() - 12 && insideCauldron(bottleAim(x, y));
        if (isIngredient(selected)) {
            Vec3 hit = pointOnPlane(x, y, liquidPlane()).subtract(Vec3.atLowerCornerOf(pos));
            return y < barY() - 12 && insideCauldron(hit);
        }
        double radius = Math.min(width, height) * 0.36;
        return y < barY() - 18 && Math.hypot(x - width / 2.0, (y - height / 2.0) * 1.25) < radius;
    }

    private static boolean insideCauldron(Vec3 hit) {
        return hit.x >= 0.13 && hit.x <= 0.87 && hit.z >= 0.13 && hit.z <= 0.87;
    }

    private void updateSpoon(double x, double y) {
        desiredSpoon = UtensilPose.held(pos, pointerRay(x, y), gripAnchor, desiredSpoon, spoonResistance);
        Vec3 tip = desiredSpoon.bowl().subtract(Vec3.atCenterOf(pos));
        targetX = (float)tip.x;
        targetZ = (float)tip.z;
    }
    private double liquidPlane() { return pos.getY() + BrewLiquid.levelHeight(waterLevel()); }


    private Vec3 dropPoint(double x, double y) {
        return pointOnPlane(x, y, liquidPlane() + 0.48);
    }

    private PointerRay pointerRay(double x, double y) {
        if (renderProjection != null && renderView != null && width > 0 && height > 0) {
            return PointerRay.fromRenderMatrices(renderCamera, renderView, renderProjection, x, y, width, height);
        }
        Camera camera = minecraft.gameRenderer.getMainCamera();
        return PointerRay.fromViewport(camera.getPosition(), new Vec3(camera.getLookVector()),
                new Vec3(camera.getLeftVector()), new Vec3(camera.getUpVector()), x, y, width, height, focusFov);
    }

    private Vec3 ray(double x, double y) { return pointerRay(x, y).direction(); }

    private Vec3 pointOnPlane(double x, double y, double planeHeight) {
        PointerRay ray = pointerRay(x, y);
        return ray.intersectPlane(new Vec3(0, planeHeight, 0), new Vec3(0, 1, 0))
                .filter(hit -> hit.distanceTo(ray.origin()) < 5)
                .orElseGet(() -> ray.origin().add(ray.direction().scale(2)));
    }
}
