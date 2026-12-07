package amberware.screens.clickgui.panel;

import amberware.modules.module.ModuleStructure;
import amberware.modules.module.setting.Setting;
import amberware.modules.module.setting.implement.*;
import amberware.screens.clickgui.window.ColorPicker;
import amberware.screens.clickgui.window.ModuleDescriptions;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.shader.Scissor;
import amberware.util.sounds.SoundManager;
import amberware.util.string.KeyHelper;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static amberware.screens.clickgui.window.ColorTheme.argb;
import static amberware.screens.clickgui.window.ColorTheme.mix;

final class ModuleRow {
    private static final float PAD = 6f;
    private static final float INDENT = 9f;
    private static final float CHIP_H = 10f;
    private static final float CHIP_GAP = 3f;
    private static final float CAP_TOP = 0.95f - 0.335f;

    final ModuleStructure module;

    private float toggleAnim, hoverAnim, expandAnim, flash;
    private float matchAnim = 1f;
    private boolean matches = true;
    private boolean expanded;
    private boolean binding;
    private BindSetting bindingSetting;
    private SliderSettings draggingSlider;
    private float sliderX, sliderW;
    private ColorSetting openPicker, draggingColor;
    private int draggingPart = ColorPicker.NONE;
    private float pickerX, pickerY, pickerW;
    private TextSetting editingText;
    private final Map<Setting, Float> anims = new HashMap<>();
    private final Map<Setting, Float> knobAnims = new HashMap<>();
    private float frameDt = 0.016f;

    static Object tipOwner;
    static String tipTitle, tipText;

    ModuleRow(ModuleStructure module) {
        this.module = module;
        this.toggleAnim = module.isState() ? 1f : 0f;
    }

    static void beginFrame() {
        tipOwner = null;
        tipTitle = null;
        tipText = null;
    }

    boolean isBinding() {
        return binding;
    }

    boolean isTyping() {
        return editingText != null;
    }

    void stopTyping() {
        editingText = null;
    }

    boolean visible() {
        return matchAnim > 0.01f;
    }

    void setQuery(String query) {
        if (query.isEmpty()) {
            matches = true;
            return;
        }
        String desc = description();
        matches = module.getName().toLowerCase().contains(query) || (desc != null && desc.toLowerCase().contains(query));
    }

    boolean matches() {
        return matches;
    }

    String description() {
        String listed = ModuleDescriptions.get(module.getName());
        if (listed != null && !listed.isBlank()) return listed;
        String desc = module.getDescription();
        return desc == null || desc.isBlank() ? null : desc;
    }

    private boolean hasSettings() {
        for (Setting s : module.settings()) {
            if (s.isVisible()) return true;
        }
        return false;
    }

    private float heightOf(Setting s, PanelStyle st, float w) {
        float r = st.settingH();
        if (s instanceof SliderSettings) return r + 5f;
        if (s instanceof MultiSelectSetting m) {
            List<float[]> chips = layoutChips(m, 0, 0, w, st);
            float bottom = chips.isEmpty() ? 0f : chips.get(chips.size() - 1)[1] + CHIP_H;
            return r * 0.85f + bottom + 3f;
        }
        if (s instanceof ColorSetting c && openPicker == c) return r + 3f + ColorPicker.height(true, presets(c)) + 4f;
        return r;
    }

    private float settingsWidth(float w) {
        return w - INDENT - PAD;
    }

    private float drawerHeight(PanelStyle st, float w) {
        float sw = settingsWidth(w);
        float h = 3f + st.settingH();
        for (Setting s : module.settings()) {
            if (s.isVisible()) h += heightOf(s, st, sw);
        }
        return h + 4f;
    }

    float height(PanelStyle st, float w) {
        float drawer = expandAnim > 0.001f ? drawerHeight(st, w) * expandAnim : 0f;
        return (st.rowH + drawer) * matchAnim;
    }

