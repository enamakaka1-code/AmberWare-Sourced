package amberware.screens.hud;

import amberware.client.draggables.AbstractHudElement;
import amberware.modules.impl.render.Hud;
import amberware.modules.impl.render.SusChunks;
import amberware.util.ColorUtil;
import amberware.util.animations.Direction;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.shader.Scissor;
import net.minecraft.client.gui.DrawContext;

import java.util.List;

public class SusChunksHud extends AbstractHudElement {
    private static final float ROW = 19f;
    private static final float ROW_EXTRAS = 25f;

    private final Spring width = new Spring();
    private final Spring height = new Spring();
    private long last = System.currentTimeMillis();

    public SusChunksHud() {
        super("SusChunks", 10, 120, 130, 40, true);
        stopAnimation();
    }

    @Override
    public float getRoundingRadius() {
        Hud hud = Hud.getInstance();
        return hud == null ? 3f : hud.panelRadius(getHeight());
    }

    @Override
    public boolean visible() {
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        SusChunks module = SusChunks.getInstance();
        if (mc.player != null && module != null && module.isState() && module.showHudList()) startAnimation();
        else stopAnimation();
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        Hud hud = Hud.getInstance();
        SusChunks module = SusChunks.getInstance();
        if (hud == null || !hud.isState() || module == null || alpha <= 0) return;

        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        float a = alpha / 255f;

        List<SusChunks.Row> rows = module.topRows();
        float targetW = 130f;
        float content = 0f;
        for (SusChunks.Row row : rows) {
            float line1 = HudKit.width(coords(row), HudKit.TEXT) + 5f + Fonts.REGULAR.getWidth(meta(row), 5f);
            float line2 = Fonts.REGULAR.getWidth(row.storage(), 5.2f);
            float line3 = Fonts.REGULAR.getWidth("+ " + row.extras(), 5f);
            targetW = Math.max(targetW, Math.max(line1, Math.max(line2, line3)) + 22f + HudKit.width("100", HudKit.SMALL) + HudKit.PAD * 2f);
            content += row.extras().isEmpty() ? ROW : ROW_EXTRAS;
        }
        if (rows.isEmpty()) content = HudKit.ROW;

        float w = width.update(targetW, dt);
        float h = height.update(HudKit.HEADER + 1f + content + 3f, dt);
        float x = getX(), y = getY();
        setWidth((int) Math.ceil(w));
        setHeight((int) Math.ceil(h));

        HudKit.panel(x, y, w, h, a);
        HudKit.header(x, y, w, "Bases", String.valueOf(rows.size()), a);
        Scissor.enable(x, y, w, h, 2);

        float rowY = HudKit.rowY(y, 0f);
        float rx = x + HudKit.PAD;
        float rw = w - HudKit.PAD * 2f;
        if (rows.isEmpty()) {
            HudKit.draw("Nothing nearby yet", rx, HudKit.ty(rowY + HudKit.ROW / 2f, HudKit.SMALL), HudKit.SMALL, HudKit.faint(a));
        }
        for (SusChunks.Row row : rows) {
            boolean extras = !row.extras().isEmpty();
            float rowH = extras ? ROW_EXTRAS : ROW;
            int accent = module.scoreColor(row.score(), 255);

            Render2D.rect(rx, rowY + 3f, 1.5f, rowH - 6f, ColorUtil.applyAlpha(accent, a), 0f);
            String coords = coords(row);
            float tx = rx + 6f;
            HudKit.draw(coords, tx, rowY + 2.5f, HudKit.TEXT, HudKit.text(a));
            Fonts.REGULAR.draw(meta(row), tx + HudKit.width(coords, HudKit.TEXT) + 5f, rowY + 3.2f, 5f, HudKit.faint(a));
            Fonts.REGULAR.draw(row.storage(), tx, rowY + 10f, 5.2f, HudKit.muted(a));
            if (extras) Fonts.REGULAR.draw("+ " + row.extras(), tx, rowY + 16.5f, 5f, HudKit.faint(a));
            HudKit.drawRight(String.valueOf(Math.round(row.score())), rx + rw, rowY + rowH / 2f - 2.6f, HudKit.SMALL, ColorUtil.applyAlpha(accent, a));
            rowY += rowH;
        }
        Scissor.disable();
    }

    private static String coords(SusChunks.Row row) {
        return row.x() + ", " + row.z();
    }

    private static String meta(SusChunks.Row row) {
        String distance = row.distance() >= 10_000 ? String.format("%.1fk", row.distance() / 1000f) : row.distance() + "m";
        return row.chunks() > 1 ? distance + " · " + row.chunks() + " chunks" : distance;
    }
}
