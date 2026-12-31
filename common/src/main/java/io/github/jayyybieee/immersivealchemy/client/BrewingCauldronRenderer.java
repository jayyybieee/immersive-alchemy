package io.github.jayyybieee.immersivealchemy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.math.Axis;
import io.github.jayyybieee.immersivealchemy.BrewingCauldron;
import io.github.jayyybieee.immersivealchemy.BrewingCauldronBlock;
import io.github.jayyybieee.immersivealchemy.EssenceExtract;
import io.github.jayyybieee.styxlib.api.ItemFlight;
import io.github.jayyybieee.styxlib.api.LiquidCurrent;
import io.github.jayyybieee.styxlib.api.LiquidPigments;
import io.github.jayyybieee.styxlib.api.SpringMotion;
import net.minecraft.util.Mth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public final class BrewingCauldronRenderer implements BlockEntityRenderer<BrewingCauldron> {
    private static final MultiBufferSource.BufferSource EFFECT_BUFFER = MultiBufferSource.immediate(new BufferBuilder(32_768));
    private static final List<ReactionDraw> REACTIONS = new ArrayList<>();
    private static final List<AtmosphereDraw> ATMOSPHERE = new ArrayList<>();
    private static final List<LevitationDraw> LEVITATION = new ArrayList<>();
    private static final List<PurificationDraw> PURIFICATIONS = new ArrayList<>();
    private static ShadowDraw liquidShadow;

    private record ReactionDraw(Vec3 origin, long seed, float x, float y, float z, double age, int color,
                                IngredientReactions.Reaction profile, boolean heated, int light) {}
    private record AtmosphereDraw(Vec3 origin, long seed, double time, float height, float progress,
                                  boolean ready, double readyAge, boolean mixed, PotionReactions.Plan finish, boolean heated, int light) {}

    private record LevitationDraw(Vec3 origin, Vec3 base, double time, float strength, float arrival, int color) {}
    private record PurificationDraw(Vec3 mouth, double age, int color) {}

    private record ShadowDraw(Vec3 origin, CauldronSurface surface, float height, float gap, int light,
                              Consumer<MultiBufferSource> caster) {}

    private static final MultiBufferSource.BufferSource DRAG_BUFFER = MultiBufferSource.immediate(new BufferBuilder(16_384));
    private static final Map<Level, Map<BlockPos, Visuals>> WORLD_VISUALS = new WeakHashMap<>();

    private static Map<BlockPos, Visuals> visuals(Level level) {
        return WORLD_VISUALS.computeIfAbsent(level, ignored -> new LinkedHashMap<>(128, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<BlockPos, Visuals> eldest) {
                return size() > 128;
            }
        });
    }

    public BrewingCauldronRenderer(BlockEntityRendererProvider.Context context) {}

    static int extractColor(ItemStack stack, int tint) {
        if (tint != 0) return -1;
        var effect = EssenceExtract.effect(stack);
        if (effect == null) return -1;
        return BuiltInRegistries.MOB_EFFECT.getOptional(effect)
                .map(holder -> 0xff000000 | holder.getColor()).orElse(-1);
    }

    static void renderDraggedIngredient(Camera camera, PoseStack worldPose, float partialTick) {
        StirringFocus focus = StirringFocus.current();
        if (focus == null) return;
        focus.updatePointer();
        focus.updateBucketPreview();
        Minecraft client = Minecraft.getInstance();
        if (client.level != null) {
            int light = LevelRenderer.getLightColor(client.level, focus.pos().above());
            focus.grimoire().render(focus, camera.getPosition(), worldPose, DRAG_BUFFER,
                    light, (double) client.level.getGameTime() + partialTick);
            DRAG_BUFFER.endBatch();
        }
        BucketVisual.Pose bucketPreview = focus.bucketPreview();
        if (bucketPreview != null && client.level != null) {
            PoseStack pose = worldPose;
            Vec3 relative = Vec3.atLowerCornerOf(focus.pos()).subtract(camera.getPosition());
            pose.pushPose();
            pose.translate(relative.x, relative.y, relative.z);
            BucketVisual.render(pose, DRAG_BUFFER, LevelRenderer.getLightColor(client.level, focus.pos().above()), bucketPreview, 1);
            pose.popPose();
            DRAG_BUFFER.endBatch();
        }
        StirringFocus.DraggedIngredient dragged = focus.draggedIngredient();
        if (dragged == null) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        Vec3 relative = dragged.position().subtract(camera.getPosition());
        PoseStack pose = worldPose;
        MultiBufferSource.BufferSource buffers = DRAG_BUFFER;
        pose.pushPose();
        pose.translate(relative.x, relative.y, relative.z);
        carriedItemPose(pose, camera, dragged);
        renderItem(dragged.stack(), pose, buffers, LevelRenderer.getLightColor(minecraft.level, focus.pos().above()));
        pose.popPose();
        buffers.endBatch();
    }

    private static void carriedItemPose(PoseStack pose, Camera camera, StirringFocus.DraggedIngredient dragged) {
        pose.mulPose(camera.rotation());
        double lateral = dragged.velocity().dot(new Vec3(camera.getLeftVector()));
        pose.mulPose(Axis.ZP.rotationDegrees((float)Mth.clamp(lateral * 8, -14, 14)));
        pose.scale(0.25f, 0.25f, 0.25f);
    }

    /** World translucent geometry has been composited before this stage. Keep the original depth test. */
    static void renderLateEffects(Camera camera, org.joml.Matrix4f view) {
        if (liquidShadow == null && REACTIONS.isEmpty() && ATMOSPHERE.isEmpty()
                && LEVITATION.isEmpty() && PURIFICATIONS.isEmpty()) return;
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.mulPoseMatrix(view);
        RenderSystem.applyModelViewMatrix();
        try {
            renderQueuedEffects(new PoseStack(), camera.getPosition());
        } finally {
            modelView.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void renderQueuedEffects(PoseStack pose, Vec3 camera) {
        try {
            if (liquidShadow != null) {
                ShadowDraw draw = liquidShadow;
                Vec3 relative = draw.origin.subtract(camera);
                pose.pushPose();
                pose.translate(relative.x, relative.y, relative.z);
                var layer = Sheets.translucentCullBlockSheet();
                LiquidShadow shadow = new LiquidShadow(pose.last(), EFFECT_BUFFER.getBuffer(layer),
                        draw.surface, draw.height, draw.gap, draw.light);
                draw.caster.accept(ignored -> shadow);
                // Composite after the water so sorting can't place parts of the shadow behind its surface.
                EFFECT_BUFFER.endBatch(layer);
                pose.popPose();
            }
            for (ReactionDraw reaction : REACTIONS) {
                Vec3 relative = reaction.origin.subtract(camera);
                pose.pushPose();
                pose.translate(relative.x, relative.y, relative.z);
                BrewEffects.impact(pose, EFFECT_BUFFER, reaction.light, reaction.x, reaction.y, reaction.z, reaction.age, reaction.color);
                BrewEffects.ingredientReaction(pose, EFFECT_BUFFER, reaction.seed, reaction.x, reaction.y, reaction.z,
                        reaction.age, reaction.profile, reaction.heated, reaction.light);
                pose.popPose();
            }
            for (AtmosphereDraw atmosphere : ATMOSPHERE) {
                Vec3 relative = atmosphere.origin.subtract(camera);
                pose.pushPose();
                pose.translate(relative.x, relative.y, relative.z);
                if (atmosphere.mixed) {
                    if (atmosphere.ready) {
                        BrewEffects.finishedPotion(pose, EFFECT_BUFFER, atmosphere.seed,
                                atmosphere.readyAge, atmosphere.height, atmosphere.finish, atmosphere.heated, atmosphere.light);
                    } else {
                        BrewEffects.sparkles(pose, EFFECT_BUFFER, atmosphere.seed, atmosphere.time,
                                atmosphere.height, atmosphere.progress);
                    }
                }
                pose.popPose();
            }
            for (LevitationDraw cloud : LEVITATION) {
                Vec3 relative = cloud.origin.subtract(camera);
                pose.pushPose();
                pose.translate(relative.x, relative.y, relative.z);
                BrewEffects.levitation(pose, EFFECT_BUFFER, cloud.base, cloud.time, cloud.strength, cloud.arrival, cloud.color);
                pose.popPose();
            }
            for (PurificationDraw wisp : PURIFICATIONS) {
                Vec3 relative = wisp.mouth.subtract(camera);
                pose.pushPose();
                pose.translate(relative.x, relative.y, relative.z);
                BrewEffects.purification(pose, EFFECT_BUFFER, wisp.age, wisp.color);
                pose.popPose();
            }
            EFFECT_BUFFER.endBatch();
        } finally {
            clearEffects();
        }
    }
    static void clearEffects() {
        liquidShadow = null;
        REACTIONS.clear();
        ATMOSPHERE.clear();
        LEVITATION.clear();
        PURIFICATIONS.clear();
    }

    @Override
    public void render(BrewingCauldron brew, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (brew.getLevel() == null) return;
        if (ShaderCompatibility.shadowPass()) {
            // The stick is solid and casts a shadow; transparent liquid and magic do not advance or render here.
            if (brew.hasSpoon()) {
                Visuals cached = visuals(brew.getLevel()).get(brew.getBlockPos());
                UtensilPose spoon = cached != null && cached.spoonPose != null ? cached.spoonPose
                        : UtensilPose.spoon(brew.getBlockPos(), brew.spoonAngle(), brew.spoonRadius(), 0);
                stick(brew.spoon(), pose, buffers, light, spoon.bowl().subtract(Vec3.atLowerCornerOf(brew.getBlockPos())), spoon);
            }
            double bucketAge = age((double) brew.getLevel().getGameTime() + partialTick, brew.bucketPouredAt());
            if (!brew.pouring() && BrewingCauldronBlock.waterLevel(brew.getBlockState()) == 3
                    && bucketAge < BrewingCauldron.BUCKET_POUR_TICKS) {
                float progress = fraction(bucketAge, BrewingCauldron.BUCKET_POUR_TICKS);
                BucketVisual.render(pose, buffers, light, BucketVisual.pour(brew.bucketX(), brew.bucketZ(),
                        brew.bucketAngle(), progress), BucketVisual.remaining(progress));
            }
            return;
        }
        double time = (double) brew.getLevel().getGameTime() + partialTick;
        Visuals visual = visuals(brew.getLevel()).computeIfAbsent(brew.getBlockPos(), ignored -> new Visuals(brew));
        StirringFocus focus = StirringFocus.current();
        boolean localFocus = focus != null && focus.pos().equals(brew.getBlockPos());
        if (localFocus) {
            focus.setSpoonResistance(visual.spoonResistance);
            focus.updatePointer();
        }
        boolean localStir = localFocus && focus.isStirring();
        boolean recentStir = brew.stirringPose() && age(time, brew.spoonMovedAt()) < 5;
        double storedAngle = Math.toRadians(brew.spoonAngle());
        float targetX = localStir ? focus.targetX() : (float)Math.cos(storedAngle) * brew.spoonRadius();
        float targetZ = localStir ? focus.targetZ() : (float)Math.sin(storedAngle) * brew.spoonRadius();
        visual.update(brew, targetX, targetZ, localStir ? focus.desiredSpoon() : null, !localFocus && recentStir);


        int water = BrewingCauldronBlock.waterLevel(brew.getBlockState());
        float heat = brew.heat();
        boolean lit = BrewingCauldronBlock.isLit(brew.getBlockState());
        long seed = brew.getBlockPos().asLong();
        if (lit) {
            BrewEffects.fire(pose, buffers, seed, time);
            visual.playHeatSound(brew, time, heat);
        }
        visual.updateSurface(brew, time, water);
        visual.updateDrops(brew, time);
        if (water > 0) visual.playStirSound(brew, time);
        double wartAge = age(time, brew.wartAdded());
        double melonAge = age(time, brew.melonAdded());
        double thirdAge = age(time, brew.thirdAdded());
        double pourAge = age(time, brew.pourStarted());
        float wartX = brew.wartLandX();
        float wartZ = brew.wartLandZ();
        float melonX = brew.melonLandX();
        float melonZ = brew.melonLandZ();
        boolean pouring = pourAge < BrewingCauldron.POUR_TICKS;
        float pour = fraction(pourAge, BrewingCauldron.POUR_TICKS);
        float height = liquidHeight(water);
        double bucketAge = age(time, brew.bucketPouredAt());
        boolean bucketPouring = !pouring && water == 3 && bucketAge < BrewingCauldron.BUCKET_POUR_TICKS;
        float bucketProgress = fraction(bucketAge, BrewingCauldron.BUCKET_POUR_TICKS);
        BucketVisual.Pose bucket = bucketPouring
                ? BucketVisual.pour(brew.bucketX(), brew.bucketZ(), brew.bucketAngle(), bucketProgress) : null;
        if (bucketPouring) {
            height = BrewLiquid.lerp(liquidHeight(brew.bucketFrom()), height, BucketVisual.fill(bucketProgress));
            visual.updateBucketPour(brew, bucketProgress, height);
        }
        int liquidStage = brew.stage() == 0 ? 0 : brew.ingredientCount();
        Vec3 origin = Vec3.atLowerCornerOf(brew.getBlockPos());
        float ingredientProgress = visual.progress;
        float progress = ingredientProgress >= 0.998f ? 1 : ingredientProgress;
        int waterAfterScoop = Math.max(0, brew.pourWater() - 1);
        float startHeight = liquidHeight(brew.pourWater()), endHeight = liquidHeight(waterAfterScoop);
        float drain = BottleVisual.scoopDrain(pour);
        if (pouring) {
            height = BrewLiquid.lerp(startHeight, endHeight, drain);
            liquidStage = brew.ingredientCount();
            progress = 1;
        }

        var hover = BottleVisual.hover(brew.toolAngle(), time, brew.pourStarted());
        BottleVisual.Vial scooping = null;
        float scoopContact = BottleVisual.surfaceContact(startHeight);
        if (pouring) {
            scooping = BottleVisual.scoop(brew.bottleX(), brew.bottleZ(), hover.angle(), startHeight, endHeight, pour, hover);
            visual.updateBottleScoop(brew, scooping, pour, height, scoopContact);
        }

        boolean showLiquid = water > 0
                && (!bucketPouring || brew.bucketFrom() > 0 || BucketVisual.fill(bucketProgress) > 0.001f);
        float opacity = pouring && waterAfterScoop == 0 ? 1 - BrewLiquid.smooth((drain - 0.78f) / 0.22f) : 1;
        if (pouring) showLiquid = waterAfterScoop > 0 || opacity > 0;
        StirringFocus.BottlePreview preview = localFocus ? focus.bottlePreview() : null;
        boolean cooking = brew.stage() >= 1 && !brew.ready() && (localStir || recentStir);
        visual.boiling.update(time, showLiquid ? heat : 0, cooking);
        if (showLiquid) {
            float mottle = liquidStage == 0 ? 0 : BrewLiquid.lerp(0.3f, 1, progress);
            float agitation = showLiquid ? heat * (cooking ? 0.12f : 0.03f) : 0;
            visual.surface.advance(visual.deltaTime, visual.current.phase(), mottle, agitation);
            BrewLiquid.render(pose, buffers, light, height, time, visual.current.phase(), progress, liquidStage,
                    brew.resultColor(), heat, opacity, visual.surface, visual.pigments);
            int bubbleColor = BrewLiquid.colorAt(visual.pigments, 0.5, 0.5, progress, liquidStage, brew.resultColor());
            if (opacity == 1) visual.boiling.renderBubbles(pose, buffers, height, bubbleColor, light, visual.surface);
            if (localFocus && showLiquid) {
                Vec3 landing = focus.dragLanding();
                StirringFocus.DraggedIngredient dragged = focus.draggedIngredient();
                if (landing != null && dragged != null) {
                    Minecraft minecraft = Minecraft.getInstance();
                    ItemStack caster = dragged.stack().copy();
                    var tag = caster.getTag();
                    if (tag != null) {
                        tag.remove("Enchantments");
                        tag.remove("StoredEnchantments");
                    }
                    if (!minecraft.getItemRenderer().getModel(caster, minecraft.level, null, 0).isCustomRenderer()) {
                        PoseStack projection = new PoseStack();
                        projection.translate(landing.x, 0, landing.z);
                        carriedItemPose(projection, minecraft.gameRenderer.getMainCamera(), dragged);
                        float gap = (float)(dragged.position().y - origin.y - height);
                        liquidShadow = new ShadowDraw(origin, visual.surface, height, gap, light,
                                shadow -> renderItem(caster, projection, shadow, light));
                    }
                } else if (preview != null && preview.aimed()) {
                    var projected = preview.vial();
                    var caster = new BottleVisual.Vial(projected.base().add(0, -height, 0), projected.angle(), projected.lean());
                    liquidShadow = new ShadowDraw(origin, visual.surface, height, (float)(projected.base().y - height), light,
                            shadow -> BottleVisual.bottle(new PoseStack(), shadow, light, caster, 0, 0));
                }
            }
        }

        if (showLiquid) {
            ATMOSPHERE.add(new AtmosphereDraw(origin, seed, time, height, progress, brew.ready(),
                    brew.readySince() == Long.MIN_VALUE ? time : age(time, brew.readySince()), showLiquid && brew.stage() >= 1,
                    brew.ready() ? visual.reactions.forBrew(brew) : null, heat > 0.5f, light));
        }
        if (brew.stage() >= 1) {
            ItemStack stack = brew.firstIngredient();
            var wartReaction = IngredientReactions.forItem(stack.getItem());
            int wartColor = wartReaction.liquidColor(brew.firstPigment());
            ingredient(stack, pose, buffers, light, height, wartAge, ingredientProgress, time, heat, visual.wart, visual.wartFragments,
                    brew.wartDropX(), brew.wartDropZ(), wartX, wartZ, visual.surface, wartReaction.dissolution(), wartColor);
            visual.wartFragments.render(pose, buffers, light, height, ingredientProgress, time, visual.surface, stack, wartColor);
            queueReaction(origin, seed ^ brew.wartAdded(), wartX, height, wartZ,
                    wartAge - BrewingCauldron.DROP_TICKS, wartColor, wartReaction.landing(), heat > 0.5f, light);
            visual.playImpact(brew, brew.wartAdded(), wartAge, wartX, wartZ, height, true);
        }
        if (brew.stage() != 0 && brew.ingredientCount() >= 2) {
            ItemStack stack = brew.secondIngredient();
            var melonReaction = IngredientReactions.forItem(stack.getItem());
            int melonColor = melonReaction.liquidColor(brew.secondPigment());
            ingredient(stack, pose, buffers, light, height, melonAge, ingredientProgress, time, heat, visual.melon, visual.melonFragments,
                    brew.melonDropX(), brew.melonDropZ(), melonX, melonZ, visual.surface, melonReaction.dissolution(), melonColor);
            visual.melonFragments.render(pose, buffers, light, height, ingredientProgress, time, visual.surface, stack, melonColor);
            queueReaction(origin, seed ^ brew.melonAdded(), melonX, height, melonZ,
                    melonAge - BrewingCauldron.DROP_TICKS, melonColor, melonReaction.landing(), heat > 0.5f, light);
            visual.playImpact(brew, brew.melonAdded(), melonAge, melonX, melonZ, height, false);
        }

        if (brew.stage() != 0 && brew.ingredientCount() == 3) {
            ItemStack stack = brew.thirdIngredient();
            var thirdReaction = IngredientReactions.forItem(stack.getItem());
            int thirdColor = thirdReaction.liquidColor(brew.thirdPigment());
            float x = brew.thirdLandX(), z = brew.thirdLandZ();
            ingredient(stack, pose, buffers, light, height, thirdAge, ingredientProgress, time, heat,
                    visual.third, visual.thirdFragments, brew.thirdDropX(), brew.thirdDropZ(), x, z, visual.surface, thirdReaction.dissolution(), thirdColor);
            visual.thirdFragments.render(pose, buffers, light, height, ingredientProgress, time, visual.surface, stack, thirdColor);
            queueReaction(origin, seed ^ brew.thirdAdded(), x, height, z, thirdAge - BrewingCauldron.DROP_TICKS,
                    thirdColor, thirdReaction.landing(), heat > 0.5f, light);
        }

        var target = localFocus ? focus.hoverTarget(brew, visual.spoonPose, hover, time) : StirringFocus.HoverTarget.NONE;
        visual.updateHover(target);
        if (brew.hasSpoon()) {
            UtensilPose spoon = visual.spoonPose;
            Vec3 local = spoon.bowl().subtract(Vec3.atLowerCornerOf(brew.getBlockPos()));
            stick(brew.spoon(), pose, buffers, light, local, spoon);
            if (localFocus && visual.stickHover > 0.025f) {
                Vec3 handle = spoon.anchorWorld(new Vec3(0, spoon.scale() * 11.5 / 16, 0)).subtract(origin);
                if (handle.y > height) BrewEffects.hoverGlint(pose, buffers, handle.add(focus.cameraSide().scale(0.061)), visual.stickHover);
            }
            if (focus != null && focus.pos().equals(brew.getBlockPos())) focus.setVisibleSpoon(spoon);
        } else if (focus != null && focus.pos().equals(brew.getBlockPos())) {
            focus.setVisibleSpoon(null);
        }

        if (bucket != null) {
            BucketVisual.render(pose, buffers, light, bucket, BucketVisual.remaining(bucketProgress));
            float head = BucketVisual.streamHead(bucketProgress), tail = BucketVisual.streamTail(bucketProgress);
            Vec3 impact = BucketVisual.impact(brew.bucketX(), brew.bucketZ(), brew.bucketAngle(), height);
            if (head > tail) {
                Vec3 contact = impact.add(0, BrewLiquid.waveHeight(visual.surface, (float)impact.x, (float)impact.z), 0);
                BrewLiquid.stream(pose, buffers, light, bucket.lip(), contact, 0.020f, time, BrewLiquid.WATER,
                        tail, head, along -> BucketVisual.flow(bucketProgress - (float)along * BucketVisual.STREAM_TRAVEL));
            }
            for (int pulse = 0; pulse < 2; pulse++) {
                double splashAge = bucketAge - BrewingCauldron.BUCKET_POUR_TICKS * BucketVisual.CONTACT_START - pulse * 6;
                BrewEffects.impact(pose, buffers, light, (float)impact.x, height, (float)impact.z,
                        splashAge, BrewLiquid.blend(BrewLiquid.WATER, 0xdcefff, 0.22f));
            }
        }
        if (preview != null) {
            var vial = preview.vial();
            BottleVisual.bottle(pose, buffers, light, vial, 0, brew.resultColor());
            if (preview.aimed()) BrewEffects.hoverGlint(pose, buffers, vial.mouth().add(focus.cameraSide().scale(0.049)), 0.50f);
        }

        var cap = BottleVisual.CORK;
        double purificationAge = age(time, brew.purifiedAt());
        int vialColor = BrewLiquid.blend(brew.resultColor(), brew.bottleColor(),
                BrewLiquid.smooth(fraction(purificationAge, 12)));
        float corkRise = BrewLiquid.smooth((pour - BottleVisual.WITHDRAW) / (1 - BottleVisual.WITHDRAW));
        float arrival = corkRise
                * (1 - BrewLiquid.smooth((float)((pourAge - BrewingCauldron.POUR_TICKS) / 16)));
        if (purificationAge < BrewEffects.PURIFICATION_TICKS) {
            PURIFICATIONS.add(new PurificationDraw(origin.add(hover.mouth()), purificationAge, brew.removedEssenceColor()));
        }
        if (pouring) {
            float fill = BottleVisual.scoopFill(pour);
            var vial = scooping;
            BottleVisual.bottle(pose, buffers, light, vial, fill, vialColor);
            if (corkRise > 0) LEVITATION.add(new LevitationDraw(origin, vial.base(), time, corkRise, arrival, vialColor));
            if (corkRise > 0) BottleVisual.closure(pose, buffers, light, vial, cap,
                    vial.restingCork(time).add(0, -0.13 * (1 - corkRise), 0), corkRise);
            BrewEffects.scoop(pose, buffers, light, height, pour, scoopContact, vialColor,
                    sample -> BottleVisual.scoop(brew.bottleX(), brew.bottleZ(), hover.angle(), startHeight, endHeight, sample, hover));
        } else if (brew.unsealedBottle()) {
            BottleVisual.bottle(pose, buffers, light, hover, 1, vialColor);
            LEVITATION.add(new LevitationDraw(origin, hover.base(), time, 1, arrival, vialColor));
            Vec3 cork = localFocus ? focus.corkPosition(hover, time) : hover.restingCork(time);
            BottleVisual.closure(pose, buffers, light, hover, cap, cork, 1);
            if (localFocus) {
                Vec3 towardView = focus.cameraSide();
                BrewEffects.hoverGlint(pose, buffers, hover.mouth().add(towardView.scale(0.049)), visual.vialHover);
                BrewEffects.hoverGlint(pose, buffers, cork.add(hover.axis().scale(cap.tipToTop() * 0.76f))
                        .add(towardView.scale(0.046)), visual.corkHover);
            }
        } else if (age(time, brew.sealedAt()) < BrewingCauldron.SEAL_TICKS) {
            float seal = fraction(age(time, brew.sealedAt()), BrewingCauldron.SEAL_TICKS);
            boolean localSeal = localFocus && focus.requestedSeal(brew.pourStarted());
            float approach = localSeal ? 1 : BrewLiquid.smooth(seal / 0.25f);
            float pressTime = (seal - (localSeal ? 0.05f : 0.25f)) / 0.31f;
            float press = BrewLiquid.smooth(pressTime);
            float settle = BrewLiquid.smooth((pressTime - 0.72f) / 0.28f);
            float rebound = BrewLiquid.smooth((pressTime - 1) / 0.43f);
            float depart = Mth.clamp((seal - 0.69f) / 0.31f, 0, 1);
            float travel = depart * depart;
            double lift = 0.24 * travel - 0.015 * settle * (1 - rebound);
            float scale = 1 - 0.99f * travel;
            Vec3 base = hover.base();
            Vec3 pickup = base.add(StationAxes.sideNormal(hover.angle()).scale(0.28 * travel)).add(0, lift, 0);
            Vec3 cork = hover.restingCork(time).lerp(hover.entry(), approach).lerp(hover.seated(cap), press);
            pose.pushPose();
            pose.translate(pickup.x, pickup.y, pickup.z);
            pose.scale(scale, scale, scale);
            pose.translate(-base.x, -base.y, -base.z);
            BottleVisual.bottle(pose, buffers, light, hover, 1, vialColor);
            BottleVisual.closure(pose, buffers, light, hover, cap, cork, 1);
            pose.popPose();
            LEVITATION.add(new LevitationDraw(origin, pickup, time, 1 - depart, arrival, vialColor));
        }
    }

    private static void queueReaction(Vec3 origin, long seed, float x, float y, float z, double age, int color,
                                      IngredientReactions.Reaction profile, boolean heated, int light) {
        if (age >= 0 && age < Math.max(10, 34 * profile.duration())) {
            REACTIONS.add(new ReactionDraw(origin, seed, x, y, z, age, color, profile, heated, light));
        }
    }

    private static void ingredient(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, float height,
                                   double age, float progress, double time, float heat, FloatingIngredient floating, IngredientFragments fragments,
                                   float startX, float startZ, float landX, float landZ, CauldronSurface surface,
                                   IngredientReactions.Dissolution dissolution, int pigment) {
        float whole = age < BrewingCauldron.DROP_TICKS ? 1 : fragments.wholeScale(progress);
        if (whole <= 0.025f) return;
        ItemFlight flight = new ItemFlight(new Vec3(startX, height + 0.48, startZ),
                new Vec3(landX, height + 0.018, landZ), BrewingCauldron.DROP_TICKS, 0.07);
        float fall = (float)flight.progress(age);
        double after = Math.max(0, age - BrewingCauldron.DROP_TICKS);
        float drift = BrewLiquid.smooth((float)after / 12);
        float bounce = (float)(Math.sin(after * 0.95) * Math.exp(-after * 0.4) * 0.055);
        float bob = (float)Math.sin(time * 0.13 + floating.seed) * (0.004f + heat * 0.009f) * drift;
        float tumble = BrewLiquid.smooth(floating.tumble);
        Vec3 position = fall < 1 ? flight.position(age) : new Vec3(floating.x,
                height + 0.018 + BrewLiquid.waveHeight(surface, floating.x, floating.z) + bounce + bob
                        + 0.045 * Math.sin(tumble * Math.PI) - (1 - whole) * 0.035, floating.z);
        float tilt = 86 + (float)Math.sin(time * 0.1 + floating.seed) * (3 + heat * 4) * drift + 360 * tumble;
        Quaternionf surfacePose = new Quaternionf().rotationY(-floating.yaw).rotateX((float)Math.toRadians(tilt));
        Quaternionf orientation = new Quaternionf(Minecraft.getInstance().gameRenderer.getMainCamera().rotation())
                .slerp(surfacePose, BrewLiquid.smooth(fall));
        if (fall < 1) orientation.rotateZ((float)Math.sin(fall * Math.PI) * 0.36f);
        pose.pushPose();
        pose.translate(position.x, position.y, position.z);
        pose.mulPose(orientation);
        float swell = 1 + (float)Math.sin((1 - whole) * Math.PI) * 0.12f;
        float scale = 0.25f * swell * whole;
        pose.scale(scale, scale, scale);
        renderItem(stack, pose, buffers, light);
        pose.popPose();
        if (fall >= 1 && progress < 1) {
            BrewEffects.dissolutionParticles(pose, buffers, dissolution, pigment,
                    floating.x, height + BrewLiquid.waveHeight(surface, floating.x, floating.z), floating.z,
                    time, floating.seed, whole);
        }
    }

    private static void stick(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, Vec3 local, UtensilPose spoon) {
        pose.pushPose();
        pose.translate(local.x, local.y, local.z);
        pose.mulPose(spoon.rotation());
        pose.scale(spoon.scale() * 0.8f, spoon.scale(), spoon.scale() * 0.8f);
        pose.translate(0, (8 - 2.5) / 16.0, 0);
        renderItem(stack, pose, buffers, light);
        pose.popPose();
    }

    private static void renderItem(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, pose, buffers, minecraft.level, 0);
    }

    private static float liquidHeight(int water) { return BrewLiquid.levelHeight(water); }
    private static double age(double time, long started) { return started == Long.MIN_VALUE ? Double.POSITIVE_INFINITY : Math.max(0, time - started); }
    private static float fraction(double elapsed, int duration) { return (float) Mth.clamp(elapsed / duration, 0, 1); }

    private static final class Visuals {
        private final PotionReactions.Cache reactions = new PotionReactions.Cache();
        private float tipX, tipZ, progress, grip;
        private float stickHover, vialHover, corkHover;
        private float releaseAge = 1, releaseGrip;
        private boolean wasActive;
        private UtensilPose spoonPose;
        private float releaseTilt;
        private float restAngle;
        private float surfaceX, surfaceZ, lastSurfaceX, lastSurfaceZ;
        private boolean surfaceKnown;
        private final CauldronCurrent current = new CauldronCurrent();
        private final LiquidCurrent pigmentFlow = new LiquidCurrent(24, BrewLiquid.BOUNDS, BrewLiquid.PROPERTIES);
        private final LiquidPigments pigments = new LiquidPigments(40, BrewLiquid.PROPERTIES);
        private long pigmentBatch = Long.MIN_VALUE, latestIngredient = Long.MIN_VALUE;
        private final SpringMotion motion;
        private final CauldronSurface surface = new CauldronSurface();
        private float stirRippleClock;
        private float previousX, previousZ;
        private long wartRipple = Long.MIN_VALUE, melonRipple = Long.MIN_VALUE;
        private final BrewEffects.Boiling boiling;
        private float speed, deltaTime, spoonResistance;
        private float ingredientImpact;
        private boolean touchingRim;
        private double sloshTravel;
        private double lastIngredientTap = Double.NEGATIVE_INFINITY, lastRimTap = Double.NEGATIVE_INFINITY;

        private final FloatingIngredient wart = new FloatingIngredient(0.7f);
        private final FloatingIngredient melon = new FloatingIngredient(2.5f);
        private final FloatingIngredient third = new FloatingIngredient(4.1f);
        private final IngredientFragments thirdFragments = new IngredientFragments(false);
        private long thirdRipple = Long.MIN_VALUE;
        private long bottleContact = Long.MIN_VALUE, bottleExit = Long.MIN_VALUE;
        private long bucketEvent = Long.MIN_VALUE;
        private int bucketPulse = -1;
        private final IngredientFragments wartFragments = new IngredientFragments(true);
        private final IngredientFragments melonFragments = new IngredientFragments(false);
        private long frame = System.nanoTime();
        private long wartSound = Long.MIN_VALUE, melonSound = Long.MIN_VALUE;
        private double lastSlosh = Double.NEGATIVE_INFINITY;
        private double lastCrackle = Double.NEGATIVE_INFINITY, lastBoil = Double.NEGATIVE_INFINITY;

        Visuals(BrewingCauldron brew) {
            boiling = new BrewEffects.Boiling(brew.getBlockPos().asLong());
            double angle = Math.toRadians(brew.spoonAngle());
            tipX = (float)Math.cos(angle) * brew.spoonRadius();
            tipZ = (float)Math.sin(angle) * brew.spoonRadius();
            progress = brew.progress() / (float) BrewingCauldron.STIRS_REQUIRED;
            motion = new SpringMotion(new Vec3(tipX, 0, tipZ), 4.8);
            restAngle = brew.spoonAngle();
            spoonPose = UtensilPose.spoon(brew.getBlockPos(), angle(), radius(), 0);
        }

        float angle() { return radius() > 0.003f ? (float)Math.toDegrees(Math.atan2(tipZ, tipX)) : restAngle; }

        void updateHover(StirringFocus.HoverTarget target) {
            float response = 1 - (float)Math.exp(-deltaTime * 22);
            stickHover = BrewLiquid.lerp(stickHover, target == StirringFocus.HoverTarget.STICK ? 1 : 0, response);
            vialHover = BrewLiquid.lerp(vialHover, target == StirringFocus.HoverTarget.VIAL ? 1 : 0, response);
            corkHover = BrewLiquid.lerp(corkHover, target == StirringFocus.HoverTarget.CORK ? 1 : 0, response);
        }
        float radius() { return (float)Math.hypot(tipX, tipZ); }

        void update(BrewingCauldron brew, float targetX, float targetZ, UtensilPose heldPose, boolean recent) {
            long now = System.nanoTime();
            boolean interrupted = now - frame > 150_000_000L;
            float dt = Mth.clamp((now - frame) / 1_000_000_000f, 0.001f, 0.07f);
            if (interrupted) surfaceKnown = false;
            deltaTime = dt;
            frame = now;
            previousX = tipX;
            previousZ = tipZ;
            boolean active = heldPose != null || recent;
            Vec3 position;
            if (active) {
                releaseAge = 0;
                grip = BrewLiquid.lerp(grip, 1, 1 - (float)Math.exp(-dt * 11));
                if (heldPose != null) {
                    grip = 1;
                    position = new Vec3(targetX, 0, targetZ);
                    motion.reset(position);
                } else {
                    position = motion.update(new Vec3(targetX, 0, targetZ), dt);
                }
            } else {
                if (wasActive) {
                    releaseAge = 0;
                    releaseGrip = grip;
                    releaseTilt = spoonPose.tilt();
                }
                float before = releaseAge;
                releaseAge += dt;
                float falling = Math.min(1, releaseAge / 0.27f);
                float rebound = Mth.clamp((releaseAge - 0.27f) / 0.16f, 0, 1);
                grip = releaseGrip * (1 - falling * falling)
                        + 0.12f * (float)Math.sin(rebound * Math.PI) * (1 - rebound);
                // The lower end slides toward the center as the upper end falls against the rim.
                position = motion.position().scale(Math.exp(-dt * (7.5 + 9 * falling)));
                motion.reset(position);
                if (before < 0.27f && releaseAge >= 0.27f && releaseGrip > 0.12f && brew.hasSpoon()) {
                    brew.getLevel().playLocalSound(brew.getBlockPos().getX() + 0.5,
                            brew.getBlockPos().getY() + 1, brew.getBlockPos().getZ() + 0.5,
                            SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.22f, 0.85f, false);
                }
            }
            boolean continuousStir = active && wasActive && !interrupted;
            wasActive = active;
            double radius = position.horizontalDistance();
            if (radius > BrewingCauldron.MAX_SPOON_RADIUS / 100.0) {
                position = position.scale((BrewingCauldron.MAX_SPOON_RADIUS / 100.0) / radius);
            }
            tipX = (float)position.x;
            tipZ = (float)position.z;
            if (radius() > 0.01f) restAngle = angle();
            if (heldPose != null) {
                spoonPose = heldPose;
            } else {
                UtensilPose rest = UtensilPose.spoon(brew.getBlockPos(), angle(), radius(), 0);
                if (active) spoonPose = UtensilPose.spoon(brew.getBlockPos(), angle(), radius(), grip);
                else {
                    float lean = BrewLiquid.lerp(rest.tilt(), releaseTilt, Mth.clamp(grip, 0, 1));
                    spoonPose = new UtensilPose(rest.bowl(), rest.yaw(), Math.max(rest.tilt(), lean), rest.scale());
                }
            }
            Vec3 velocity = new Vec3(tipX - previousX, 0, tipZ - previousZ).scale(1 / dt);
            speed = continuousStir && brew.hasSpoon() ? Mth.clamp((float)velocity.length() / 0.75f, 0, 1) : 0;
            if (active && brew.hasSpoon() && BrewingCauldronBlock.waterLevel(brew.getBlockState()) > 0) {
                Vec3 localFlow = current.velocityAt(previousX, previousZ);
                float resistance = (float)Math.min(1, velocity.subtract(localFlow).length() / 0.75);
                spoonResistance = BrewLiquid.lerp(spoonResistance, resistance * 0.45f + ingredientImpact * 0.9f,
                        1 - (float)Math.exp(-dt * 18));
                pigmentFlow.stir(new Vec3(previousX, 0, previousZ), position, 0.12, 1);
            } else spoonResistance = 0;
            current.advance(dt, previousX, previousZ, tipX - previousX, tipZ - previousZ, continuousStir && grip > 0.5f);
            pigmentFlow.advance(dt);
            long latest = Math.max(brew.wartAdded(), Math.max(brew.melonAdded(), brew.thirdAdded()));
            if (latestIngredient != latest) {
                latestIngredient = latest;
                progress = brew.progress() / (float)BrewingCauldron.STIRS_REQUIRED;
            }
            float targetProgress = brew.ready() ? 1 : brew.progress() / (float) BrewingCauldron.STIRS_REQUIRED;
            progress = BrewLiquid.lerp(progress, targetProgress, 1 - (float)Math.exp(-8 * dt));
            if (brew.ready() && progress >= 0.998f) progress = 1;
        }

        void updateSurface(BrewingCauldron brew, double time, int water) {
            if (water == 0 && !brew.pouring()) {
                surface.clear();
                current.clear();
                pigmentFlow.clear();
                stirRippleClock = 0;
                surfaceKnown = false;
                return;
            }

            Vec3 crossing = spoonPose
                    .atHeight(brew.getBlockPos().getY() + liquidHeight(water))
                    .subtract(Vec3.atLowerCornerOf(brew.getBlockPos()));
            lastSurfaceX = surfaceKnown ? surfaceX : (float)crossing.x;
            lastSurfaceZ = surfaceKnown ? surfaceZ : (float)crossing.z;
            surfaceX = (float)crossing.x;
            surfaceZ = (float)crossing.z;
            surfaceKnown = true;
            if (brew.hasSpoon() && grip > 0.5f) {
                double moved = Math.hypot(tipX - previousX, tipZ - previousZ) * 16;
                double u = BrewLiquid.normalize(surfaceX), v = BrewLiquid.normalize(surfaceZ);
                if (moved > 0.005) surface.wake(u, v, 0.07f, 1);
                stirRippleClock -= deltaTime;
                if (moved > 0.01 && stirRippleClock <= 0) {
                    stirRippleClock = 0.09f;
                    surface.ripple(BrewLiquid.normalize(0.5 + tipX), BrewLiquid.normalize(0.5 + tipZ), 0.17f);
                }
            }
            double wartAge = age(time, brew.wartAdded());
            double melonAge = age(time, brew.melonAdded());
            if (brew.stage() >= 1 && wartRipple != brew.wartAdded() && wartAge >= BrewingCauldron.DROP_TICKS) {
                wartRipple = brew.wartAdded();
                if (wartAge < BrewingCauldron.DROP_TICKS + 5) disturb(brew.wartLandX(), brew.wartLandZ(), -0.95);
            }
            if (brew.stage() != 0 && brew.ingredientCount() >= 2 && melonRipple != brew.melonAdded() && melonAge >= BrewingCauldron.DROP_TICKS) {
                melonRipple = brew.melonAdded();
                if (melonAge < BrewingCauldron.DROP_TICKS + 5) disturb(brew.melonLandX(), brew.melonLandZ(), -1.05);
            }
            if (brew.stage() != 0 && brew.ingredientCount() == 3 && thirdRipple != brew.thirdAdded()
                    && age(time, brew.thirdAdded()) >= BrewingCauldron.DROP_TICKS) {
                thirdRipple = brew.thirdAdded();
                if (age(time, thirdRipple) < BrewingCauldron.DROP_TICKS + 5) {
                    disturb(brew.thirdLandX(), brew.thirdLandZ(), -1.05);
                    splashSound(brew, brew.thirdLandX(), liquidHeight(water), brew.thirdLandZ(), 1.45f);
                }
            }
        }

        void updateBucketPour(BrewingCauldron brew, float progress, float height) {
            if (bucketEvent != brew.bucketPouredAt()) {
                bucketEvent = brew.bucketPouredAt();
                bucketPulse = -1;
            }
            if (progress < BucketVisual.CONTACT_START || progress >= BucketVisual.CONTACT_END) return;
            int pulse = (int)((progress - BucketVisual.CONTACT_START) * BrewingCauldron.BUCKET_POUR_TICKS / 3);
            if (bucketPulse == pulse) return;
            boolean firstContact = bucketPulse == -1;
            bucketPulse = pulse;
            Vec3 impact = BucketVisual.impact(brew.bucketX(), brew.bucketZ(), brew.bucketAngle(), height);
            surface.ripple(BrewLiquid.normalize(impact.x), BrewLiquid.normalize(impact.z), 0.32f);
            if (firstContact) splashSound(brew, (float)impact.x, height, (float)impact.z, 1.05f);
        }

        void updateBottleScoop(BrewingCauldron brew, BottleVisual.Vial vial, float progress, float height, float contact) {
            Vec3 mouth = vial.mouth();
            double u = BrewLiquid.normalize(mouth.x), v = BrewLiquid.normalize(mouth.z);
            if (progress >= contact && bottleContact != brew.pourStarted()) {
                bottleContact = brew.pourStarted();
                if (progress < contact + 0.20f) {
                    surface.ripple(u, v, 0.48f);
                    Vec3 source = Vec3.atLowerCornerOf(brew.getBlockPos()).add(mouth.x, height, mouth.z);
                    brew.getLevel().playLocalSound(source.x, source.y, source.z, SoundEvents.BOTTLE_FILL,
                            SoundSource.BLOCKS, 0.75f, 1.1f, false);
                }
            }
            if (progress >= contact && progress < BottleVisual.FILLED) {
                surface.wake(u, v, 0.10f, 0.75f);
            }
            if (progress >= BottleVisual.FILLED && mouth.y >= height && bottleExit != brew.pourStarted()) {
                bottleExit = brew.pourStarted();
                if (progress < BottleVisual.WITHDRAW) surface.ripple(u, v, -0.40f);
            }
        }
        private void disturb(double x, double z, double strength) {
            surface.ripple(BrewLiquid.normalize(x), BrewLiquid.normalize(z), (float)-strength);
        }
        void updateDrops(BrewingCauldron brew, double time) {
            ingredientImpact = 0;
            if (brew.stage() == 0) {
                if (!brew.pouring()) {
                    pigments.clear();
                    pigmentBatch = Long.MIN_VALUE;
                }
                return;
            }
            if (pigmentBatch != brew.wartAdded()) {
                pigments.clear();
                pigmentBatch = brew.wartAdded();
            }
            double wartAge = age(time, brew.wartAdded());
            double melonAge = age(time, brew.melonAdded());
            double thirdAge = age(time, brew.thirdAdded());
            float flow = current.angularVelocity();
            boolean hasStick = brew.hasSpoon() && surfaceKnown;
            updateIngredient(wart, wartFragments, brew.firstIngredient(), brew.firstPigment(), brew.wartAdded(),
                    wartAge, brew.wartLandX(), brew.wartLandZ(), flow, hasStick, brew.previousIngredientProgress(0));
            if (brew.ingredientCount() >= 2) {
                updateIngredient(melon, melonFragments, brew.secondIngredient(), brew.secondPigment(), brew.melonAdded(),
                        melonAge, brew.melonLandX(), brew.melonLandZ(), flow, hasStick, brew.previousIngredientProgress(1));
                separateIngredients(wart, wartFragments, wartAge, melon, melonFragments, melonAge);
            }
            if (brew.ingredientCount() == 3) {
                updateIngredient(third, thirdFragments, brew.thirdIngredient(), brew.thirdPigment(), brew.thirdAdded(),
                        thirdAge, brew.thirdLandX(), brew.thirdLandZ(), flow, hasStick, brew.previousIngredientProgress(2));
                separateIngredients(wart, wartFragments, wartAge, third, thirdFragments, thirdAge);
                separateIngredients(melon, melonFragments, melonAge, third, thirdFragments, thirdAge);
            }
            pigments.advance(deltaTime * (1 + 0.05f * speed), pigmentFlow);
        }

        private void updateIngredient(FloatingIngredient item, IngredientFragments fragments, ItemStack stack, int color,
                                      long droppedAt, double age, float landX, float landZ, float flow, boolean hasStick, int previousProgress) {
            item.update(droppedAt, age, landX, landZ, current, flow, deltaTime);
            IngredientReactions.Profile reaction = IngredientReactions.forItem(stack.getItem());
            fragments.ingredient(stack, reaction);
            var contact = fragments.update(droppedAt, age, progress, item.x, item.z, item.yaw, flow,
                    lastSurfaceX, lastSurfaceZ, surfaceX, surfaceZ, speed, hasStick, deltaTime, surface,
                    new Vec3(item.previousX, 0, item.previousZ), previousProgress / (float)BrewingCauldron.STIRS_REQUIRED);
            if (contact != null) {
                Vec3 separation = contact.separation();
                Vec3 bounce = contact.bounce(0.10);
                item.vx += (float)bounce.x;
                item.vz += (float)bounce.z;
                Vec3 correction = separation.add(bounce.scale(deltaTime * (1 - contact.time())));
                item.move((float)correction.x, (float)correction.z);
            }
            ingredientImpact = Math.max(ingredientImpact, fragments.impact());
            fragments.releasePigment(pigments, age, progress, item.x, item.z, reaction.liquidColor(color));
            if (fragments.wholeScale(progress) > 0.05f && age >= BrewingCauldron.DROP_TICKS && progress <= 0.95f) {
                double travel = Math.hypot(item.x - item.previousX, item.z - item.previousZ);
                float strength = 0.7f * Math.min(1, ((float)travel * 16 / deltaTime - 0.4f) / 1.6f);
                if (travel < 0.12) surface.wake(BrewLiquid.normalize(item.x), BrewLiquid.normalize(item.z),
                        1.4f / ((float)BrewLiquid.BOUNDS.width() * 16), strength);
            }
        }

        private void separateIngredients(FloatingIngredient a, IngredientFragments fragmentsA, double ageA,
                                         FloatingIngredient b, IngredientFragments fragmentsB, double ageB) {
            fragmentsA.separateFrom(fragmentsB, progress);
            if (ageA < BrewingCauldron.DROP_TICKS || ageB < BrewingCauldron.DROP_TICKS) return;
            float scaleA = fragmentsA.wholeScale(progress), scaleB = fragmentsB.wholeScale(progress);
            if (scaleA <= 0.05f || scaleB <= 0.05f) return;
            float dx = b.x - a.x, dz = b.z - a.z;
            float distance = (float)Math.hypot(dx, dz);
            float minimum = 0.10f * (scaleA + scaleB);
            if (distance >= minimum) return;
            float nx = distance < 0.001f ? 1 : dx / distance;
            float nz = distance < 0.001f ? 0 : dz / distance;
            float push = (minimum - distance) * Math.min(0.5f, deltaTime * 3);
            a.move(-nx * push, -nz * push);
            b.move(nx * push, nz * push);
        }

        void playImpact(BrewingCauldron brew, long timestamp, double age, float x, float z, float height, boolean wart) {
            if ((wart ? wartSound : melonSound) == timestamp || age < BrewingCauldron.DROP_TICKS || age > BrewingCauldron.DROP_TICKS + 7) return;
            if (wart) wartSound = timestamp; else melonSound = timestamp;
            splashSound(brew, x, height, z, wart ? 1.35f : 1.55f);
            if (brew.heat() > 0.5f) {
                brew.getLevel().playLocalSound(brew.getBlockPos().getX() + x, brew.getBlockPos().getY() + height,
                        brew.getBlockPos().getZ() + z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.15f, 1.65f, false);
            }
        }

        void playStirSound(BrewingCauldron brew, double time) {
            if (speed < 0.035f) {
                sloshTravel = 0;
                touchingRim = false;
                return;
            }
            double x = brew.getBlockPos().getX() + 0.5;
            double y = brew.getBlockPos().getY() + liquidHeight(BrewingCauldronBlock.waterLevel(brew.getBlockState()));
            double z = brew.getBlockPos().getZ() + 0.5;
            Level level = brew.getLevel();
            sloshTravel += Math.hypot(tipX - previousX, tipZ - previousZ);
            if (sloshTravel >= 0.28 && time - lastSlosh >= 5) {
                lastSlosh = time;
                sloshTravel = 0;
                level.playLocalSound(x, y, z, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS,
                        0.06f + speed * 0.07f, 0.88f + speed * 0.22f, false);
            }
            Vec3 rim = spoonPose.atHeight(brew.getBlockPos().getY() + 1);
            boolean nearRim = Math.max(Math.abs(rim.x - x), Math.abs(rim.z - z)) >= 0.30;
            if (nearRim && !touchingRim && time - lastRimTap >= 8 && speed > 0.2f) {
                lastRimTap = time;
                level.playLocalSound(rim.x, rim.y, rim.z, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.16f, 0.7f, false);
                level.playLocalSound(rim.x, rim.y, rim.z, SoundEvents.LANTERN_HIT, SoundSource.BLOCKS, 0.08f, 1.2f, false);
            }
            touchingRim = nearRim;
            if (ingredientImpact > 0.12f && time - lastIngredientTap >= 4) {
                lastIngredientTap = time;
                level.playLocalSound(x - 0.5 + surfaceX, y, z - 0.5 + surfaceZ,
                        SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.08f + ingredientImpact * 0.10f, 1.45f, false);
            }
        }

        void playHeatSound(BrewingCauldron brew, double time, float heat) {
            Level level = brew.getLevel();
            double x = brew.getBlockPos().getX() + 0.5, y = brew.getBlockPos().getY(), z = brew.getBlockPos().getZ() + 0.5;
            if (time - lastCrackle >= 48) {
                lastCrackle = time;
                level.playLocalSound(x, y + 0.15, z, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.19f, 0.9f, false);
            }
            if (heat >= 0.7f && time - lastBoil >= 28) {
                lastBoil = time;
                level.playLocalSound(x, y + 0.8, z, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.15f + heat * 0.12f, 1.05f, false);
            }
        }

        private static void splashSound(BrewingCauldron brew, float x, float y, float z, float pitch) {
            Level level = brew.getLevel();
            double wx = brew.getBlockPos().getX()+x, wy = brew.getBlockPos().getY()+y, wz = brew.getBlockPos().getZ()+z;
            level.playLocalSound(wx,wy,wz,SoundEvents.GENERIC_SPLASH,SoundSource.BLOCKS,0.35f,pitch,false);
        }
    }

    private static final class FloatingIngredient {
        private final float seed;
        private boolean initialized;
        private long timestamp;
        private float x, z, vx, vz, yaw, tumble, tumbleWait;
        private float previousX, previousZ;

        FloatingIngredient(float seed) { this.seed = seed; tumbleWait = 0.8f + seed * 0.5f; }

        void update(long droppedAt, double age, float landingX, float landingZ, CauldronCurrent flow, float current, float dt) {
            if (!initialized || timestamp != droppedAt) {
                initialized = true;
                timestamp = droppedAt;
                x = landingX;
                z = landingZ;
                vx = vz = 0;
                yaw = seed;
                tumble = 0;
                tumbleWait = 0.8f + seed * 0.5f;
            }
            previousX = x;
            previousZ = z;
            if (age < BrewingCauldron.DROP_TICKS) return;
            if (tumble > 0) {
                tumble += dt / 0.65f;
                if (tumble >= 1) {
                    tumble = 0;
                    tumbleWait = 1.8f + seed * 0.5f;
                }
            } else if (Math.abs(current) > 0.7f) {
                tumbleWait -= dt * Math.abs(current);
                if (tumbleWait <= 0) tumble = 0.001f;
            }
            Vec3 local = flow.velocityAt(x - 0.5, z - 0.5);
            float response = 1 - (float)Math.exp(-3.5f * dt);
            vx = BrewLiquid.lerp(vx, (float)local.x, response);
            vz = BrewLiquid.lerp(vz, (float)local.z, response);
            yaw += current * dt * 0.8f;
            move(vx * dt, vz * dt);
        }

        void move(float dx, float dz) {
            x = Mth.clamp(x + dx, 0.24f, 0.76f);
            z = Mth.clamp(z + dz, 0.24f, 0.76f);
        }
    }
}
