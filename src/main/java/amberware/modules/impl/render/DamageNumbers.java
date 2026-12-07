package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.modules.impl.render.combatfx.CombatDraw;
import amberware.modules.impl.render.combatfx.EntityFilter;
import amberware.modules.impl.render.combatfx.ScreenPoint;
import amberware.modules.impl.render.damagenumbers.DamageTracker;
import amberware.modules.impl.render.damagenumbers.FloatingNumber;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.font.Fonts;
import amberware.util.render.fx.FxColor;
import amberware.util.render.fx.FxColorMode;
import amberware.util.render.fx.FxEasing;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.EntityAnimationS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class DamageNumbers extends ModuleStructure {
    public static DamageNumbers getInstance() {
        return Instance.get(DamageNumbers.class);
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below.")
            .value("Numbers", "Colour", "Targets");

    private final SelectSetting style = new SelectSetting("Style", "Pop: bounces out then settles. Float: drifts straight up. Arc: flies off to the side and falls.")
            .value("Pop", "Float", "Arc").selected("Pop")
            .visible(() -> page.isSelected("Numbers"));
    private final SelectSetting unit = new SelectSetting("Unit", "Show damage in health points or in hearts (half the number).")
            .value("HP", "Hearts").selected("HP")
            .visible(() -> page.isSelected("Numbers"));
    private final BooleanSetting decimals = new BooleanSetting("Decimals", "Show one decimal place.")
            .setValue(true)
            .visible(() -> page.isSelected("Numbers"));
    private final SliderSettings size = new SliderSettings("Size", "Text size.")
            .range(0.5f, 2.5f).setValue(1.0f)
            .visible(() -> page.isSelected("Numbers"));
    private final SliderSettings duration = new SliderSettings("Duration", "How long a number stays, in seconds.")
            .range(0.4f, 3.0f).setValue(1.1f)
            .visible(() -> page.isSelected("Numbers"));
    private final BooleanSetting combo = new BooleanSetting("Combo merge", "Fast hits on the same target add up in one number with a combo count.")
            .setValue(true)
            .visible(() -> page.isSelected("Numbers"));
    private final SliderSettings comboWindow = new SliderSettings("Combo window", "Seconds between hits that still merge.")
            .range(0.2f, 2.0f).setValue(0.7f)
            .visible(() -> page.isSelected("Numbers") && combo.isValue());
    private final BooleanSetting showHeals = new BooleanSetting("Show heals", "Also show health gained, with a plus sign.")
            .setValue(true)
            .visible(() -> page.isSelected("Numbers"));
    private final SliderSettings maxNumbers = new SliderSettings("Max numbers", "Oldest numbers are dropped beyond this many.")
            .range(4, 64).setValue(24f)
            .visible(() -> page.isSelected("Numbers"));

    private final FxColorMode colour = new FxColorMode("Colour", "Custom", 0xFFFFFFFF, 0xFFFFD7A8, () -> page.isSelected("Colour"));
    private final ColorSetting critColour = new ColorSetting("Crit colour", "Colour of critical hits.")
            .value(0xFFFFC93C)
            .visible(() -> page.isSelected("Colour"));
    private final ColorSetting healColour = new ColorSetting("Heal colour", "Colour of health gained.")
            .value(0xFF4ADE80)
            .visible(() -> page.isSelected("Colour") && showHeals.isValue());
    private final BooleanSetting heatColour = new BooleanSetting("Heat colour", "Big hits shift towards red.")
            .setValue(true)
            .visible(() -> page.isSelected("Colour"));
    private final BooleanSetting outline = new BooleanSetting("Outline", "Dark outline so numbers read on bright backgrounds.")
            .setValue(true)
            .visible(() -> page.isSelected("Colour"));

    private final BooleanSetting onlyYours = new BooleanSetting("Only your hits", "Only show damage you dealt.")
            .setValue(false)
            .visible(() -> page.isSelected("Targets"));
    private final EntityFilter filter = new EntityFilter("Show on", () -> page.isSelected("Targets"), 32.0f,
            EntityFilter.FRIENDS, EntityFilter.PLAYERS, EntityFilter.HOSTILES, EntityFilter.MOBS);

    private final DamageTracker tracker = new DamageTracker();
    private final List<FloatingNumber> numbers = new ArrayList<>();

    public DamageNumbers() {
        super("DamageNumbers", "Floating damage numbers with crits, heals and combos", ModuleCategory.RENDER);
        settings(page, style, unit, decimals, size, duration, combo, comboWindow, showHeals, maxNumbers,
                colour.mode, colour.first, colour.second, critColour, healColour, heatColour, outline,
                onlyYours, filter.showOn, filter.range);
    }

    @Override
    public void deactivate() {
        numbers.clear();
        tracker.reset();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        numbers.clear();
        tracker.reset();
    }

    @EventHandler
    public void onAttack(AttackEvent e) {
        if (e.getTarget() != null) tracker.markYourHit(e.getTarget().getId());
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (e.isSend() || mc.player == null) return;
        if (e.getPacket() instanceof EntityAnimationS2CPacket packet
                && (packet.getAnimationId() == 4 || packet.getAnimationId() == 5)) {
            int id = packet.getEntityId();
            mc.execute(() -> tracker.markCrit(id));
        } else if (e.getPacket() instanceof EntityDamageS2CPacket packet) {
            int self = mc.player.getId();
            if (packet.sourceCauseId() == self || packet.sourceDirectId() == self) {
                int id = packet.entityId();
                mc.execute(() -> tracker.markYourHit(id));
            }
        }
    }

    @EventHandler
    public void onTick(TickEvent e) {
        tracker.tick(filter::accepts, this::onChange);
    }

    private void onChange(LivingEntity entity, float amount, boolean heal, boolean crit, boolean byYou) {
        if (heal && !showHeals.isValue()) return;
        if (onlyYours.isValue() && !byYou && !heal) return;
        long now = System.currentTimeMillis();
        if (combo.isValue()) {
            for (FloatingNumber n : numbers) {
                if (n.entityId == entity.getId() && n.heal == heal && now - n.bumped < comboWindow.getValue() * 1000.0f) {
                    n.merge(amount, crit);
                    return;
                }
            }
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double spread = entity.getWidth() * 0.6;
        Vec3d origin = entity.getEntityPos().add((r.nextDouble() - 0.5) * spread, entity.getHeight() * (0.75 + r.nextDouble() * 0.25),
                (r.nextDouble() - 0.5) * spread);
        numbers.add(new FloatingNumber(entity.getId(), origin, amount, heal, crit, byYou));
        while (numbers.size() > maxNumbers.getInt()) numbers.remove(0);
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (numbers.isEmpty() || mc.player == null) return;
        long now = System.currentTimeMillis();
        float life = duration.getValue();
        Iterator<FloatingNumber> it = numbers.iterator();
        while (it.hasNext()) {
            FloatingNumber n = it.next();
            float t = (now - n.start) / 1000.0f;
            float p = t / life;
            if (p >= 1.0f) {
                it.remove();
                continue;
            }
            Vec3d pos = n.origin.add(offset(n, p));
            float[] screen = ScreenPoint.project(pos);
            if (screen == null) continue;
            float alpha = CombatDraw.envelope(p, 0.06f, 0.6f);
            float since = (now - n.bumped) / 1000.0f;
            float pop = style.isSelected("Pop") || n.combo > 1 ? bump(since) : 0.0f;
            float base = MathHelper.clamp(ScreenPoint.pixelsPerBlock(pos) * 0.32f, 6.0f, 20.0f) * size.getValue();
            float textSize = base * (n.crit ? 1.25f : 1.0f) * (1.0f + pop * 0.55f);
            int c = colourOf(n);
            String text = format(n);
            float w = Fonts.BOLD.getWidth(text, textSize);
            float x = screen[0] - w / 2.0f, y = screen[1] - textSize / 2.0f;
            int fill = FxColor.multAlpha(c, alpha);
            if (outline.isValue()) {
                Fonts.BOLD.drawWithOutline(text, x, y, textSize, fill, 0.7f, FxColor.getColor(0, 0.75f * alpha));
            } else {
                Fonts.BOLD.draw(text, x, y, textSize, fill);
            }
            if (n.combo > 1) {
                String tag = "x" + n.combo;
                float ts = textSize * 0.55f;
                Fonts.BOLD.drawWithOutline(tag, x + w + 2.0f, y - ts * 0.2f, ts, FxColor.multAlpha(c, alpha * 0.85f), 0.5f,
                        FxColor.getColor(0, 0.7f * alpha));
            }
        }
    }

    private Vec3d offset(FloatingNumber n, float p) {
        return switch (style.getSelected()) {
            case "Float" -> new Vec3d(0.0, 1.1 * FxEasing.SINE_OUT.ease(p), 0.0);
            case "Arc" -> {
                float side = 0.9f * p;
                yield new Vec3d(n.dirX * side, 1.3 * p - 1.5 * p * p, n.dirZ * side);
            }
            default -> new Vec3d(0.0, 0.35 * FxEasing.CUBIC_OUT.ease(p), 0.0);
        };
    }

    private static float bump(float seconds) {
        if (seconds >= 0.25f) return 0.0f;
        float t = seconds / 0.25f;
        return (float) (Math.sin(t * Math.PI) * (1.0f - t) * 1.6f);
    }

    private int colourOf(FloatingNumber n) {
        if (n.heal) return healColour.getColor();
        if (n.crit) return critColour.getColor();
        int c = colour.get(n.entityId * 37);
        if (heatColour.isValue()) c = FxColor.overCol(c, 0xFFFF3B30, MathHelper.clamp(n.amount / 12.0f, 0.0f, 0.85f));
        return c;
    }

    private String format(FloatingNumber n) {
        float v = unit.isSelected("Hearts") ? n.amount / 2.0f : n.amount;
        String number = decimals.isValue() ? String.format(java.util.Locale.ROOT, "%.1f", v) : String.valueOf(Math.max(1, Math.round(v)));
        if (number.endsWith(".0")) number = number.substring(0, number.length() - 2);
        return (n.heal ? "+" : "") + number + (n.crit ? "!" : "");
    }
}
