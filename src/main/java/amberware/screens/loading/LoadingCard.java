package amberware.screens.loading;

import amberware.screens.menu.GlassUI;
import amberware.util.render.Render2D;

import static amberware.screens.menu.GlassUI.*;

public final class LoadingCard {
    private LoadingCard() {
    }

    public static void draw(float sw, float sh, String status, String detail, float progress, float time, float alpha) {
        if (alpha <= 0.01f) return;
        float logoW = 240f;
        float logoH = logoW * (amberware.screens.menu.MenuStyle.LOGO_H / amberware.screens.menu.MenuStyle.LOGO_W);
        float cx = sw / 2f;
        float top = sh / 2f - (logoH + 44f) / 2f - 8f;

        float breathe = 0.75f + 0.25f * (float) Math.sin(time * 1.6f);
        Render2D.softGlow(cx - logoW * 0.32f, top + logoH * 0.30f, logoW * 0.64f, logoH * 0.40f, logoH * 0.2f, 40f,
                argb(ACCENT, 0.22f * breathe * alpha));

        float intro = GlassUI.easeOut(time / 0.7f);
        float w = logoW * (0.96f + 0.04f * intro);
        GlassUI.logo(cx, top + (1f - intro) * 6f, w, alpha * intro);

        float barW = 180f, barH = 3f;
        float barY = top + logoH + 12f;
        float barA = alpha * GlassUI.easeOut((time - 0.25f) / 0.5f);
        GlassUI.progress(cx - barW / 2f, barY, barW, barH, progress, time, barA);

        if (status != null) {
            String text = progress >= 0f ? status + "  " + Math.round(Math.min(1f, progress) * 100f) + "%" : status;
            BODY.drawCentered(text, cx, barY + 10f, 6.6f, argb(TEXT_DIM, barA));
        }
        if (detail != null && !detail.isEmpty()) {
            BODY.drawCentered(detail, cx, barY + 21f, 5.8f, argb(TEXT_FAINT, barA));
        }
    }

    public static void screen(String status, String detail, float progress, long openedAtMs) {
        float time = (net.minecraft.util.Util.getMeasuringTimeMs() - openedAtMs) / 1000f;
        float sw = Render2D.getFixedScaledWidth(), sh = Render2D.getFixedScaledHeight();
        Render2D.beginOverlay();
        amberware.screens.menu.MenuScene.tick();
        amberware.screens.menu.MenuScene.render(1f);
        vignette(sw, sh, 1f);
        draw(sw, sh, status, detail, progress, time, Math.min(1f, time / 0.25f));
        Render2D.endOverlay();
    }

    public static void vignette(float sw, float sh, float alpha) {
        Render2D.rect(0f, 0f, sw, sh, argb(0x07050D, 0.35f * alpha));
        GlassUI.vgrad(0f, sh * 0.6f, sw, sh * 0.4f, argb(0x07050D, 0f), argb(0x07050D, 0.45f * alpha), 0f);
    }
}
