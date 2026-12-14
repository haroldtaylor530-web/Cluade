package com.harold.corpsedecay.client;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.entity.LivingEntity;

/**
 * Active only while a corpse's models are being drawn (vanilla queues them; see
 * ModelFeatureRendererMixin). Mixins read it to pose the limbs (in every model
 * drawn on the body: armour, clothes, fur...) and to swap in the decay texture. Whatever it
 * changes on shared model parts is put back when the corpse is done drawing, so live mobs that
 * use the same model are never affected.
 */
public final class RenderContext {
    /** Carries a corpse's context on its stand-in mob's render state, through vanilla's queued drawing. */
    public static final net.minecraft.util.context.ContextKey<RenderContext> KEY = new net.minecraft.util.context.ContextKey<>(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(com.harold.corpsedecay.CorpseDecay.MODID, "corpse"));

    public static RenderContext current;

    public final LivingEntity puppet;
    private final RenderType renderType;
    private final Map<String, float[]> poses = new HashMap<>();
    private final Map<ModelPart, float[]> saved = new IdentityHashMap<>();
    private final java.util.Set<String> hidden = new java.util.HashSet<>();
    private final Map<ModelPart, Boolean> savedSkip = new IdentityHashMap<>();

    public RenderContext(LivingEntity puppet, RenderType renderType) {
        this.puppet = puppet;
        this.renderType = renderType;
    }

    public void pose(String name, float x, float y, float z) {
        poses.put(name, new float[] {x, y, z});
    }

    /** Leaves this part (and everything attached to it) out, in every model drawn on the body. */
    public void hide(String name) {
        hidden.add(name);
    }

    public RenderType renderType() {
        return renderType;
    }

    /** Called from ModelPart.translateAndRotate. */
    public void apply(ModelPart part, String name) {
        if (name == null) return;
        if (!hidden.isEmpty() && hidden.contains(name)) skip(part);
        float[] r = poses.get(name);
        if (r == null) return;
        saved.computeIfAbsent(part, p -> new float[] {p.xRot, p.yRot, p.zRot});
        part.xRot = r[0];
        part.yRot = r[1];
        part.zRot = r[2];
    }

    private void skip(ModelPart part) {
        savedSkip.putIfAbsent(part, part.skipDraw);
        part.skipDraw = true;
        for (ModelPart c : ModelInfo.childrenOf(part).values()) skip(c);
    }

    public void begin() {
        current = this;
    }

    public void end() {
        current = null;
        for (Map.Entry<ModelPart, float[]> e : saved.entrySet()) {
            ModelPart p = e.getKey();
            float[] r = e.getValue();
            p.xRot = r[0];
            p.yRot = r[1];
            p.zRot = r[2];
        }
        saved.clear();
        for (Map.Entry<ModelPart, Boolean> e : savedSkip.entrySet()) e.getKey().skipDraw = e.getValue();
        savedSkip.clear();
    }
}
