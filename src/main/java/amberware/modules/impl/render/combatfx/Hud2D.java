package amberware.modules.impl.render.combatfx;

import amberware.Initialization;
import amberware.util.render.fx.FxColor;

public final class Hud2D {
    private Hud2D() {}

    public static void line(float x0, float y0, float x1, float y1, float thickness, int colour) {
        if (FxColor.alpha(colour) == 0) return;
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy) + thickness * 0.5f;
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
        float cx = (x0 + x1) / 2.0f, cy = (y0 + y1) / 2.0f;
        Initialization.getInstance().getManager().getRenderCore().getTexturePipeline()
                .drawTexture(CombatTextures.WHITE, cx - len / 2.0f, cy - thickness / 2.0f, len, thickness, 0f, 0f, 1f, 1f,
                        new int[]{colour, colour, colour, colour}, new float[]{0f, 0f, 0f, 0f}, 1f, angle);
    }
}
