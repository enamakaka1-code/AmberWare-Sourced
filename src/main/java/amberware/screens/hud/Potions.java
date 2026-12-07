package amberware.screens.hud;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import amberware.util.ColorUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Potions extends ListElement {
    private static final String[] EXAMPLES = {
            "speed", "haste", "strength", "jump_boost", "regeneration", "resistance",
            "fire_resistance", "water_breathing", "invisibility", "night_vision", "absorption"
    };

    private final Map<String, StatusEffectInstance> effects = new HashMap<>();
    private List<String> active = new ArrayList<>();
    private int example;
    private long exampleChanged;

    public Potions() {
        super("Potions", 300, 100);
    }

    @Override
    public void tick() {
        if (mc.player == null) {
            active = new ArrayList<>();
            stopAnimation();
            return;
        }
        List<String> next = new ArrayList<>();
        for (StatusEffectInstance effect : mc.player.getStatusEffects()) {
            if (!effect.shouldShowIcon()) continue;
            String id = effect.getEffectType().getKey().map(k -> k.getValue().toString()).orElse("unknown_" + effect.hashCode());
            next.add(id);
            effects.put(id, effect);
        }
        active = next;

        if (!active.isEmpty() || isChat(mc.currentScreen) || hasRows()) startAnimation();
        else stopAnimation();

        long now = System.currentTimeMillis();
        if (active.isEmpty() && now - exampleChanged > 1200) {
            example = (example + 1) % EXAMPLES.length;
            exampleChanged = now;
        }
    }

    @Override
    protected List<String> rows() {
        return active;
    }

    @Override
    protected String title() {
        return "Potions";
    }

    private String name(String id) {
        if (id.equals(EXAMPLE)) return "Example Effect";
        StatusEffectInstance e = effects.get(id);
        return e == null ? "" : e.getEffectType().value().getName().getString();
    }

    private String level(String id) {
        if (id.equals(EXAMPLE)) return "II";
        StatusEffectInstance e = effects.get(id);
        if (e == null || e.getAmplifier() <= 0) return "";
        return switch (e.getAmplifier()) {
            case 1 -> "II";
            case 2 -> "III";
            case 3 -> "IV";
            case 4 -> "V";
            default -> String.valueOf(e.getAmplifier() + 1);
        };
    }

    private String timer(String id) {
        if (id.equals(EXAMPLE)) return "1:30";
        StatusEffectInstance e = effects.get(id);
        if (e == null) return "";
        if (e.isInfinite()) return "∞";
        int seconds = e.getDuration() / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private Identifier texture(String id) {
        if (id.equals(EXAMPLE)) return Identifier.ofVanilla("mob_effect/" + EXAMPLES[example]);
        StatusEffectInstance e = effects.get(id);
        if (e == null) return Identifier.ofVanilla("mob_effect/speed");
        return e.getEffectType().getKey().map(RegistryKey::getValue).map(v -> v.withPrefixedPath("mob_effect/"))
                .orElse(Identifier.ofVanilla("mob_effect/speed"));
    }

    @Override
    protected float rowWidth(String id) {
        String lvl = level(id);
        float lw = lvl.isEmpty() ? 0f : HudKit.width(lvl, HudKit.SMALL) + 3f;
        return 12f + HudKit.width(name(id), HudKit.TEXT) + lw + 14f + HudKit.width("00:00", HudKit.SMALL);
    }

    @Override
    protected void drawRow(DrawContext context, String id, float x, float cy, float w, float a) {
        StatusEffectInstance e = effects.get(id);
        boolean ending = e != null && !e.isInfinite() && e.getDuration() <= 100;
        float ra = ending ? a * (0.55f + 0.45f * (float) (Math.cos(System.currentTimeMillis() * 0.01) * 0.5 + 0.5)) : a;

        float icon = 8.5f;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, cy - icon / 2f);
        context.getMatrices().scale(icon / 18f, icon / 18f);
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, texture(id), 0, 0, 18, 18, ColorUtil.rgba(255, 255, 255, (int) (255 * ra)));
        context.getMatrices().popMatrix();

        String name = name(id);
        float nx = x + 12f;
        HudKit.draw(name, nx, HudKit.ty(cy, HudKit.TEXT), HudKit.TEXT, HudKit.text(ra));
        String lvl = level(id);
        if (!lvl.isEmpty()) {
            HudKit.draw(lvl, nx + HudKit.width(name, HudKit.TEXT) + 3f, HudKit.ty(cy, HudKit.SMALL) + 0.35f, HudKit.SMALL, HudKit.muted(ra));
        }
        HudKit.drawRight(timer(id), x + w, HudKit.ty(cy, HudKit.SMALL), HudKit.SMALL, ending ? HudKit.primary(ra) : HudKit.muted(ra));
    }
}
