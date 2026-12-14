package com.harold.corpsedecay.client;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import com.harold.corpsedecay.CorpseKind;
import com.harold.corpsedecay.DeathCause;
import com.harold.corpsedecay.corpse.CorpseEntity;
import com.harold.corpsedecay.corpse.StuckArrows;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.DrownedOuterLayer;
import net.minecraft.client.renderer.entity.layers.EnergySwirlLayer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.layers.HorseMarkingLayer;
import net.minecraft.client.renderer.entity.layers.MushroomCowMushroomLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.SheepWoolLayer;
import net.minecraft.client.renderer.entity.layers.TropicalFishPatternLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.SpectralArrow;

/**
 * Draws a corpse: the dead mob's own model, in the ragdoll's pose, at its stage of decay.
 *
 * Since 1.21.9 vanilla draws entities from render states and queues the actual drawing. The
 * corpse hands its stand-in mob's renderer a render state of its own, carrying the corpse's
 * {@link RenderContext}; mixins switch that context on when vanilla gets round to drawing the
 * queued models.
 */
public class CorpseRenderer extends EntityRenderer<CorpseEntity, CorpseRenderer.State> {
    private static final Field LAYERS;
    private static final BlockDisplayContext BLOCK_CONTEXT = BlockDisplayContext.create();

    static {
        Field f = null;
        for (Field x : LivingEntityRenderer.class.getDeclaredFields()) {
            if (x.getType() == List.class) f = x;
        }
        LAYERS = f;
        if (LAYERS != null) LAYERS.setAccessible(true);
    }

    /** The corpse itself: everything is worked out from it when the frame is submitted. */
    public static class State extends EntityRenderState {
        public CorpseEntity corpse;
    }

    private final BlockModelResolver blocks;