    void animate(PanelStyle st, float dt, boolean hovered) {
        float k = st.ease(dt, 16f);
        toggleAnim += ((module.isState() ? 1f : 0f) - toggleAnim) * k;
        hoverAnim += ((hovered ? 1f : 0f) - hoverAnim) * k;
        float targetExpand = expanded ? 1f : 0f;
        expandAnim += (targetExpand - expandAnim) * st.ease(dt, 13f);
        if (Math.abs(targetExpand - expandAnim) < 0.002f) expandAnim = targetExpand;
        float targetMatch = matches ? 1f : 0f;
        matchAnim += (targetMatch - matchAnim) * st.ease(dt, 14f);
        if (Math.abs(targetMatch - matchAnim) < 0.002f) matchAnim = targetMatch;
        flash = Math.max(0f, flash - dt * 3.5f * st.speed);
    }

    private float anim(Setting s, boolean on, float k) {
        float v = anims.getOrDefault(s, on ? 1f : 0f);
        v += ((on ? 1f : 0f) - v) * k;
        anims.put(s, v);
        return v;
    }

    private static float textY(float y, float h, float size) {
        return y + h / 2f - CAP_TOP * size;
    }

    private static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static String keyName(int key) {
        return key == GLFW.GLFW_KEY_UNKNOWN ? "None" : KeyHelper.getKeyName(key);
    }

    void render(float x, float y, float w, PanelStyle st, float mx, float my, float dt, float alpha, boolean mouseFree) {
        float rh = st.rowH;
        boolean over = mouseFree && inside(mx, my, x, y, w, rh);
        frameDt = dt;
        animate(st, dt, over);
        float a = alpha * Math.min(1f, matchAnim * 1.15f);
        if (a <= 0.004f) return;
        Color accent = st.accent;
        float t = toggleAnim;
        float sweep = t * t * (3f - 2f * t);

        if (st.hoverEffects && hoverAnim > 0.01f) {
            Render2D.rect(x, y, w, rh, argb(Color.WHITE, 0.055f * hoverAnim * a), 0f);
        }
        switch (st.enabledLook) {
            case "Bar" -> {
                if (t > 0.01f) {
                    float barH = (rh - 5f) * sweep;
                    Render2D.rect(x + 1.5f, y + (rh - barH) / 2f, 2f, barH, argb(accent, a), 1f);
                    Render2D.rect(x, y, w, rh, argb(accent, 0.07f * t * a), 0f);
                }
            }
            case "Text", "Glow" -> {
            }
            default -> {
                if (t > 0.005f) {
                    int al = Math.round(a * 0.88f * 255f) << 24;
                    int from = al | (accent.getRGB() & 0xFFFFFF);
                    int to = al | (st.accent2.getRGB() & 0xFFFFFF);
                    Render2D.gradientRect(x, y, w * sweep, rh, new int[]{from, to, to, from}, 0f);
                }
            }
        }
        if (flash > 0.01f) Render2D.rect(x, y, w, rh, argb(Color.WHITE, 0.22f * flash * a), 0f);

        boolean fill = st.enabledLook.equals("Fill");
        Color base = mix(st.theme.secondaryText, st.theme.primaryText, hoverAnim);
        Color nameColour = fill ? mix(base, Color.WHITE, t) : mix(base, accent, t);
        float nudge = st.hoverEffects ? hoverAnim * 1.5f : 0f;
        float nameX = x + PAD + nudge;
        float nameY = textY(y, rh, st.text);
        if (st.enabledLook.equals("Glow") && t > 0.01f) {
            float tw = Fonts.BOLD.getWidth(module.getName(), st.text);
            Render2D.softGlow(nameX - 1f, nameY, tw + 2f, st.text, 3f, 7f, argb(accent, 0.45f * t * a));
        }
        Fonts.BOLD.draw(module.getName(), nameX, nameY, st.text, argb(nameColour, a));

        float right = x + w - PAD;
        if (hasSettings()) {
            Color dots = mix(fill ? mix(st.theme.disabledText, Color.WHITE, t * 0.7f) : st.theme.disabledText, accent, expandAnim);
            for (int i = 0; i < 3; i++) {
                float d = 1.3f;
                Render2D.rect(right - d - i * 2.6f, y + rh / 2f - d / 2f, d, d, argb(dots, a), d / 2f);
            }
            right -= 10f;
        }
        if (binding && bindingSetting == null) {
            float pulse = 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() / 140.0);
            String text = "press a key";
            float tw = Fonts.REGULAR.getWidth(text, st.label * 0.9f);
            Fonts.REGULAR.draw(text, right - tw, textY(y, rh, st.label * 0.9f), st.label * 0.9f, argb(accent, pulse * a));
        } else if (st.binds && module.getKey() != GLFW.GLFW_KEY_UNKNOWN) {
            String key = keyName(module.getKey());
            float size = st.label * 0.88f;
            float tw = Fonts.BOLD.getWidth(key, size);
            Color keyColour = fill ? mix(st.theme.disabledText, Color.WHITE, t * 0.8f) : st.theme.disabledText;
            Fonts.BOLD.draw(key, right - tw, textY(y, rh, size), size, argb(keyColour, a));
        }

