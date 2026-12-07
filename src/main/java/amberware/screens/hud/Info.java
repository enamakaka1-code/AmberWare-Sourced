package amberware.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import amberware.client.draggables.AbstractHudElement;
import amberware.modules.impl.render.Hud;
import amberware.util.ColorUtil;
import amberware.util.render.Render2D;

import java.util.ArrayList;
import java.util.List;

public class Info extends AbstractHudElement {
    private static final float H = Watermark.H;
    private static final float GAP = Watermark.GAP;
    private static final float SEP = Watermark.SEP;

    private final RollingText speed = new RollingText();
    private final Spring width = new Spring();
    private long last = System.currentTimeMillis();

    private double lastX, lastZ;
    private double smoothBps, shownBps;
    private long lastSample;

    private interface Painter {
        void paint(float x, float cy, float a);
    }

    private record Part(float width, Painter painter) {
    }

    public Info() {
        super("Info", 6, 24, 200, (int) H, true);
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
        if (alpha <= 0 || mc.player == null || hud == null || !hud.isState()) return;

        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        sampleSpeed(now);

        float a = alpha / 255f;
        float x = getX();
        float y = getY();
        float cy = y + H / 2f;
        List<Part> parts = parts(hud);
        if (parts.isEmpty()) {
            setWidth(0);
            setHeight(0);
            return;
        }

        if (hud.splitBars()) {
            float cx = x;
            for (Part part : parts) {
                float w = part.width() + 12f;
                HudKit.panel(cx, y, w, H, a);
                part.painter().paint(cx + 6f, cy, a);
                cx += w + GAP;
            }
            setWidth((int) Math.ceil(cx - GAP - x));
            setHeight((int) H);
            return;
        }

        float target = 12f - SEP;
        for (Part part : parts) target += SEP + part.width();
        float w = width.update(target, dt);
        HudKit.panel(x, y, w, H, a);
        float cx = x + 6f;
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                Render2D.rect(cx + SEP / 2f - 0.25f, cy - 3.5f, 0.5f, 7f, ColorUtil.rgba(255, 255, 255, (int) (28 * a)), 0f);
                cx += SEP;
            }
            parts.get(i).painter().paint(cx, cy, a);
            cx += parts.get(i).width();
        }
        setWidth((int) Math.ceil(w));
        setHeight((int) H);
    }

    private List<Part> parts(Hud hud) {
        List<Part> parts = new ArrayList<>();
        int px = (int) Math.floor(mc.player.getX());
        int py = (int) Math.floor(mc.player.getY());
        int pz = (int) Math.floor(mc.player.getZ());

        if (hud.infoItems.isSelected("Coordinates")) {
            String xs = String.valueOf(px), ys = String.valueOf(py), zs = String.valueOf(pz);
            float w = pairWidth("X", xs) + 5f + pairWidth("Y", ys) + 5f + pairWidth("Z", zs);
            parts.add(new Part(w, (x, cy, a) -> {
                float cx = pair(x, cy, "X", xs, a) + 5f;
                cx = pair(cx, cy, "Y", ys, a) + 5f;
                pair(cx, cy, "Z", zs, a);
            }));
        }

        if (hud.infoItems.isSelected("Nether coords") && mc.world != null) {
            boolean nether = mc.world.getRegistryKey() == World.NETHER;
            int nx = nether ? px * 8 : Math.floorDiv(px, 8);
            int nz = nether ? pz * 8 : Math.floorDiv(pz, 8);
            String label = nether ? "OW" : "Nether";
            String value = nx + " " + nz;
            parts.add(new Part(pairWidth(label, value), (x, cy, a) -> pair(x, cy, label, value, a)));
        }

        if (hud.infoItems.isSelected("Direction")) {
            Direction facing = mc.player.getHorizontalFacing();
            String dir = facing != null ? facing.asString().substring(0, 1).toUpperCase() + facing.asString().substring(1) : "-";
            String yaw = String.valueOf(Math.round(((mc.player.getYaw() % 360) + 360) % 360));
            parts.add(new Part(pairWidth(dir, yaw), (x, cy, a) -> {
                HudKit.draw(dir, x, HudKit.ty(cy, HudKit.TEXT), HudKit.TEXT, HudKit.text(a));
                HudKit.draw(yaw, x + HudKit.width(dir, HudKit.TEXT) + 3f, HudKit.ty(cy, HudKit.SMALL) + 0.35f, HudKit.SMALL, HudKit.muted(a));
            }));
        }

        if (hud.infoItems.isSelected("Speed")) {
            String value = String.format("%.1f", shownBps);
            float w = HudKit.width(value, HudKit.TEXT) + 1.5f + HudKit.width("b/s", HudKit.SMALL);
            parts.add(new Part(w, (x, cy, a) -> {
                speed.draw(value, x, HudKit.ty(cy, HudKit.TEXT), HudKit.TEXT, HudKit.text(a));
                HudKit.draw("b/s", x + HudKit.width(value, HudKit.TEXT) + 1.5f, HudKit.ty(cy, HudKit.SMALL) + 0.35f, HudKit.SMALL, HudKit.muted(a));
            }));
        }
        return parts;
    }

    private static float pairWidth(String label, String value) {
        return HudKit.width(label, HudKit.SMALL) + 3f + HudKit.width(value, HudKit.TEXT);
    }

    private static float pair(float x, float cy, String label, String value, float a) {
        HudKit.draw(label, x, HudKit.ty(cy, HudKit.SMALL) + 0.35f, HudKit.SMALL, HudKit.muted(a));
        float vx = x + HudKit.width(label, HudKit.SMALL) + 3f;
        HudKit.draw(value, vx, HudKit.ty(cy, HudKit.TEXT), HudKit.TEXT, HudKit.text(a));
        return vx + HudKit.width(value, HudKit.TEXT);
    }

    private void sampleSpeed(long now) {
        if (lastSample > 0) {
            double seconds = (now - lastSample) / 1000.0;
            if (seconds > 0) {
                double dx = mc.player.getX() - lastX;
                double dz = mc.player.getZ() - lastZ;
                double instant = Math.sqrt(dx * dx + dz * dz) / seconds;
                if (instant < 200) smoothBps += (instant - smoothBps) * Math.min(1.0, seconds * 6.0);
            }
        }
        shownBps += (Math.round(smoothBps * 10.0) / 10.0 - shownBps) * 0.15;
        if (Math.abs(shownBps) < 0.05) shownBps = 0;
        lastX = mc.player.getX();
        lastZ = mc.player.getZ();
        lastSample = now;
    }
}
