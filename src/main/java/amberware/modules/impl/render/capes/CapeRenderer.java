package amberware.modules.impl.render.capes;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

public final class CapeRenderer {
    public record Style(Identifier texture, float opacity, boolean fullbright) {}

    private CapeRenderer() {}

    public static void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                              PlayerEntityRenderState state, BipedEntityModel<PlayerEntityRenderState> capeModel,
                              Style style, boolean humanoidArmor) {
        int alpha = Math.round(Math.max(0f, Math.min(1f, style.opacity())) * 255f);
        RenderLayer layer = alpha < 255
                ? RenderLayers.entityTranslucent(style.texture())
                : RenderLayers.entityCutout(style.texture());
        matrices.push();
        if (humanoidArmor) matrices.translate(0.0F, -0.053125F, 0.06875F);
        queue.submitModel(capeModel, state, matrices, layer,
                style.fullbright() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light,
                OverlayTexture.DEFAULT_UV, (alpha << 24) | 0xFFFFFF, null, state.outlineColor, null);
        matrices.pop();
    }
}
