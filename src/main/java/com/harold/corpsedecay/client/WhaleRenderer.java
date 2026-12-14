package com.harold.corpsedecay.client;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.harold.corpsedecay.CorpseDecay;
import com.harold.corpsedecay.corpse.WhaleRemainsEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** Draws a whale's skeleton lying on the sea floor, and what's growing on it. */
public class WhaleRenderer extends EntityRenderer<WhaleRemainsEntity, WhaleRenderer.State> {
    static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(CorpseDecay.MODID, "textures/entity/whale_bone.png");
    private static final Map<String, WhaleSkeleton> CACHE = new HashMap<>();
    private static final BlockDisplayContext BLOCK_CONTEXT = BlockDisplayContext.create();

    public static class State extends EntityRenderState {
        WhaleSkeleton skeleton;
        float facing;
        float time;
    }

    private final BlockModelResolver blocks;

    public WhaleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0F;
        this.blocks = ctx.getBlockModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(WhaleRemainsEntity e, State st, float partial) {
        super.extractRenderState(e, st, partial);
        st.skeleton = skeleton(e);
        st.facing = e.facing();
        st.time = (e.tickCount + partial) / 20F;
    }

    static WhaleSkeleton skeleton(WhaleRemainsEntity e) {
        String key = e.kind() + "|" + e.length() + "|" + e.seed() + "|" + e.whole() + "|" + e.flesh();
        if (CACHE.size() > 64) CACHE.clear();
        return CACHE.computeIfAbsent(key, k -> WhaleSkeleton.build(e.kind(), e.length(), e.seed(), e.whole(), e.flesh()));
    }

    @Override
    public void submit(State st, PoseStack ps, SubmitNodeCollector out, CameraRenderState camera) {
        WhaleSkeleton s = st.skeleton;
        if (s == null) return;
        int light = st.lightCoords;
        float time = st.time;
        ps.pushPose();
        ps.rotate(Axis.YP, -st.facing);
        out.submitCustomGeometry(ps, RenderTypes.entityCutout(TEXTURE), (pose, vc) -> {
            for (WhaleSkeleton.Bone b : s.bones) cube(vc, pose, b, light);
            for (WhaleSkeleton.Creature c : s.creatures) {
                for (WhaleSkeleton.Bone b : WhaleSkeleton.pose(c, time)) cube(vc, pose, b, light);
            }
        });
        for (WhaleSkeleton.Growth g : s.growths) {
            ps.pushPose();
            ps.translate(g.pos().x, g.pos().y, g.pos().z);
            ps.rotateDegrees(Axis.YP, g.yaw());
            ps.scale(g.scale(), g.scale(), g.scale());
            ps.translate(-0.5, 0, -0.5);
            try {
                BlockModelRenderState bs = new BlockModelRenderState();
                blocks.update(bs, g.state(), BLOCK_CONTEXT);
                bs.submit(ps, out, light, OverlayTexture.NO_OVERLAY, 0);
            } catch (Throwable ignored) {
                // leave it off
            }
            ps.popPose();
        }
        ps.popPose();
        super.submit(st, ps, out, camera);
    }

    private static final int[][] FACES = {
            // normal, then four corners as signs of x, y, z
            {0, 1, 0, -1, 1, -1, -1, 1, 1, 1, 1, 1, 1, 1, -1},
            {0, -1, 0, -1, -1, 1, -1, -1, -1, 1, -1, -1, 1, -1, 1},
            {1, 0, 0, 1, -1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1},
            {-1, 0, 0, -1, -1, 1, -1, 1, 1, -1, 1, -1, -1, -1, -1},
            {0, 0, 1, 1, -1, 1, 1, 1, 1, -1, 1, 1, -1, -1, 1},
            {0, 0, -1, -1, -1, -1, -1, 1, -1, 1, 1, -1, 1, -1, -1},
    };
    private static final float[][] UV = {{0, 1}, {0, 0}, {1, 0}, {1, 1}};

    static void cube(VertexConsumer vc, PoseStack.Pose pose, WhaleSkeleton.Bone b, int light) {
        Matrix4f m = new Matrix4f(pose.pose()).mul(b.at());
        Matrix3f n = new Matrix3f(pose.normal()).mul(new Matrix3f(b.at()));
        Vector3f h = new Vector3f(b.size()).mul(0.5F);
        int rgb = b.rgb();
        for (int[] f : FACES) {
            Vector3f nn = n.transform(new Vector3f(f[0], f[1], f[2])).normalize();
            float shadeFace = f[1] == -1 ? 0.7F : 1F;
            int cr = Math.round(((rgb >> 16) & 255) * shadeFace), cg = Math.round(((rgb >> 8) & 255) * shadeFace), cb = Math.round((rgb & 255) * shadeFace);
            for (int k = 0; k < 4; k++) {
                float x = f[3 + k * 3] * h.x, y = f[4 + k * 3] * h.y, z = f[5 + k * 3] * h.z;
                Vector3f p = m.transformPosition(new Vector3f(x, y, z));
                vc.addVertex(p.x, p.y, p.z).setColor(cr, cg, cb, 255).setUv(UV[k][0], UV[k][1])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nn.x, nn.y, nn.z);
            }
        }
    }
}
