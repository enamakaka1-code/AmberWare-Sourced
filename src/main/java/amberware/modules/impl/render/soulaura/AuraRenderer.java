package amberware.modules.impl.render.soulaura;

import amberware.modules.impl.render.SoulAura;
import amberware.modules.impl.render.cosmetics.CosmeticLayers;
import amberware.modules.impl.render.cosmetics.Mesh;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.util.HashMap;
import java.util.Map;

public final class AuraRenderer {
    private static final float FEET = -1.5f;

    private final SoulAura aura;
    private static final class React {
        float danger, combat;
        long last;
    }

    private final Map<Integer, React> reactivity = new HashMap<>();

    public AuraRenderer(SoulAura aura) {
        this.aura = aura;
    }

    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state,
                       LivingEntity entity, float fade) {
        float time = (System.nanoTime() % 1_000_000_000_000L) / 1e9f;
        React react = react(state.id, entity);
        float danger = react.danger, combat = react.combat;
        float speed = aura.speed.getValue() * (1f + danger * 1.2f + combat * 0.8f);
        float glow = aura.intensity.getValue() * fade * (1f + combat * 0.6f);
        if (aura.flicker.isValue()) {
            glow *= 0.82f + 0.12f * MathHelper.sin(time * 11f + state.id) + 0.06f * MathHelper.sin(time * 27f);
        }
        float height = aura.height.getValue() * (1f + combat * 0.25f);
        float radius = aura.radius.getValue();
        int strands = Math.max(1, aura.strands.getInt());
        int steps = aura.segments();
        float width = aura.width.getValue();
        float twist = aura.twist.getValue();
        float spin = time * speed;
        float finalGlow = glow;

        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180f));
        queue.submitCustom(matrices, CosmeticLayers.GLOW, (entry, vc) -> {
            Mesh m = new Mesh(vc, entry);
            for (int s = 0; s < strands; s++) {
                float offset = s * MathHelper.TAU / strands;
                float px = 0, py = 0, pz = 0;
                for (int k = 0; k <= steps; k++) {
                    float h = k / (float) steps;
                    float angle = offset + spin + h * twist * MathHelper.TAU;
                    float r = radius * (1f - 0.4f * h) + 0.05f * MathHelper.sin(time * 3f + h * 8f + s);
                    float x = MathHelper.cos(angle) * r, y = FEET + h * height, z = MathHelper.sin(angle) * r;
                    if (k > 0) {
                        float fadeUp = MathHelper.sin(h * MathHelper.PI);
                        int core = tint(s * 60 + k * 6, danger, 0.75f * finalGlow * fadeUp);
                        int halo = tint(s * 60 + k * 6, danger, 0.22f * finalGlow * fadeUp);
                        m.beam(px, py, pz, x, y, z, width, core, core);
                        m.beam(px, py, pz, x, y, z, width * 3.2f, halo, halo);
                    }
                    px = x;
                    py = y;
                    pz = z;
                }
            }
            if (aura.disc.isValue()) {
                float dr = radius * aura.discSize.getValue();
                m.disc(FEET + 0.02f, dr, 48, tint(0, danger, 0.4f * finalGlow), tint(0, danger, 0f));
                int dashes = 18;
                float rot = -spin * 0.5f;
                m.ring(FEET + 0.03f, dr * 0.78f, dr * 0.86f, dashes * 2, rot,
                        i -> i % 2 == 0 ? tint(i * 10, danger, 0.65f * finalGlow) : 0,
                        i -> i % 2 == 0 ? tint(i * 10, danger, 0.65f * finalGlow) : 0);
                m.ring(FEET + 0.03f, dr * 0.92f, dr * 0.95f, 64, 0f,
                        i -> tint(i * 6, danger, 0.4f * finalGlow), i -> tint(i * 6, danger, 0.4f * finalGlow));
            }
            if (aura.embers.isValue()) {
                int count = aura.emberCount.getInt();
                for (int i = 0; i < count; i++) {
                    float life = fract(time * (0.25f + 0.35f * hash(i)) * (0.6f + speed * 0.4f) + hash(i + 17));
                    float angle = hash(i + 33) * MathHelper.TAU + time * 0.8f;
                    float r = radius * (0.5f + 0.6f * hash(i + 51)) * (1f - life * 0.3f);
                    float y = FEET + life * height * 1.1f;
                    float a = MathHelper.sin(life * MathHelper.PI) * finalGlow;
                    m.sparkle(MathHelper.cos(angle) * r, y, MathHelper.sin(angle) * r, 0.045f * (1f - life * 0.6f),
                            tint(i * 30, danger, a));
                }
            }
        });
        matrices.pop();
    }

    private React react(int id, LivingEntity entity) {
        long now = System.nanoTime();
        if (reactivity.size() > 64) reactivity.clear();
        React slot = reactivity.computeIfAbsent(id, k -> new React());
        float dt = slot.last == 0 ? 0f : Math.min(0.1f, (now - slot.last) / 1e9f);
        slot.last = now;
        float dangerTarget = 0f, combatTarget = 0f;
        if (entity != null) {
            if (aura.healthReactive.isValue() && entity.getMaxHealth() > 0) {
                float health = MathHelper.clamp(entity.getHealth() / entity.getMaxHealth(), 0f, 1f);
                dangerTarget = (float) Math.pow(1f - health, 1.5);
            }
            if (aura.combatBoost.isValue() && (entity.hurtTime > 0 || entity.handSwinging)) combatTarget = 1f;
        }
        slot.danger += (dangerTarget - slot.danger) * (1f - (float) Math.exp(-dt * 3f));
        float rate = combatTarget > slot.combat ? 12f : 1.6f;
        slot.combat += (combatTarget - slot.combat) * (1f - (float) Math.exp(-dt * rate));
        return slot;
    }

    private int tint(int index, float danger, float alpha) {
        int base = aura.color.get(index);
        if (danger > 0.01f) base = FxColor.overCol(base, aura.dangerColor.getColor() | 0xFF000000, danger);
        return FxColor.replAlpha(base, MathHelper.clamp(alpha, 0f, 1f));
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }

    private static float hash(int n) {
        int h = n * 374761393 + 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }
}
