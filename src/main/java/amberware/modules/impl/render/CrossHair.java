package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.DrawEvent;
import amberware.modules.impl.render.cosmetics.FadeOutDriver;
import amberware.modules.impl.render.cosmetics.ModuleFade;
import amberware.modules.impl.render.crosshair.CrosshairEditorScreen;
import amberware.modules.impl.render.crosshair.CrosshairGrid;
import amberware.modules.impl.render.crosshair.CrosshairPainter;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ButtonSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.modules.module.setting.implement.TextSetting;
import amberware.util.Instance;
import amberware.util.render.Render2D;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;

public class CrossHair extends ModuleStructure {
    public static CrossHair getInstance() {
        return Instance.get(CrossHair.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of crosshair settings is shown below.")
            .value("Shape", "Colour", "Motion");

    public final SelectSetting style = new SelectSetting("Style", "Shape of the crosshair.")
            .value("Cross", "Dot", "Circle", "Diamond", "Brackets", "Sniper", "Pixel art").selected("Cross")
            .visible(() -> page.isSelected("Shape"));
    private final SliderSettings length = new SliderSettings("Length", "Length of each arm.")
            .range(1f, 10f).setValue(4f).visible(() -> page.isSelected("Shape") && style.isSelected("Cross"));
    private final SliderSettings thickness = new SliderSettings("Thickness", "Width of the lines.")
            .range(0.5f, 4f).setValue(1f)
            .visible(() -> page.isSelected("Shape") && !style.isSelected("Dot") && !style.isSelected("Pixel art"));
    private final SliderSettings gap = new SliderSettings("Gap", "Empty space in the middle.")
            .range(0f, 8f).setValue(2f).visible(() -> page.isSelected("Shape") && style.isSelected("Cross"));
    private final BooleanSetting tShape = new BooleanSetting("T shape", "Leaves out the top arm.")
            .setValue(false).visible(() -> page.isSelected("Shape") && style.isSelected("Cross"));
    private final BooleanSetting centerDot = new BooleanSetting("Center dot", "Adds a dot in the middle.")
            .setValue(false).visible(() -> page.isSelected("Shape") && !style.isSelected("Dot") && !style.isSelected("Pixel art"));
    private final SliderSettings dotSize = new SliderSettings("Dot size", "Diameter of the dot.")
            .range(1f, 6f).setValue(3f).visible(() -> page.isSelected("Shape") && style.isSelected("Dot"));
    private final SliderSettings size = new SliderSettings("Size", "Radius of the ring, diamond, brackets or scope.")
            .range(2f, 14f).setValue(5f).visible(() -> page.isSelected("Shape") && (style.isSelected("Circle")
                    || style.isSelected("Diamond") || style.isSelected("Brackets") || style.isSelected("Sniper")));
    public final SliderSettings pixelSize = new SliderSettings("Pixel size", "Size of one pixel of your drawing.")
            .range(0.5f, 4f).setValue(1f).visible(() -> page.isSelected("Shape") && style.isSelected("Pixel art"));
    private final ButtonSetting editor = new ButtonSetting("Drawing", "Opens the editor to draw your own crosshair.")
            .setButtonName("Edit").visible(() -> page.isSelected("Shape") && style.isSelected("Pixel art"));
    private final TextSetting gridData = new TextSetting("Pixel grid", "Saved drawing (edit it with the editor).")
            .setMax(200).visible(() -> false);

    public final FxColorMode color = new FxColorMode("Colour", "Theme", 0xFFFFFFFF, 0xFF7C3AED, () -> page.isSelected("Colour"));
    public final BooleanSetting outline = new BooleanSetting("Outline", "Thin dark border so it stays readable on bright blocks.")
            .setValue(true).visible(() -> page.isSelected("Colour"));
    private final SliderSettings opacity = new SliderSettings("Opacity", "How solid the crosshair is.")
            .range(0.2f, 1f).setValue(1f).visible(() -> page.isSelected("Colour"));
    private final BooleanSetting glow = new BooleanSetting("Glow", "Soft light behind the crosshair.")
            .setValue(false).visible(() -> page.isSelected("Colour"));
    private final BooleanSetting targetColor = new BooleanSetting("Target colour", "Changes colour while you aim at an entity.")
            .setValue(false).visible(() -> page.isSelected("Colour"));
    private final ColorSetting targetTint = new ColorSetting("Target tint", "Colour used while aiming at an entity.")
            .value(0xFFFF3B3B).visible(() -> page.isSelected("Colour") && targetColor.isValue());
    private final BooleanSetting hitFlash = new BooleanSetting("Hit flash", "Kicks out and flashes when you hit something.")
            .setValue(true).visible(() -> page.isSelected("Colour"));
    private final ColorSetting hitColor = new ColorSetting("Hit colour", "Flash colour on hit.")
            .value(0xFFFF5A5A).visible(() -> page.isSelected("Colour") && hitFlash.isValue());

    private final SliderSettings cooldownSpread = new SliderSettings("Cooldown spread", "How far it opens up while your attack recharges.")
            .range(0f, 10f).setValue(4f).visible(() -> page.isSelected("Motion"));
    private final BooleanSetting dynamicGap = new BooleanSetting("Dynamic gap", "Opens up while you move, sprint or jump.")
            .setValue(true).visible(() -> page.isSelected("Motion"));
    private final SliderSettings moveSpread = new SliderSettings("Movement spread", "How far it opens up at full speed.")
            .range(0f, 8f).setValue(3f).visible(() -> page.isSelected("Motion") && dynamicGap.isValue());
    private final SliderSettings spin = new SliderSettings("Spin", "Degrees per second the diamond and brackets turn. 0 stops them.")
            .range(0f, 360f).setValue(0f).visible(() -> page.isSelected("Motion"));
    private final BooleanSetting thirdPerson = new BooleanSetting("Show in third person", "Also draws it in third person.")
            .setValue(false).visible(() -> page.isSelected("Motion"));

    public final CrosshairGrid grid = new CrosshairGrid();
    private final ModuleFade fade = new ModuleFade(this, 0.2f);
    private final FadeOutDriver fadeOut = FadeOutDriver.hud(this::draw);
    private String decoded;
    private float cooldownAnim, moveAnim, hitAnim, aimAnim;
    private float drawAlpha = 1f;
    private long lastFrame;

    public CrossHair() {
        super("CrossHair", "Custom crosshairs with hit flashes, including ones you draw yourself", ModuleCategory.RENDER);
        gridData.setText(grid.encode());
        editor.setRunnable(() -> mc.setScreen(new CrosshairEditorScreen(this, mc.currentScreen)));
        settings(page, style, length, thickness, gap, tShape, centerDot, dotSize, size, pixelSize, editor, gridData,
                color.mode, color.first, color.second, outline, opacity, glow, targetColor, targetTint, hitFlash, hitColor,
                cooldownSpread, dynamicGap, moveSpread, spin, thirdPerson);
    }

    @Override
    public void activate() {
        fadeOut.stop();
    }

    @Override
    public void deactivate() {
        fadeOut.start();
    }

    public CrosshairGrid syncedGrid() {
        String text = gridData.getText();
        if (text != null && !text.equals(decoded)) {
            if (!grid.decode(text)) grid.reset();
            decoded = text;
        }
        return grid;
    }

    public void saveGrid() {
        decoded = grid.encode();
        gridData.setText(decoded);
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        if (hitFlash.isValue()) hitAnim = 1f;
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        draw(e);
    }

    private boolean draw(DrawEvent e) {
        float f = fade.get();
        boolean alive = f > 0.004f;
        if (mc.player == null || !alive) return alive;
        if (!thirdPerson.isValue() && !mc.options.getPerspective().isFirstPerson()) return alive;
        if (mc.currentScreen instanceof CrosshairEditorScreen) return alive;

        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        float k = 1f - (float) Math.exp(-dt * 18f);
        cooldownAnim += ((1f - mc.player.getAttackCooldownProgress(0f)) - cooldownAnim) * k;
        float move = 0f;
        if (dynamicGap.isValue()) {
            double speed = mc.player.getVelocity().horizontalLength();
            move = MathHelper.clamp((float) (speed / 0.28), 0f, 1f);
            if (!mc.player.isOnGround()) move = Math.min(1f, move + 0.5f);
        }
        moveAnim += (move - moveAnim) * k;
        hitAnim = Math.max(0f, hitAnim - dt * 3.2f);
        aimAnim += ((aimingAtEntity() ? 1f : 0f) - aimAnim) * (1f - (float) Math.exp(-dt * 12f));

        float cx = mc.getWindow().getFramebufferWidth() / 4f;
        float cy = mc.getWindow().getFramebufferHeight() / 4f;
        float kick = hitAnim * hitAnim * 2.5f;
        float spread = cooldownSpread.getValue() * cooldownAnim + moveSpread.getValue() * moveAnim + kick;
        drawAlpha = f * opacity.getValue();
        float rotation = spin.getValue() > 0f ? (now / 1e9f * spin.getValue()) % 360f : 0f;
        CrosshairPainter p = new CrosshairPainter(cx, cy, rotation, outline.isValue(), drawAlpha);
        if (glow.isValue()) p.glow(18f + spread * 2f, FxColor.replAlpha(colorAt(0, 1f), 0.35f * drawAlpha));

        switch (style.getSelected()) {
            case "Dot" -> p.dot(dotSize.getValue() * (1f + hitAnim * 0.4f), colorAt(0, drawAlpha));
            case "Circle" -> drawCircle(p, spread);
            case "Diamond" -> drawDiamond(p, spread);
            case "Brackets" -> drawBrackets(p, spread);
            case "Sniper" -> drawSniper(p, spread);
            case "Pixel art" -> drawPixels(cx, cy, spread, drawAlpha);
            default -> drawCross(p, spread);
        }
        return true;
    }

    private boolean aimingAtEntity() {
        return targetColor.isValue() && mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.ENTITY;
    }

    public int colorAt(int index, float alpha) {
        int base = color.get(index);
        if (aimAnim > 0.01f) base = FxColor.overCol(base, targetTint.getColor() | 0xFF000000, aimAnim);
        if (hitAnim > 0.01f) base = FxColor.overCol(base, hitColor.getColor() | 0xFF000000, hitAnim);
        return FxColor.replAlpha(base, alpha);
    }

    private void drawCross(CrosshairPainter p, float spread) {
        float t = thickness.getValue();
        float l = length.getValue();
        float g = gap.getValue() + spread;
        int fill = colorAt(0, drawAlpha);
        if (!tShape.isValue()) p.bar(-t / 2f, -g - l, t, l, fill);
        p.bar(-t / 2f, g, t, l, fill);
        p.bar(-g - l, -t / 2f, l, t, fill);
        p.bar(g, -t / 2f, l, t, fill);
        if (centerDot.isValue()) p.dot(Math.max(1f, t), fill);
    }

    private void drawCircle(CrosshairPainter p, float spread) {
        float r = size.getValue() + spread * 0.5f;
        float charge = 1f - cooldownAnim;
        int fill = colorAt(0, drawAlpha);
        p.ring(r, thickness.getValue(), 360f, 0f, FxColor.getColor(0, 0.35f * drawAlpha));
        p.ring(r, thickness.getValue(), 360f * MathHelper.clamp(charge, 0.02f, 1f), -90f, fill);
        if (centerDot.isValue()) p.dot(1.5f, fill);
    }

    private void drawDiamond(CrosshairPainter p, float spread) {
        float r = size.getValue() + spread;
        float t = thickness.getValue();
        int[] c = {colorAt(0, drawAlpha), colorAt(90, drawAlpha), colorAt(180, drawAlpha), colorAt(270, drawAlpha)};
        float[][] pts = {{0, -r}, {r, 0}, {0, r}, {-r, 0}};
        for (int i = 0; i < 4; i++) {
            float[] a = pts[i], b = pts[(i + 1) % 4];
            p.line(a[0], a[1], b[0], b[1], t, c[i]);
        }
        if (centerDot.isValue()) p.dot(Math.max(1f, t), c[0]);
    }

    private void drawBrackets(CrosshairPainter p, float spread) {
        float s = size.getValue() + spread;
        float arm = s * 0.55f;
        float t = thickness.getValue();
        for (int q = 0; q < 4; q++) {
            float sx = (q & 1) == 0 ? -1 : 1, sy = q < 2 ? -1 : 1;
            int fill = colorAt(q * 90, drawAlpha);
            p.line(sx * s, sy * s, sx * (s - arm), sy * s, t, fill);
            p.line(sx * s, sy * s, sx * s, sy * (s - arm), t, fill);
        }
        if (centerDot.isValue()) p.dot(Math.max(1f, t), colorAt(0, drawAlpha));
    }

    private void drawSniper(CrosshairPainter p, float spread) {
        float r = size.getValue() + spread * 0.5f;
        float t = Math.max(0.5f, thickness.getValue() * 0.75f);
        int fill = colorAt(0, drawAlpha);
        p.ring(r, t, 360f, 0f, fill);
        float inner = r * 0.3f, outer = r * 1.4f;
        p.bar(-t / 2f, -outer, t, outer - inner, fill);
        p.bar(-t / 2f, inner, t, outer - inner, fill);
        p.bar(-outer, -t / 2f, outer - inner, t, fill);
        p.bar(inner, -t / 2f, outer - inner, t, fill);
        int marks = 3;
        for (int i = 1; i <= marks; i++) {
            float x = inner + (r - inner) * i / (marks + 1f);
            int mark = colorAt(i * 40, drawAlpha * 0.8f);
            p.bar(x - t / 2f, -1.2f, t, 2.4f, mark);
            p.bar(-x - t / 2f, -1.2f, t, 2.4f, mark);
        }
        p.dot(Math.max(1f, t * 1.5f), colorAt(180, drawAlpha));
    }

    public void drawPixels(float cx, float cy, float expand, float alpha) {
        CrosshairGrid g = syncedGrid();
        float ps = Math.max(0.5f, pixelSize.getValue());
        int c = g.center();
        if (outline.isValue()) {
            int dark = FxColor.getColor(0, alpha * 0.85f);
            forEachPixel(g, cx, cy, ps, c, expand, (px, py, gx, gy) -> Render2D.rect(px - 0.5f, py - 0.5f, ps + 1f, ps + 1f, dark));
        }
        forEachPixel(g, cx, cy, ps, c, expand, (px, py, gx, gy) -> Render2D.rect(px, py, ps, ps, colorAt((gx + gy) * 9, alpha)));
    }

    private void forEachPixel(CrosshairGrid g, float cx, float cy, float ps, int c, float expand, PixelConsumer consumer) {
        for (int gy = 0; gy < CrosshairGrid.SIZE; gy++) {
            for (int gx = 0; gx < CrosshairGrid.SIZE; gx++) {
                if (!g.get(gx, gy)) continue;
                int dx = gx - c, dy = gy - c;
                float px = cx + dx * ps + Math.signum(dx) * expand - ps / 2f;
                float py = cy + dy * ps + Math.signum(dy) * expand - ps / 2f;
                consumer.accept(px, py, gx, gy);
            }
        }
    }

    @FunctionalInterface
    private interface PixelConsumer {
        void accept(float px, float py, int gx, int gy);
    }
}
