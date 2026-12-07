package amberware.modules.impl.render.chinahat;

import amberware.modules.impl.render.ChinaHat;
import amberware.modules.impl.render.cosmetics.CosmeticLayers;
import amberware.modules.impl.render.cosmetics.Mesh;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public final class HatRenderer {
    private final ChinaHat hat;

    public HatRenderer(ChinaHat hat) {
        this.hat = hat;
    }

    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state,
                       PlayerEntityModel model, float fade) {
        HatProfile profile = HatProfile.of(hat.shape.getSelected());
        int segments = hat.segments();
        int rings = profile.rings();
        float width = hat.width.getValue();
        float height = Math.max(0.001f, hat.height.getValue());
        float alpha = hat.opacity.getValue() * fade;
        float time = (System.nanoTime() % 1_000_000_000_000L) / 1e9f;
        String fill = hat.fill.getSelected();
        boolean banded = profile.rings() > 6;

        float[][] px = new float[rings][segments + 1];
        float[][] py = new float[rings][segments + 1];
        float[][] pz = new float[rings][segments + 1];
        int[][] col = new int[rings][segments + 1];
        for (int k = 0; k < rings; k++) {
            float r = profile.radius[k] * width;
            float y = profile.height[k] * height;
            float lean = profile.lean[k] * height;
            float shade = 0.72f + 0.28f * (k / (float) Math.max(1, rings - 1));
            for (int s = 0; s <= segments; s++) {
                float a = s * MathHelper.TAU / segments;
                px[k][s] = -MathHelper.sin(a) * r + lean;
                py[k][s] = y;
                pz[k][s] = MathHelper.cos(a) * r;
                int base = hat.colorAt(s, segments, 1f);
                if (banded && (k == 1 || k == 2)) base = hat.colorAt(s + segments / 2, segments, 1f);
                float a2 = alpha;
                switch (fill) {
                    case "Stripes" -> {
                        if ((s / Math.max(1, segments / 16)) % 2 == 1) {
                            a2 *= 0.3f;
                            base = FxColor.multDark(base, 0.6f);
                        }
                    }
                    case "Hologram" -> {
                        float scan = fract(y * 14f / height - time * 1.6f);
                        a2 *= 0.25f + 0.75f * (scan < 0.45f ? 1f : 0.2f);
                        a2 *= 0.85f + 0.15f * MathHelper.sin(time * 37f);
                    }
                    default -> { }
                }
                col[k][s] = FxColor.replAlpha(FxColor.multDark(base, shade), MathHelper.clamp(a2, 0f, 1f));
            }
        }

        matrices.push();
        place(matrices, state, model);

        queue.submitCustom(matrices, CosmeticLayers.SOFT, (entry, vc) -> {
            Mesh m = new Mesh(vc, entry);
            for (int k = 0; k < rings - 1; k++) {
                for (int s = 0; s < segments; s++) {
                    m.quad(px[k][s], py[k][s], pz[k][s], col[k][s],
                            px[k][s + 1], py[k][s + 1], pz[k][s + 1], col[k][s + 1],
                            px[k + 1][s + 1], py[k + 1][s + 1], pz[k + 1][s + 1], col[k + 1][s + 1],
                            px[k + 1][s], py[k + 1][s], pz[k + 1][s], col[k + 1][s]);
                }
            }
        });

        if (fill.equals("Hologram")) {
            queue.submitCustom(matrices, CosmeticLayers.GLOW, (entry, vc) -> {
                Mesh m = new Mesh(vc, entry);
                for (int k = 0; k < rings - 1; k++) {
                    for (int s = 0; s < segments; s++) {
                        m.quad(px[k][s], py[k][s], pz[k][s], FxColor.multAlpha(col[k][s], 0.35f),
                                px[k][s + 1], py[k][s + 1], pz[k][s + 1], FxColor.multAlpha(col[k][s + 1], 0.35f),
                                px[k + 1][s + 1], py[k + 1][s + 1], pz[k + 1][s + 1], FxColor.multAlpha(col[k + 1][s + 1], 0.35f),
                                px[k + 1][s], py[k + 1][s], pz[k + 1][s], FxColor.multAlpha(col[k + 1][s], 0.35f));
                    }
                }
            });
        }

        int brim = profile.brim();
        if (hat.rim.isValue()) {
            queue.submitCustom(matrices, CosmeticLayers.LINES, (entry, vc) -> {
                Mesh m = new Mesh(vc, entry);
                for (int s = 0; s < segments; s++) {
                    m.line(px[brim][s], py[brim][s], pz[brim][s], FxColor.replAlpha(col[brim][s], fade),
                            px[brim][s + 1], py[brim][s + 1], pz[brim][s + 1], FxColor.replAlpha(col[brim][s + 1], fade));
                }
            });
        }
        if (hat.rimGlow.isValue()) {
            float r = profile.radius[brim] * width;
            float y = profile.height[brim] * height;
            queue.submitCustom(matrices, CosmeticLayers.GLOW, (entry, vc) -> {
                Mesh m = new Mesh(vc, entry);
                m.ring(y, r, r + width * 0.28f, segments, 0f,
                        i -> FxColor.replAlpha(hat.colorAt(i, segments, 1f), 0.45f * fade),
                        i -> FxColor.replAlpha(hat.colorAt(i, segments, 1f), 0f));
            });
        }
        matrices.pop();
    }

    private void place(MatrixStack matrices, PlayerEntityRenderState state, PlayerEntityModel model) {
        ModelPart head = model.head;
        if (hat.followHead.isValue()) {
            head.applyTransform(matrices);
        } else {
            matrices.translate(head.originX / 16f, head.originY / 16f, head.originZ / 16f);
        }
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180f));
        float bounce = 0f;
        if (hat.wobble.getValue() > 0f) {
            float swing = state.limbSwingAnimationProgress * 0.6662f * 2f;
            bounce = Math.abs(MathHelper.sin(swing)) * state.limbSwingAmplitude * 0.06f * hat.wobble.getValue();
        }
        matrices.translate(0f, 0.5f + hat.lift.getValue() + bounce, 0f);
        float spin = hat.spin.getValue();
        if (spin > 0f) {
            float angle = (System.nanoTime() / 1e9f * spin) % 360f;
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(angle));
        }
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }
}