        if (over) {
            tipOwner = this;
            tipTitle = module.getName();
            tipText = description();
        }

        if (expandAnim > 0.001f) drawDrawer(x, y + rh, w, st, mx, my, a, mouseFree);
    }

    private void drawDrawer(float x, float top, float w, PanelStyle st, float mx, float my, float alpha, boolean mouseFree) {
        float full = drawerHeight(st, w);
        float shown = full * expandAnim;
        float a = alpha * Math.min(1f, expandAnim * 1.5f);
        Scissor.enable(x, top, w, shown, 2f);
        Render2D.rect(x, top, w, shown, argb(Color.BLACK, 0.2f * a), 0f);
        Render2D.rect(x + 4f, top + 3f, 0.8f, Math.max(0f, shown - 6f), argb(st.accent, 0.55f * a), 0.4f);

        float sx = x + INDENT, sw = settingsWidth(w);
        float y = top + 3f;
        renderSetting(null, sx, y, sw, st, mx, my, a, mouseFree);
        y += st.settingH();
        for (Setting s : module.settings()) {
            if (!s.isVisible()) continue;
            float h = heightOf(s, st, sw);
            renderSetting(s, sx, y, sw, st, mx, my, a, mouseFree);
            y += h;
        }
        Scissor.disable();
    }

    private void label(String text, float x, float y, float h, PanelStyle st, float alpha) {
        Fonts.REGULAR.draw(text, x, textY(y, h, st.label), st.label, argb(st.theme.secondaryText, alpha));
    }

    private void keyBox(String text, boolean live, float right, float y, float h, PanelStyle st, boolean hover, float alpha) {
        float size = st.label * 0.9f;
        float bw = Math.max(18f, Fonts.BOLD.getWidth(text, size) + 8f);
        float bh = h - 4f;
        float bx = right - bw, by = y + 2f;
        Render2D.rect(bx, by, bw, bh, argb(live ? st.accent : (hover ? st.theme.cardHover : st.theme.controlGlass), alpha), 2.5f);
        Fonts.BOLD.drawCentered(text, bx + bw / 2f, textY(by, bh, size), size, argb(live ? Color.WHITE : st.theme.primaryText, alpha));
    }

    private float keyBoxWidth(String text, PanelStyle st) {
        return Math.max(18f, Fonts.BOLD.getWidth(text, st.label * 0.9f) + 8f);
    }

    private void renderSetting(Setting s, float sx, float y, float sw, PanelStyle st, float mx, float my, float a, boolean mouseFree) {
        float r = st.settingH();
        float h = s == null ? r : (openPicker == s ? r : heightOf(s, st, sw));
        boolean over = mouseFree && inside(mx, my, sx - 3f, y, sw + 5f, h);
        if (over && !(s instanceof ButtonSetting)) {
            Render2D.rect(sx - 3f, y, sw + 5f, h, argb(Color.WHITE, 0.04f * a), 2.5f);
        }
        if (over && s != null && s.getDescription() != null && !s.getDescription().isBlank()
                && !s.getDescription().equalsIgnoreCase(s.getName())) {
            tipOwner = s;
            tipTitle = s.getName();
            tipText = s.getDescription();
        }
        float k = st.ease(frameDt, 16f);

        if (s == null) {
            boolean live = binding && bindingSetting == null;
            String text = live ? "..." : keyName(module.getKey());
            label("Keybind", sx, y, r, st, a);
            keyBox(text, live, sx + sw, y, r, st, over && mx > sx + sw - keyBoxWidth(text, st), a);
        } else if (s instanceof BooleanSetting bs) {
            float on = anim(bs, bs.isValue(), k);
            label(bs.getName(), sx, y, r, st, a);
            float box = 7f;
            float bx = sx + sw - box, by = y + (r - box) / 2f;
            Render2D.rect(bx, by, box, box, argb(mix(st.theme.controlGlass, st.accent, on), a), 2f);
            if (on < 0.99f) Render2D.outline(bx, by, box, box, 0.5f, argb(st.theme.border, (1f - on) * a), 2f);
            if (on > 0.02f) {
                float c = 3f * on;
                Render2D.rect(bx + (box - c) / 2f, by + (box - c) / 2f, c, c, argb(Color.WHITE, on * a), c / 2f);
            }
        } else if (s instanceof SliderSettings ss) {
            String value = ss.isInteger() || ss.getValue() == Math.floor(ss.getValue())
                    ? String.valueOf(Math.round(ss.getValue())) : String.format("%.2f", ss.getValue());
            label(ss.getName(), sx, y, r - 2f, st, a);
            float vs = st.label * 0.92f;
            Fonts.BOLD.draw(value, sx + sw - Fonts.BOLD.getWidth(value, vs), textY(y, r - 2f, vs), vs,
                    argb(draggingSlider == ss ? st.accent : st.theme.primaryText, a));
            float range = ss.getMax() - ss.getMin();
            float pct = range <= 0 ? 0f : Math.max(0f, Math.min(1f, (ss.getValue() - ss.getMin()) / range));
            float shownPct = anims.getOrDefault(ss, pct);
            shownPct += (pct - shownPct) * (draggingSlider == ss ? 1f : st.ease(frameDt, 20f));
            anims.put(ss, shownPct);
            float ty = y + r + 0.5f;
            float track = 2.4f;
            Render2D.rect(sx, ty, sw, track, argb(st.theme.controlGlass, a), track / 2f);
            if (shownPct > 0f) {
                int al = Math.round(a * 255f) << 24;
                int from = al | (st.accent.getRGB() & 0xFFFFFF);
                int to = al | (st.accent2.getRGB() & 0xFFFFFF);
                Render2D.gradientRect(sx, ty, Math.max(track, sw * shownPct), track, new int[]{from, to, to, from}, track / 2f);
            }
            boolean hot = draggingSlider == ss || (mouseFree && inside(mx, my, sx - 3f, ty - 4f, sw + 6f, track + 8f));
            float knob = knobAnim(ss, hot, k);
            float kr = 2.2f + knob * 0.9f;
            float kx = sx + sw * shownPct, kcy = ty + track / 2f;
            Render2D.rect(kx - kr, kcy - kr, kr * 2f, kr * 2f, argb(Color.WHITE, a), kr);
            Render2D.rect(kx - 1f, kcy - 1f, 2f, 2f, argb(st.accent, a), 1f);
            if (draggingSlider == ss) {
                sliderX = sx;
                sliderW = sw;
            }
        } else if (s instanceof SelectSetting sel) {
            label(sel.getName(), sx, y, r, st, a);
            String value = sel.getSelected() == null ? "None" : sel.getSelected();
            float vs = st.label * 0.95f;
            float arrow = 5f;
            float vw = Fonts.BOLD.getWidth(value, vs);
            float vx = sx + sw - arrow - vw;
            Color dim = over ? st.theme.primaryText : st.theme.disabledText;
            Fonts.BOLD.draw("‹", vx - arrow - 1f, textY(y, r, vs) - 0.5f, vs * 1.15f, argb(dim, a));
            Fonts.BOLD.draw("›", sx + sw - arrow + 1.5f, textY(y, r, vs) - 0.5f, vs * 1.15f, argb(dim, a));
            Fonts.BOLD.draw(value, vx, textY(y, r, vs), vs, argb(st.accent, a));
        } else if (s instanceof MultiSelectSetting mss) {
            label(mss.getName(), sx, y, r * 0.85f, st, a);
            List<float[]> chips = layoutChips(mss, sx, y + r * 0.85f, sw, st);
            float cs = st.label * 0.88f;
            for (int i = 0; i < chips.size(); i++) {
                String item = mss.getList().get(i);
                float[] c = chips.get(i);
                boolean on = mss.isSelected(item);
                boolean hover = mouseFree && inside(mx, my, c[0], c[1], c[2], CHIP_H);
                Color bg = on ? mix(st.theme.controlGlass, st.accent, 0.55f) : (hover ? st.theme.cardHover : st.theme.controlGlass);
                Render2D.rect(c[0], c[1], c[2], CHIP_H, argb(bg, a), 2.5f);
                Fonts.REGULAR.drawCentered(item, c[0] + c[2] / 2f, textY(c[1], CHIP_H, cs), cs,
                        argb(on ? Color.WHITE : st.theme.secondaryText, a));
            }
        } else if (s instanceof ColorSetting cs) {
            label(cs.getName(), sx, y, r, st, a);
            float swW = 14f, swH = 7f;
            float bx = sx + sw - swW, by = y + (r - swH) / 2f;
            int fadeA = Math.round(a * 255f) << 24;
            Render2D.rect(bx, by, swW, swH, fadeA | (cs.getColorNoAlpha() & 0xFFFFFF), 2f);
            Render2D.outline(bx, by, swW, swH, 0.5f, argb(openPicker == cs ? st.accent : st.theme.border, a), 2f);
            String hex = ColorPicker.hex(cs.getColorNoAlpha());
            float hs = st.label * 0.82f;
            float hw = Fonts.REGULAR.getWidth(hex, hs);
            if (Fonts.REGULAR.getWidth(cs.getName(), st.label) + hw + swW + 8f < sw) {
                Fonts.REGULAR.draw(hex, bx - 3f - hw, textY(y, r, hs), hs, argb(st.theme.disabledText, a));
            }
            if (openPicker == cs) {
                pickerX = sx;
                pickerY = y + r + 3f;
                pickerW = sw;
                float[] hsba = {cs.getHue(), cs.getSaturation(), cs.getBrightness(), cs.getAlpha()};
                ColorPicker.render(pickerX, pickerY, pickerW, hsba, true, cs.getPresets(), a, st.theme, mx, my);
            }
        } else if (s instanceof BindSetting bs) {
            boolean live = binding && bindingSetting == bs;
            String text = live ? "..." : keyName(bs.getKey());
            label(bs.getName(), sx, y, r, st, a);
            keyBox(text, live, sx + sw, y, r, st, over, a);
        } else if (s instanceof TextSetting ts) {
            label(ts.getName(), sx, y, r, st, a);
            float fw = Math.max(40f, sw * 0.5f);
            float fx = sx + sw - fw, fy = y + 1.5f, fh = r - 3f;
            boolean editing = editingText == ts;
            Render2D.rect(fx, fy, fw, fh, argb(editing ? st.theme.cardHover : st.theme.controlGlass, a), 2.5f);
            Render2D.outline(fx, fy, fw, fh, 0.5f, argb(editing ? st.accent : st.theme.border, a), 2.5f);
            String text = ts.getText() == null ? "" : ts.getText();
            float vs = st.label * 0.92f;
            Scissor.enable(fx + 2f, fy, fw - 4f, fh, 2f);
            Fonts.REGULAR.draw(text.isEmpty() && !editing ? "Empty" : text, fx + 3f, textY(fy, fh, vs), vs,
                    argb(text.isEmpty() ? st.theme.disabledText : st.theme.primaryText, a));
            if (editing && System.currentTimeMillis() % 1000 < 500) {
                float caret = fx + 3f + Fonts.REGULAR.getWidth(text, vs) + 0.5f;
                Render2D.rect(caret, fy + 2f, 0.5f, fh - 4f, argb(st.accent, a));
            }
            Scissor.disable();
        } else if (s instanceof ButtonSetting btn) {
            float by = y + 1.5f, bh = r - 3f;
            boolean hover = mouseFree && inside(mx, my, sx, by, sw, bh);
            Render2D.rect(sx, by, sw, bh, argb(hover ? mix(st.theme.cardHover, st.accent, 0.3f) : st.theme.controlGlass, a), 2.5f);
            Render2D.outline(sx, by, sw, bh, 0.5f, argb(hover ? st.accent : st.theme.border, a), 2.5f);
            String text = btn.getButtonName() != null && !btn.getButtonName().isEmpty() ? btn.getButtonName() : btn.getName();
            float vs = st.label * 0.92f;
            Fonts.BOLD.drawCentered(text, sx + sw / 2f, textY(by, bh, vs), vs, argb(hover ? st.theme.primaryText : st.theme.secondaryText, a));
        }
    }

    private float knobAnim(SliderSettings slider, boolean hot, float k) {
        float v = knobAnims.getOrDefault(slider, 0f);
        v += ((hot ? 1f : 0f) - v) * k;
        knobAnims.put(slider, v);
        return v;
    }

    private List<float[]> layoutChips(MultiSelectSetting mss, float x, float y, float width, PanelStyle st) {
        List<float[]> out = new ArrayList<>();
        if (mss.getList() == null) return out;
        float cx = 0f, cy = 0f;
        float size = st.label * 0.88f;
        for (String item : mss.getList()) {
            float w = Fonts.REGULAR.getWidth(item, size) + 8f;
            if (cx > 0f && cx + w > width) {
                cx = 0f;
                cy += CHIP_H + CHIP_GAP;
            }
            out.add(new float[]{x + cx, y + cy, w});
            cx += w + CHIP_GAP;
        }
        return out;
    }

    private static int presets(ColorSetting cs) {
        return cs.getPresets() == null ? 0 : cs.getPresets().length;
    }

    boolean mouseClicked(float x, float y, float w, PanelStyle st, double mx, double my, int button) {
        if (matchAnim < 0.5f) return false;
        float rh = st.rowH;
        if (inside(mx, my, x, y, w, rh)) {
            if (button == 0) {
                module.switchState();
                flash = 1f;
                if (st.sounds) {
                    try {
                        SoundManager.playSound(module.isState() ? SoundManager.ON : SoundManager.OFF);
                    } catch (Exception ignored) {
                    }
                }
            } else if (button == 1) {
                expanded = !expanded;
            } else if (button == 2) {
                binding = true;
                bindingSetting = null;
            }
            return true;
        }
        if (!expanded || expandAnim < 0.6f || my < y + rh || my > y + height(st, w)) return false;

        float sx = x + INDENT, sw = settingsWidth(w);
        float r = st.settingH();
        float sy = y + rh + 3f;
        editingText = null;
        if (my >= sy && my <= sy + r) return clickSetting(null, sx, sy, sw, st, mx, my, button);
        sy += r;
        for (Setting s : module.settings()) {
            if (!s.isVisible()) continue;
            float h = heightOf(s, st, sw);
            if (my >= sy && my <= sy + h) return clickSetting(s, sx, sy, sw, st, mx, my, button);
            sy += h;
        }
        return true;
    }

    private boolean clickSetting(Setting s, float sx, float y, float sw, PanelStyle st, double mx, double my, int button) {
        float r = st.settingH();
        if (s == null) {
            if (button == 0) {
                binding = true;
                bindingSetting = null;
            }
            return true;
        }
        if (s instanceof BooleanSetting bs) {
            if (button == 0) bs.setValue(!bs.isValue());
        } else if (s instanceof SliderSettings ss) {
            if (button == 0) {
                draggingSlider = ss;
                sliderX = sx;
                sliderW = sw;
                updateSlider(mx);
            }
        } else if (s instanceof SelectSetting sel) {
            if (button == 0 || button == 1) {
                String value = sel.getSelected() == null ? "None" : sel.getSelected();
                float valueX = sx + sw - 5f - Fonts.BOLD.getWidth(value, st.label * 0.95f);
                boolean back = button == 1 || (mx >= valueX - 8f && mx < valueX);
                cycle(sel, back ? -1 : 1);
            }
        } else if (s instanceof MultiSelectSetting mss) {
            List<float[]> chips = layoutChips(mss, sx, y + r * 0.85f, sw, st);
            for (int i = 0; i < chips.size(); i++) {
                float[] c = chips.get(i);
                if (button == 0 && inside(mx, my, c[0], c[1], c[2], CHIP_H)) {
                    String item = mss.getList().get(i);
                    if (mss.isSelected(item)) mss.getSelected().remove(item);
                    else mss.getSelected().add(item);
                    break;
                }
            }
        } else if (s instanceof ColorSetting cs) {
            if (button != 0) return true;
            if (my <= y + r) {
                openPicker = openPicker == cs ? null : cs;
                return true;
            }
            if (openPicker != cs) return true;
            float px = sx, py = y + r + 3f;
            int preset = ColorPicker.presetIndex(px, py, sw, true, presets(cs), mx, my);
            if (preset >= 0) {
                float keep = cs.getAlpha();
                cs.setColor(cs.getPresets()[preset]);
                cs.setAlpha(keep);
                return true;
            }
            int part = ColorPicker.part(px, py, sw, true, mx, my);
            if (part != ColorPicker.NONE) {
                draggingColor = cs;
                draggingPart = part;
                pickerX = px;
                pickerY = py;
                pickerW = sw;
                updateColor(mx, my);
            }
        } else if (s instanceof BindSetting bs) {
            if (button == 0) {
                binding = true;
                bindingSetting = bs;
            }
        } else if (s instanceof TextSetting ts) {
            if (button == 0) {
                editingText = ts;
                if (ts.getText() == null) ts.setText("");
            }
        } else if (s instanceof ButtonSetting btn) {
            if (button == 0 && btn.getRunnable() != null) btn.getRunnable().run();
        }
        return true;
    }

    private static void cycle(SelectSetting sel, int direction) {
        List<String> modes = sel.getList();
        if (modes == null || modes.isEmpty()) return;
        int index = modes.indexOf(sel.getSelected());
        sel.setSelected(modes.get(Math.floorMod(index + direction, modes.size())));
    }

    void updateDrag(double mx, double my) {
        if (draggingSlider != null) updateSlider(mx);
        if (draggingColor != null) updateColor(mx, my);
    }

    private void updateSlider(double mx) {
        SliderSettings ss = draggingSlider;
        if (ss == null || sliderW <= 0f) return;
        float pct = (float) Math.max(0d, Math.min(1d, (mx - sliderX) / sliderW));
        float value = ss.getMin() + (ss.getMax() - ss.getMin()) * pct;
        if (ss.isInteger()) value = Math.round(value);
        ss.setValue(Math.max(ss.getMin(), Math.min(ss.getMax(), value)));
    }

    private void updateColor(double mx, double my) {
        if (draggingColor == null || draggingPart == ColorPicker.NONE) return;
        float[] hsba = {draggingColor.getHue(), draggingColor.getSaturation(), draggingColor.getBrightness(), draggingColor.getAlpha()};
        ColorPicker.drag(pickerX, pickerY, pickerW, draggingPart, mx, my, hsba);
        draggingColor.setHue(hsba[0]);
        draggingColor.setSaturation(hsba[1]);
        draggingColor.setBrightness(hsba[2]);
        draggingColor.setAlpha(hsba[3]);
    }

    void mouseReleased() {
        draggingSlider = null;
        draggingColor = null;
        draggingPart = ColorPicker.NONE;
    }

    void bindMouse(int button) {
        finishBinding(button, 0);
    }

    void cancelBinding() {
        binding = false;
        bindingSetting = null;
    }

    private void finishBinding(int key, int type) {
        if (bindingSetting != null) {
            bindingSetting.setKey(key);
            bindingSetting.setType(type);
        } else {
            module.setKey(key);
        }
        binding = false;
        bindingSetting = null;
    }

    boolean keyPressed(int key) {
        if (binding) {
            boolean clear = key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE;
            finishBinding(clear ? GLFW.GLFW_KEY_UNKNOWN : key, 1);
            return true;
        }
        if (editingText != null) {
            String text = editingText.getText() == null ? "" : editingText.getText();
            if (key == GLFW.GLFW_KEY_BACKSPACE && !text.isEmpty()) {
                editingText.setText(text.substring(0, text.length() - 1));
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                editingText = null;
            }
            return true;
        }
        return false;
    }

    boolean charTyped(char c) {
        if (editingText == null) return false;
        String text = editingText.getText() == null ? "" : editingText.getText();
        int max = editingText.getMax() > 0 ? editingText.getMax() : 64;
        if (text.length() < max) editingText.setText(text + c);
        return true;
    }
}