    public CorpseRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0F;
        this.blocks = ctx.getBlockModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CorpseEntity corpse, State state, float partial) {
        super.extractRenderState(corpse, state, partial);
        state.corpse = corpse;
        state.nameTag = null;
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void submit(State st, PoseStack ps, SubmitNodeCollector out, CameraRenderState camera) {
        CorpseEntity corpse = st.corpse;
        if (corpse == null) return;
        float partial = st.partialTick;
        int light = st.lightCoords;
        CorpseClient cc = CorpseClient.of(corpse);
        if (!cc.ensurePuppet(corpse)) return;
        LivingEntity puppet = cc.puppet;
        LivingEntityRenderer renderer = cc.renderer;

        CorpseKind kind = corpse.kind();
        boolean remains = kind == CorpseKind.REMAINS;
        float decay = kind == CorpseKind.BONES || kind == CorpseKind.NO_DECAY ? 0F : remains ? 1F : corpse.decay(partial);
        boolean burnt = corpse.burnt();
        DeathCause cause = corpse.cause();
        // old remains are drawn like a rotted-away body of their own kind, then weathered
        CorpseKind texKind = remains ? (CorpseKind.of(puppet.getType()) == CorpseKind.BONES ? CorpseKind.BONES : CorpseKind.FLESH) : kind;

        // the stand-in mob's own render state, as its renderer would make it
        LivingEntityRenderState mob;
        try {
            puppet.setPos(corpse.getX(), corpse.getY(), corpse.getZ());
            mob = (LivingEntityRenderState) renderer.createRenderState(puppet, 0F);
        } catch (Throwable t) {
            logOnce(cc, corpse, t);
            return;
        }
        mob.lightCoords = light;
        mob.nameTag = null;
        mob.outlineColor = st.outlineColor;

        Identifier original = renderer.getTextureLocation(mob);
        int variant = remains ? DecayTextures.REMAINS + corpse.material()
                : burnt ? DecayTextures.BURNT
                : corpse.mummy() == CorpseEntity.BOG ? DecayTextures.BOG
                : corpse.mummy() == CorpseEntity.ICE ? DecayTextures.FREEZE_DRIED
                : cause == DeathCause.DROWNED ? DecayTextures.DROWNED
                : cause == DeathCause.FROZEN ? DecayTextures.FROZEN
                : cause == DeathCause.WITHERED ? DecayTextures.WITHERED : DecayTextures.NORMAL;
        Identifier tex = DecayTextures.get(original, cc.info, texKind, variant, decay);
        RenderType type = null;
        if (tex != null && tex != original) {
            boolean fading = kind == CorpseKind.NO_BONES && decay > 0.8F;
            type = fading ? RenderTypes.entityTranslucent(tex) : RenderTypes.entityCutout(tex);
        }

        ps.pushPose();
        ps.rotate(cc.body(partial));
        float squash = corpse.squash();
        if (squash < 1F) ps.scale(1F + (1F - squash) * 0.25F, squash, 1F + (1F - squash) * 0.25F); // crushed flat
        ps.translate(0, -corpse.bodyHeight() / 2F, 0);

        RenderContext ctx = new RenderContext(puppet, type);
        cc.applyPoses(ctx, partial);
        if (cause == DeathCause.EXPLODED) cc.hideMissingLimbs(corpse, ctx);
        mob.setRenderData(RenderContext.KEY, ctx);
        submitGrowths(corpse, ps, out, light);

        List<RenderLayer> layers = layersOf(renderer);
        List<RenderLayer> saved = layers == null ? null : new ArrayList<>(layers);
        try {
            final boolean blownUp = cause == DeathCause.EXPLODED;
            if (layers != null) {
                layers.removeIf(l -> hideLayer(l, texKind, burnt, decay)
                        || (blownUp && l instanceof net.minecraft.client.renderer.entity.layers.ItemInHandLayer));
            }
            renderer.submit(mob, ps, out, camera);
        } catch (Throwable t) {
            // a renderer that can't cope with a stand-in mob just doesn't draw
            logOnce(cc, corpse, t);
        } finally {
            if (layers != null) {
                layers.clear();
                layers.addAll(saved);
            }
        }
        if (decay > 0.78F && !remains && corpse.leavesBeakAndPen()) {
            SquidBones.submit(ps, out, light, corpse.mobType().contains("glow"), burnt);
        }
        submitArrows(corpse, cc, ps, out, light, camera);
        ps.popPose();
        submitRope(corpse, cc, partial, ps, out);
        super.submit(st, ps, out, camera);
    }

    private static void logOnce(CorpseClient cc, CorpseEntity corpse, Throwable t) {
        if (cc.loggedError) return;
        cc.loggedError = true;
        CorpseDecayClientLog.warn("Couldn't draw the corpse of " + corpse.mobType() + ": " + t);
        CorpseDecayClientLog.trace(t);
    }

    /** The lead: from the body to the player leading it, or to the knot on the fence it's tied to. */
    private static void submitRope(CorpseEntity corpse, CorpseClient cc, float partial, PoseStack ps, SubmitNodeCollector out) {
        if (!corpse.roped()) return;
        net.minecraft.world.phys.Vec3 to;
        int state = corpse.state();
        if (state == CorpseEntity.TIED || state == CorpseEntity.HANGING) {
            net.minecraft.core.BlockPos a = corpse.anchor();
            to = new net.minecraft.world.phys.Vec3(a.getX() + 0.5, a.getY() + 0.4, a.getZ() + 0.5);
        } else {
            net.minecraft.world.entity.Entity h = corpse.level().getEntity(corpse.holder());
            if (h == null) return;
            to = h.getRopeHoldPosition(partial);
        }
        org.joml.Vector3f local = cc.body(partial).transform(corpse.ropePoint());
        double cx = Mth.lerp(partial, corpse.xo, corpse.getX());
        double cy = Mth.lerp(partial, corpse.yo, corpse.getY());
        double cz = Mth.lerp(partial, corpse.zo, corpse.getZ());
        double fx = cx + local.x, fy = cy + local.y, fz = cz + local.z;
        float dx0 = (float) (to.x - fx), dy = (float) (to.y - fy), dz = (float) (to.z - fz);
        final float dx = dx0 * dx0 + dz * dz < 1e-6F ? 0.001F : dx0;
        net.minecraft.core.BlockPos p0 = net.minecraft.core.BlockPos.containing(fx, fy, fz);
        net.minecraft.core.BlockPos p1 = net.minecraft.core.BlockPos.containing(to);
        var level = corpse.level();
        int b0 = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p0), b1 = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p1);
        int s0 = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, p0), s1 = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, p1);
        float k = Mth.invSqrt(dx * dx + dz * dz) * 0.025F / 2.0F;
        float ox = dz * k, oz = dx * k;
        ps.pushPose();
        ps.translate(local.x, local.y, local.z);
        out.submitCustomGeometry(ps, RenderTypes.leash(), (pose, vc) -> {
            for (int i = 0; i <= 24; i++) ropePair(vc, pose, dx, dy, dz, b0, b1, s0, s1, 0.025F, 0.025F, ox, oz, i, false);
            for (int i = 24; i >= 0; i--) ropePair(vc, pose, dx, dy, dz, b0, b1, s0, s1, 0.025F, 0.0F, ox, oz, i, true);
        });
        ps.popPose();
    }

    /** One rung of the rope ribbon (the same shape as a vanilla lead, sagging between its ends). */
    private static void ropePair(VertexConsumer vc, PoseStack.Pose pose, float dx, float dy, float dz,
                                 int b0, int b1, int s0, int s1, float y0, float y1, float ox, float oz, int i, boolean flip) {
        float f = i / 24.0F;
        int light = net.minecraft.util.LightCoordsUtil.pack((int) Mth.lerp(f, b0, b1), (int) Mth.lerp(f, s0, s1));
        float shade = i % 2 == (flip ? 1 : 0) ? 0.7F : 1.0F;
        float r = 0.5F * shade, g = 0.4F * shade, b = 0.3F * shade;
        float x = dx * f;
        float y = dy > 0.0F ? dy * f * f : dy - dy * (1.0F - f) * (1.0F - f);
        float z = dz * f;
        vc.addVertex(pose, x - ox, y + y1, z + oz).setColor(r, g, b, 1.0F).setLight(light);
        vc.addVertex(pose, x + ox, y + y0 - y1, z - oz).setColor(r, g, b, 1.0F).setLight(light);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static List<RenderLayer> layersOf(LivingEntityRenderer<?, ?, ?> renderer) {
        try {
            return LAYERS == null ? null : (List<RenderLayer>) LAYERS.get(renderer);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** Glowing eyes go out, wool falls off, skin markings rot away; armour and clothes stay. */
    @SuppressWarnings("rawtypes")
    private static boolean hideLayer(RenderLayer layer, CorpseKind kind, boolean burnt, float decay) {
        if (layer instanceof EyesLayer || layer instanceof EnergySwirlLayer) return true;
        String name = layer.getClass().getSimpleName();
        if (name.contains("Eyes") || name.contains("Emissive") || name.contains("Glow")) return true;
        // fire takes wool, fur, skin markings and cloth outfits (armour survives)
        if (burnt && (layer instanceof SheepWoolLayer || layer instanceof HorseMarkingLayer || layer instanceof TropicalFishPatternLayer
                || layer instanceof DrownedOuterLayer || layer instanceof MushroomCowMushroomLayer || name.contains("Profession")
                || layer instanceof net.minecraft.client.renderer.entity.layers.LlamaDecorLayer)) {
            return true;
        }
        if (kind != CorpseKind.FLESH && kind != CorpseKind.NO_BONES) return false;
        if (layer instanceof SheepWoolLayer) return decay > 0.38F;
        if (layer instanceof HorseMarkingLayer || layer instanceof TropicalFishPatternLayer) return decay > 0.3F;
        if (layer instanceof DrownedOuterLayer) return decay > 0.5F;
        if (layer instanceof MushroomCowMushroomLayer) return decay > 0.45F;
        return false;
    }

    /**
     * Whatever grows on old remains (mushrooms, moss, roots, snow, cobwebs), drawn upright on the
     * side of the body facing up. Called inside the body's frame, centred on its middle.
     */
    private void submitGrowths(CorpseEntity corpse, PoseStack ps, SubmitNodeCollector out, int light) {
        ListTag list = corpse.growths();
        if (list.isEmpty()) return;
        org.joml.Quaternionf inv = new org.joml.Quaternionf(corpse.orientation()).conjugate();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompoundOrEmpty(i);
            net.minecraft.world.level.block.Block block = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                    .getValue(Identifier.tryParse(t.getStringOr("Block", "minecraft:air")));
            if (block == null || block == net.minecraft.world.level.block.Blocks.AIR) continue;
            float sc = t.getFloatOr("Scale", 0F);
            ps.pushPose();
            ps.translate(t.getFloatOr("X", 0F), t.getFloatOr("Y", 0F) + corpse.bodyHeight() / 2F, t.getFloatOr("Z", 0F));
            ps.rotate(inv); // stand up straight in the world, whichever way the body lies
            ps.rotateDegrees(Axis.YP, t.getFloatOr("Yaw", 0F));
            ps.scale(sc, sc, sc);
            ps.translate(-0.5, 0, -0.5);
            try {
                BlockModelRenderState bs = new BlockModelRenderState();
                blocks.update(bs, block.defaultBlockState(), BLOCK_CONTEXT);
                bs.submit(ps, out, light, OverlayTexture.NO_OVERLAY, 0);
            } catch (Throwable ignored) {
                // a block that can't be drawn on its own is left off
            }
            ps.popPose();
        }
    }

    /** Arrows stay stuck where they went in. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void submitArrows(CorpseEntity corpse, CorpseClient cc, PoseStack ps, SubmitNodeCollector out, int light, CameraRenderState camera) {
        ListTag arrows = corpse.arrows();
        if (arrows.isEmpty()) return;
        for (int i = 0; i < arrows.size(); i++) {
            CompoundTag a = arrows.getCompoundOrEmpty(i);
            AbstractArrow e = arrowEntity(corpse, cc, a);
            if (e == null) continue;
            float dx = a.getFloatOr("DX", 0F), dy = a.getFloatOr("DY", 0F), dz = a.getFloatOr("DZ", 0F);
            float yRot = (float) (Mth.atan2(dx, dz) * Mth.RAD_TO_DEG);
            float xRot = (float) (Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
            e.setYRot(yRot);
            e.yRotO = yRot;
            e.setXRot(xRot);
            e.xRotO = xRot;
            ps.pushPose();
            // an arrow is drawn mostly behind its position (the tip is ~0.22 in front), so pushing the
            // position a little past the wound buries the tip in the body like a real hit
            ps.translate(a.getFloatOr("X", 0F) + dx * 0.14F, a.getFloatOr("Y", 0F) + dy * 0.14F, a.getFloatOr("Z", 0F) + dz * 0.14F);
            try {
                EntityRenderer r = entityRenderDispatcher.getRenderer(e);
                EntityRenderState s = r.createRenderState(e, 0F);
                s.lightCoords = light;
                r.submit(s, ps, out, camera);
            } catch (Throwable ignored) {
                // skip an arrow that can't be drawn
            }
            ps.popPose();
        }
    }

    private static AbstractArrow arrowEntity(CorpseEntity corpse, CorpseClient cc, CompoundTag a) {
        if (a.getIntOr("Kind", 0) == StuckArrows.KIND_SPECTRAL) {
            if (cc.spectral == null) cc.spectral = new SpectralArrow(corpse.level(), 0, 0, 0, new net.minecraft.world.item.ItemStack(
                    net.minecraft.world.item.Items.SPECTRAL_ARROW), null);
            return cc.spectral;
        }
        if (cc.arrow == null) cc.arrow = new Arrow(corpse.level(), 0, 0, 0, new net.minecraft.world.item.ItemStack(
                net.minecraft.world.item.Items.ARROW), null);
        if (a.contains("Item")) {
            // a tipped arrow shows its potion colour (it takes it from the arrow item it was shot as)
            net.minecraft.world.item.ItemStack item = com.harold.corpsedecay.Nbt.stack(a.getCompoundOrEmpty("Item"));
            if (!item.isEmpty()) return new Arrow(corpse.level(), 0, 0, 0, item, null);
        }
        return cc.arrow;
    }
}
