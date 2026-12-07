package amberware.modules.impl.render.tooltips;

import amberware.util.render.Render2D;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.component.type.ConsumableComponent;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffectUtil;
import net.minecraft.item.consume.ApplyEffectsConsumeEffect;
import net.minecraft.item.consume.ClearAllEffectsConsumeEffect;
import net.minecraft.item.consume.ConsumeEffect;
import net.minecraft.item.consume.RemoveEffectsConsumeEffect;
import net.minecraft.item.consume.TeleportRandomlyConsumeEffect;
import net.minecraft.item.tooltip.TooltipData;
import net.minecraft.registry.entry.RegistryEntry;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static amberware.modules.impl.render.tooltips.PreviewPainter.*;

public class FoodPreview implements PreviewPanel {
    private static final int PAD = 4;
    private static final int TOP = 3;
    private static final int ROW = 9;
    private static final int EXTRA_ROW = 11;
    private static final int SEPARATOR = 5;
    private static final int ICON = 9;
    private static final int SEGMENTS = 10;
    private static final int MIN_BAR = 60;
    private static final float MAX_POINTS = 20f;
    private static final int HUNGER = 0xE8A04A;
    private static final int SATURATION = 0xF5D86A;
    private static final int HARMFUL = 0xFF6B78;
    private static final String[] NUMERALS = {"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};

    private final Data data;
    private final List<Extra> extras;
    private final String hungerText;
    private final String saturationText;

    public record Data(FoodComponent food, @Nullable ConsumableComponent consumable) implements TooltipData {
    }

    private record Extra(@Nullable StatusEffectInstance effect, String name, String detail, int color) {
    }

    public FoodPreview(Data data) {
        this.data = data;
        this.hungerText = "+" + data.food().nutrition();
        this.saturationText = "+" + format(data.food().saturation());
        this.extras = extras(data.consumable());
    }

    private static List<Extra> extras(@Nullable ConsumableComponent consumable) {
        if (consumable == null) return List.of();
        List<Extra> list = new ArrayList<>();
        for (ConsumeEffect effect : consumable.onConsumeEffects()) {
            switch (effect) {
                case ApplyEffectsConsumeEffect apply -> {
                    String chance = apply.probability() < 1f ? Math.round(apply.probability() * 100f) + "%  " : "";
                    for (StatusEffectInstance instance : apply.effects()) {
                        String duration = StatusEffectUtil.getDurationText(instance, 1f, 20f).getString();
                        list.add(new Extra(instance, effectName(instance), chance + duration, effectColor(instance)));
                    }
                }
                case TeleportRandomlyConsumeEffect teleport ->
                        list.add(new Extra(null, "Random teleport", Math.round(teleport.diameter() / 2f) + " blocks", muted()));
                case RemoveEffectsConsumeEffect remove -> {
                    List<String> names = new ArrayList<>();
                    for (RegistryEntry<StatusEffect> entry : remove.effects()) names.add(entry.value().getName().getString());
                    if (!names.isEmpty()) list.add(new Extra(null, "Cures " + String.join(", ", names), "", muted()));
                }
                case ClearAllEffectsConsumeEffect clear -> list.add(new Extra(null, "Clears all effects", "", muted()));
                default -> {
                }
            }
        }
        return list;
    }

    private static String effectName(StatusEffectInstance instance) {
        int amplifier = instance.getAmplifier();
        String level = amplifier < NUMERALS.length ? NUMERALS[amplifier] : " " + (amplifier + 1);
        return instance.getEffectType().value().getName().getString() + level;
    }

    private static int effectColor(StatusEffectInstance instance) {
        StatusEffect effect = instance.getEffectType().value();
        if (effect.getCategory() == StatusEffectCategory.HARMFUL) return argb(HARMFUL, 1f);
        if (effect.getCategory() == StatusEffectCategory.NEUTRAL) return muted();
        return argb(mix(effect.getColor(), 0xFFFFFF, 0.45f), 1f);
    }

    private static String format(float value) {
        if (Math.abs(value - Math.round(value)) < 0.05f) return String.valueOf(Math.round(value));
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private float labelWidth() {
        return Math.max(width("Hunger", LABEL), width("Saturation", LABEL));
    }

    private float valueWidth() {
        return Math.max(width(hungerText, TEXT), width(saturationText, TEXT));
    }

    private int extrasTop() {
        return TOP + ROW * 2 + SEPARATOR;
    }

    private int panelHeight() {
        int height = TOP + ROW * 2 + 3;
        if (!extras.isEmpty()) height += SEPARATOR + extras.size() * EXTRA_ROW - 1;
        return height;
    }

    @Override
    public int getHeight(TextRenderer textRenderer) {
        return panelHeight() + 2;
    }

    @Override
    public int getWidth(TextRenderer textRenderer) {
        float best = PAD + labelWidth() + 5 + MIN_BAR + 5 + valueWidth() + PAD;
        for (Extra extra : extras) {
            float detail = extra.detail().isEmpty() ? 0f : 8 + width(extra.detail(), LABEL);
            best = Math.max(best, PAD + ICON + 4 + width(extra.name(), TEXT) + detail + PAD);
        }
        return (int) Math.ceil(best);
    }

    @Override
    public void drawBackground(float x, float y, int width, float u) {
        card(x, y, width * u, panelHeight() * u, u, 0, 0f, accent());

        float barX = PAD + labelWidth() + 5;
        float barW = width - PAD - valueWidth() - 5 - barX;
        row(x, y, u, TOP, "Hunger", hungerText, data.food().nutrition() / MAX_POINTS, HUNGER, barX, barW, width);
        row(x, y, u, TOP + ROW, "Saturation", saturationText, data.food().saturation() / MAX_POINTS, SATURATION, barX, barW, width);
        if (extras.isEmpty()) return;

        float sepY = y + (TOP + ROW * 2 + 2.5f) * u;
        Render2D.rect(x + PAD * u, sepY, (width - PAD * 2) * u, 0.5f, argb(0xFFFFFF, 0.08f), 0f);
        for (int i = 0; i < extras.size(); i++) {
            Extra extra = extras.get(i);
            float cy = y + (extrasTop() + i * EXTRA_ROW + EXTRA_ROW / 2f) * u;
            if (extra.effect() == null) {
                Render2D.rect(x + (PAD + 3f) * u, cy - 1.5f * u, 3f * u, 3f * u, argb(faint(), 1f), 1.5f * u);
            }
            text(extra.name(), x + (PAD + ICON + 4) * u, cy, TEXT * u, extra.color());
            if (!extra.detail().isEmpty()) textRight(extra.detail(), x + (width - PAD) * u, cy, LABEL * u, faint());
        }
    }

    private void row(float x, float y, float u, int top, String label, String value, float fill, int color, float barX, float barW, int width) {
        float cy = y + (top + ROW / 2f) * u;
        text(label, x + PAD * u, cy, LABEL * u, muted());
        textRight(value, x + (width - PAD) * u, cy, TEXT * u, primary());
        if (barW > 4) segments(x + barX * u, cy - 1.5f * u, barW * u, 3f * u, u, SEGMENTS, fill, color);
    }

    @Override
    public void drawForeground(DrawContext context, int width) {
        for (int i = 0; i < extras.size(); i++) {
            StatusEffectInstance effect = extras.get(i).effect();
            if (effect == null) continue;
            int iy = extrasTop() + i * EXTRA_ROW + (EXTRA_ROW - ICON) / 2;
            context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, InGameHud.getEffectTexture(effect.getEffectType()), PAD, iy, ICON, ICON);
        }
    }
}
