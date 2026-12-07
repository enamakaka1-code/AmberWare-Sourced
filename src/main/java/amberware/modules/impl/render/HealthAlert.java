package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.modules.impl.render.healthalert.AlertPainter;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.fx.FxAnimation;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxEasing;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

public class HealthAlert extends ModuleStructure {
    public static HealthAlert getInstance() {
        return Instance.get(HealthAlert.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Alert", "Look", "Extras");

    private final SelectSetting style = new SelectSetting("Style", "Vignette: dark glowing corners. Frame: a glowing border. "
            + "Heartbeat: a heart monitor line with a beating heart.")
            .value("Vignette", "Frame", "Heartbeat").selected("Vignette")
            .visible(() -> page.isSelected("Alert"));
    private final SliderSettings hearts = new SliderSettings("Hearts", "Warn at or below this many hearts (absorption counts).")
            .range(0.5f, 10.0f).setValue(3.0f)
            .visible(() -> page.isSelected("Alert"));
    private final SliderSettings pulseSpeed = new SliderSettings("Pulse speed", "Heartbeat speed. Gets faster the lower your health.")
            .range(0.2f, 3.0f).setValue(1.0f)
            .visible(() -> page.isSelected("Alert"));
    private final SliderSettings fadeTime = new SliderSettings("Fade time", "Seconds to fade in and out.")
            .range(0.05f, 1.0f).setValue(0.25f)
            .visible(() -> page.isSelected("Alert"));

    private final FxColorMode colour = new FxColorMode("Colour", "Custom", 0xFFFF2A2A, 0xFF8B0000, () -> page.isSelected("Look"));
    private final SliderSettings strength = new SliderSettings("Strength", "How bright the warning glows.")
            .range(0.2f, 1.0f).setValue(0.6f)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings darkness = new SliderSettings("Darkness", "Dark vignette under the colour. 0 is off.")
            .range(0f, 1.0f).setValue(0.5f)
            .visible(() -> page.isSelected("Look") && !style.isSelected("Heartbeat"));
    private final SliderSettings thickness = new SliderSettings("Thickness", "Width of the frame.")
            .range(1.0f, 6.0f).setValue(2.5f)
            .visible(() -> page.isSelected("Look") && style.isSelected("Frame"));
    private final SelectSetting monitorPosition = new SelectSetting("Monitor position", "Where the heart monitor line sits.")
            .value("Bottom", "Top")
            .visible(() -> page.isSelected("Look") && style.isSelected("Heartbeat"));
    private final SliderSettings monitorWidth = new SliderSettings("Monitor width", "Width of the line, as a share of the screen.")
            .range(0.2f, 1.0f).setValue(0.5f)
            .visible(() -> page.isSelected("Look") && style.isSelected("Heartbeat"));

    private final BooleanSetting readout = new BooleanSetting("HP readout", "Shows your health under the crosshair while the alert is up.")
            .setValue(true)
            .visible(() -> page.isSelected("Extras"));
    private final BooleanSetting damageFlash = new BooleanSetting("Damage flash", "Flashes the screen edges whenever you take damage.")
            .setValue(true)
            .visible(() -> page.isSelected("Extras"));
    private final BooleanSetting totemWarning = new BooleanSetting("No-totem warning", "Uses another colour when you are low with no totem in your off hand.")
            .setValue(true)
            .visible(() -> page.isSelected("Extras"));
    private final ColorSetting totemColour = new ColorSetting("Warning colour", "Colour used when you have no totem.")
            .value(0xFFFF8A00)
            .visible(() -> page.isSelected("Extras") && totemWarning.isValue());
    private final BooleanSetting sound = new BooleanSetting("Heartbeat sound", "A soft thump on every beat while your health is low.")
            .setValue(false)
            .visible(() -> page.isSelected("Extras"));

    private final FxAnimation visible = new FxAnimation();
    private final FxAnimation flash = new FxAnimation();
    private float lastHealth = -1f;
    private double beats;
    private long lastFrame;
    private int lastBeat = -1;

    public HealthAlert() {
        super("HealthAlert", "Vignette, frame or heart monitor warning when your health is low", ModuleCategory.RENDER);
        settings(page, style, hearts, pulseSpeed, fadeTime,
                colour.mode, colour.first, colour.second, strength, darkness, thickness, monitorPosition, monitorWidth,
                readout, damageFlash, totemWarning, totemColour, sound);
    }

    @Override
    public void deactivate() {
        visible.set(0);
        flash.set(0);
        lastHealth = -1f;
        lastFrame = 0;
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0.0f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;

        float health = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        float limit = hearts.getValue() * 2.0f;
        boolean low = health <= limit && mc.player.isAlive();
        if (damageFlash.isValue() && lastHealth >= 0 && health < lastHealth - 0.01f) {
            flash.set(1);
            flash.run(0, 0.6, FxEasing.QUAD_OUT);
        }
        lastHealth = health;

        visible.update();
        visible.run(low ? 1.0 : 0.0, fadeTime.getValue(), FxEasing.SINE_OUT, true);
        flash.update();
        float show = visible.get();
        float hit = flash.get();
        if (show <= 0.001f && hit <= 0.001f) return;

        float danger = low ? 1.0f - Math.max(0f, health) / Math.max(1f, limit) : 0f;
        beats += dt * pulseSpeed.getValue() * (1.0 + danger * 1.5);
        float phase = (float) (beats - Math.floor(beats));
        float beat = phase < 0.3f ? (float) Math.sin(phase / 0.3f * Math.PI) : 0.0f;
        int beatIndex = (int) Math.floor(beats);
        if (sound.isValue() && low && beatIndex != lastBeat) {
            mc.world.playSoundClient(SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value(), SoundCategory.MASTER, 0.35f + danger * 0.3f, 0.55f);
        }
        lastBeat = beatIndex;

        boolean noTotem = totemWarning.isValue() && !mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
        int base = noTotem ? totemColour.getColor() : colour.get(0);
        int second = noTotem ? FxColor.multDark(totemColour.getColor(), 0.6f) : colour.get(120);

        float w = Render2D.getFixedScaledWidth();
        float h = Render2D.getFixedScaledHeight();
        float glow = Math.max(strength.getValue() * (0.35f + 0.65f * beat) * show, hit * 0.8f);
        switch (style.getSelected()) {
            case "Frame" -> {
                float dark = darkness.getValue() * 0.6f * show;
                if (dark > 0.001f) AlertPainter.vignette(w, h, FxColor.getColor(0, dark));
                if (glow > 0.001f) AlertPainter.frame(w, h, FxColor.multAlpha(base, glow), thickness.getValue() * (1.0f + beat * 0.4f));
            }
            case "Heartbeat" -> {
                if (hit > 0.001f) AlertPainter.vignette(w, h, FxColor.multAlpha(base, hit * 0.6f));
                if (show > 0.001f) {
                    boolean bottom = monitorPosition.isSelected("Bottom");
                    AlertPainter.heartbeat(w, h, bottom, monitorWidth.getValue(), (float) beats, danger,
                            FxColor.multAlpha(base, (0.55f + 0.45f * strength.getValue()) * show));
                    float hx = (w - w * monitorWidth.getValue()) / 2.0f - 18.0f;
                    AlertPainter.heart(Math.max(14.0f, hx), bottom ? h - 46.0f : 46.0f, 2.2f * (1.0f + beat * 0.25f),
                            FxColor.multAlpha(base, show));
                }
            }
            default -> {
                float dark = darkness.getValue() * (0.75f + 0.25f * beat) * show;
                if (dark > 0.001f) AlertPainter.vignette(w, h, FxColor.getColor(0, dark));
                if (glow > 0.001f) {
                    AlertPainter.vignette(w, h, FxColor.multAlpha(base, glow));
                    AlertPainter.vignette(w, h, FxColor.multAlpha(second, glow * 0.5f));
                }
            }
        }

        if (readout.isValue() && show > 0.01f) {
            String text = String.format(java.util.Locale.ROOT, "%.1f HP", health) + (noTotem ? "  ·  no totem" : "");
            float size = 8.0f;
            float tw = Fonts.BOLD.getWidth(text, size);
            Fonts.BOLD.drawWithOutline(text, w / 2.0f - tw / 2.0f, h / 2.0f + 14.0f, size,
                    FxColor.multAlpha(base, show * (0.7f + 0.3f * beat)), 0.6f, FxColor.getColor(0, 0.6f * show));
        }
    }
}
