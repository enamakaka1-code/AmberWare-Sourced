package amberware.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import amberware.client.draggables.AbstractHudElement;
import amberware.modules.impl.render.Hud;
import amberware.screens.clickgui.window.ThemedLogo;
import amberware.util.ColorUtil;
import amberware.util.render.Render2D;
import amberware.util.tps.TPSCalculate;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class Watermark extends AbstractHudElement {
    static final float H = 16f;
    static final float GAP = 2f;
    static final float SEP = 11f;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private final RollingText fps = new RollingText();
    private final RollingText ping = new RollingText();
    private final RollingText tps = new RollingText();
    private final Spring width = new Spring();

    private long last = System.currentTimeMillis();

    private record Item(String value, String unit, int valueColor, RollingText roll) {
        float width() {
            float w = HudKit.width(value, HudKit.TEXT);
            if (unit != null) w += 1.5f + HudKit.width(unit, HudKit.SMALL);
            return w;
        }
    }

    public Watermark() {
        super("Watermark", 6, 6, 200, (int) H, true);
        startAnimation();
    }

    @Override
    public float getRoundingRadius() {
        Hud hud = Hud.getInstance();
        return hud == null ? 3f : hud.panelRadius(H);
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        Hud hud = Hud.getInstance();
        if (alpha <= 0 || hud == null || !hud.isState()) return;

        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;

        float a = alpha / 255f;
        float x = getX();
        float y = getY();
        float cy = y + H / 2f;
        List<Item> items = items(hud, a);
        float logoW = 9f + 4f + HudKit.width("AmberWare", HudKit.TEXT);

        if (hud.splitBars()) {
            float cx = x;
            HudKit.panel(cx, y, logoW + 12f, H, a);
            logo(hud, cx + 6f, cy, a);
            cx += logoW + 12f + GAP;
            for (Item item : items) {
                float w = item.width() + 12f;
                HudKit.panel(cx, y, w, H, a);
                drawItem(item, cx + 6f, cy);
                cx += w + GAP;
            }
            setWidth((int) Math.ceil(cx - GAP - x));
            setHeight((int) H);
            return;
        }

        float target = 6f + logoW;
        for (Item item : items) target += SEP + item.width();
        target += 6f;
        float w = width.update(target, dt);

        HudKit.panel(x, y, w, H, a);
        logo(hud, x + 6f, cy, a);
        float cx = x + 6f + logoW;
        for (Item item : items) {
            Render2D.rect(cx + SEP / 2f - 0.25f, cy - 3.5f, 0.5f, 7f, ColorUtil.rgba(255, 255, 255, (int) (28 * a)), 0f);
            cx += SEP;
            drawItem(item, cx, cy);
            cx += item.width();
        }
        setWidth((int) Math.ceil(w));
        setHeight((int) H);
    }

    private List<Item> items(Hud hud, float a) {
        List<Item> list = new ArrayList<>();
        int text = HudKit.text(a);
        if (hud.watermarkItems.isSelected("Name")) {
            String name = mc.getSession() != null ? mc.getSession().getUsername() : "Player";
            list.add(new Item(name, null, text, null));
        }
        if (hud.watermarkItems.isSelected("FPS")) {
            list.add(new Item(String.valueOf(mc.getCurrentFps()), "fps", text, fps));
        }
        if (hud.watermarkItems.isSelected("Ping")) {
            int latency = latency();
            int color = latency >= 200 ? ColorUtil.rgba(248, 113, 113, (int) (255 * a))
                    : latency >= 120 ? ColorUtil.rgba(251, 191, 36, (int) (255 * a)) : text;
            list.add(new Item(String.valueOf(latency), "ms", color, ping));
        }
        if (hud.watermarkItems.isSelected("Time")) {
            list.add(new Item(LocalTime.now().format(CLOCK), null, text, null));
        }
        if (hud.watermarkItems.isSelected("TPS")) {
            float value = TPSCalculate.getInstance() != null ? TPSCalculate.getInstance().getTpsRounded() : 20f;
            int color = value < 15f ? ColorUtil.rgba(248, 113, 113, (int) (255 * a))
                    : value < 19f ? ColorUtil.rgba(251, 191, 36, (int) (255 * a)) : text;
            list.add(new Item(String.format("%.1f", value), "tps", color, tps));
        }
        return list;
    }

    private int latency() {
        if (mc.getNetworkHandler() == null || mc.player == null) return 0;
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry != null ? Math.max(0, entry.getLatency()) : 0;
    }

    private void logo(Hud hud, float x, float cy, float a) {
        Render2D.texture(ThemedLogo.hudStar(hud.accent()), x - 0.5f, cy - 5f, 10f, 10f, ColorUtil.rgba(255, 255, 255, (int) (255 * a)));
        float ty = HudKit.ty(cy, HudKit.TEXT);
        HudKit.draw("Amber", x + 13f, ty, HudKit.TEXT, HudKit.text(a));
        HudKit.draw("Ware", x + 13f + HudKit.width("Amber", HudKit.TEXT), ty, HudKit.TEXT, HudKit.primary(a));
    }

    private void drawItem(Item item, float x, float cy) {
        float vy = HudKit.ty(cy, HudKit.TEXT);
        if (item.roll() != null) item.roll().draw(item.value(), x, vy, HudKit.TEXT, item.valueColor());
        else HudKit.draw(item.value(), x, vy, HudKit.TEXT, item.valueColor());
        if (item.unit() != null) {
            float ux = x + HudKit.width(item.value(), HudKit.TEXT) + 1.5f;
            float alpha = ((item.valueColor() >>> 24) & 0xFF) / 255f;
            HudKit.draw(item.unit(), ux, HudKit.ty(cy, HudKit.SMALL) + 0.35f, HudKit.SMALL, HudKit.muted(alpha));
        }
    }
}
