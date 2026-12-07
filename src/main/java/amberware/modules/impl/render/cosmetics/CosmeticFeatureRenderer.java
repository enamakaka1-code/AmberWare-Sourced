package amberware.modules.impl.render.cosmetics;

import amberware.modules.impl.render.ChinaHat;
import amberware.modules.impl.render.Halo;
import amberware.modules.impl.render.SoulAura;
import amberware.modules.impl.render.Wings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

import java.util.function.Supplier;

public class CosmeticFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    @SuppressWarnings("unchecked")
    private static final Supplier<PlayerCosmetic>[] COSMETICS = new Supplier[]{
            SoulAura::getInstance, Wings::getInstance, ChinaHat::getInstance, Halo::getInstance
    };

    public CosmeticFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state,
                       float limbAngle, float limbDistance) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || state.invisible) return;
        Entity raw = mc.world.getEntityById(state.id);
        LivingEntity entity = raw instanceof LivingEntity living ? living : null;
        for (Supplier<PlayerCosmetic> supplier : COSMETICS) {
            PlayerCosmetic cosmetic;
            try {
                cosmetic = supplier.get();
            } catch (RuntimeException notRegistered) {
                continue;
            }
            if (cosmetic == null) continue;
            float alpha = cosmetic.visibility(state);
            if (alpha <= 0.004f) continue;
            matrices.push();
            cosmetic.render(matrices, queue, state, getContextModel(), entity, alpha);
            matrices.pop();
        }
    }
}
