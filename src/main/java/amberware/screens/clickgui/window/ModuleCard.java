package amberware.screens.clickgui.window;

import org.lwjgl.glfw.GLFW;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.Setting;
import amberware.modules.module.setting.implement.*;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.shader.Scissor;
import amberware.util.sounds.SoundManager;
import amberware.util.string.KeyHelper;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import static amberware.screens.clickgui.window.ColorTheme.argb;
import static amberware.screens.clickgui.window.ColorTheme.mix;

public class ModuleCard {
    public static final float CARD_H = 34f;

    private static final float PAD_X = 12f;
    private static final float ROW_H = 22f;
    private static final float SLIDER_H = 30f;
    private static final float CHIP_H = 14f;
    private static final float CHIP_GAP = 4f;
    private static final float CTRL_H = 14f;
    private static final float DRAWER_PAD_TOP = 5f;
    private static final float DRAWER_PAD_BOTTOM = 9f;
    private static final float RAIL_INSET = 8f;

    private static final float LABEL_SIZE = 5.6f;
    private static final float VALUE_SIZE = 5.4f;
    private static final float CHIP_TEXT = 5.2f;
    private static final float DESC_SIZE = 5.4f;
    private static final float DESC_LINE = 8f;
    private static final float DESC_PAD = 7f;
    private static final float META_H = 13f;

    private static final float CAP_TOP = 0.95f - 0.335f;
    private static final float COUNT_GAP = 6f;
    private static final float SWITCH_W = 24f;
    private static final float SLIDER_TRACK = 4f;
    private static final float COUNT_TEXT = 4.8f;
    private static final String GEAR_ICON = "l";
    private static final float ARROW_W = 14f;
    private static final String ARROW_LEFT = "‹";
    private static final String ARROW_RIGHT = "›";
    private static final float SWATCH_BTN_W = 58f;

    private final ModuleStructure module;
    private boolean expanded = false;
    private boolean binding = false;
    private BindSetting bindingSetting = null;

    private float toggleAnim;
    private float hoverAnim = 0f;
    private float expandAnim = 0f;
    private float lastWidth = 300f;
    private boolean showDescription = true;
    private float wrappedWidth = -1f;
    private List<String> wrappedDescription = List.of();

    private boolean showCategory = false;

    private SliderSettings draggingSlider = null;
    private ColorSetting draggingColor = null;
    private int draggingColorPart = ColorPicker.NONE;
    private TextSetting editingText = null;

    private ColorSetting openPicker = null;
    private float pickerX, pickerY, pickerW;

    public ModuleCard(ModuleStructure module) {
        this.module = module;
        this.toggleAnim = module.isState() ? 1f : 0f;
    }

    public ModuleStructure getModule() {
        return module;
    }

    public boolean isBinding() {
        return binding;
    }

    public boolean isTyping() {
        return editingText != null;
    }

    public void stopTyping() {
        editingText = null;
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

    public void bindMouse(int mouseButton) {
        finishBinding(mouseButton, 0);
    }

    public void cancelBinding() {
        binding = false;
        bindingSetting = null;
    }

    public float getHeight() {
        return expandAnim > 0.001f ? CARD_H + drawerHeight(lastWidth) * expandAnim : CARD_H;
    }

    private static float drawerWidth(float cardWidth) {
        return cardWidth - PAD_X * 2;
    }

    private static float rowWidth(float drawerWidth) {
        return drawerWidth - RAIL_INSET;
    }

    private float drawerHeight(float cardWidth) {
        float dw = drawerWidth(cardWidth);
        float h = DRAWER_PAD_TOP + META_H + descriptionHeight(dw) + ROW_H + DRAWER_PAD_BOTTOM;
        for (Setting s : module.settings()) {
            if (s.isVisible()) h += rowHeight(s, rowWidth(dw));
        }
        return h;
    }

    private float rowHeight(Setting s, float width) {
        if (s instanceof SliderSettings) return SLIDER_H;
        if (s instanceof ColorSetting cs) {
            return openPicker == cs ? ROW_H + 4f + ColorPicker.height(true, presetCount(cs)) + 6f : ROW_H;
        }
        if (s instanceof MultiSelectSetting mss) {
            List<float[]> chips = layoutChips(mss, 0, 0, width);
            float bottom = chips.isEmpty() ? 0 : chips.get(chips.size() - 1)[1] + CHIP_H;
            return 15f + bottom + 7f;
        }
        return ROW_H;
    }

    private static int presetCount(ColorSetting cs) {
        return cs.getPresets() == null ? 0 : cs.getPresets().length;
    }

    private interface RowVisitor {
        boolean visit(Setting s, float y, float h);
    }

    private boolean forEachRow(float drawerTop, float drawerWidth, RowVisitor visitor) {
        float rowW = rowWidth(drawerWidth);
        float y = drawerTop + DRAWER_PAD_TOP + META_H + descriptionHeight(drawerWidth);
        if (visitor.visit(null, y, ROW_H)) return true;
        y += ROW_H;
        for (Setting s : module.settings()) {
            if (!s.isVisible()) continue;
            float h = rowHeight(s, rowW);
            if (visitor.visit(s, y, h)) return true;
            y += h;
        }
        return false;
    }

    private static float centredTextY(float rowY, float h, float size) {
        return rowY + h / 2f - CAP_TOP * size;
    }

    private static float ctrlY(float rowY, float h) {
        return rowY + (h - CTRL_H) / 2f;
    }

    private List<float[]> layoutChips(MultiSelectSetting mss, float x, float y, float width) {
        List<float[]> out = new ArrayList<>();
        if (mss.getList() == null) return out;
        float cx = 0, cy = 0;
        for (String item : mss.getList()) {
            float w = Fonts.REGULAR.getWidth(item, CHIP_TEXT) + 12f;
            if (cx > 0 && cx + w > width) {
                cx = 0;
                cy += CHIP_H + CHIP_GAP;
            }
            out.add(new float[]{x + cx, y + cy, w});
            cx += w + CHIP_GAP;
        }
        return out;
    }

    private static String keyName(int key) {
        return key == GLFW.GLFW_KEY_UNKNOWN ? "None" : KeyHelper.getKeyName(key);
    }

    private static float chipWidth(String text) {
        return Math.max(40f, Fonts.BOLD.getWidth(text, VALUE_SIZE) + 14f);
    }

    private static float selectWidth(String text) {
        return Math.max(72f, Fonts.BOLD.getWidth(text, VALUE_SIZE) + ARROW_W * 2f + 8f);
    }

    private static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private String usefulDescription() {
        String listed = ModuleDescriptions.get(module.getName());
        if (listed != null && !listed.isBlank()) return listed;
        String desc = module.getDescription();
        if (desc == null || desc.isBlank()) return null;
        String a = desc.replace(" ", "").toLowerCase();
        String b = module.getName().replace(" ", "").toLowerCase();
        return a.equals(b) ? null : desc;
    }

    private List<String> descriptionLines(float width) {
        if (!showDescription) return List.of();
        if (width != wrappedWidth) {
            wrappedWidth = width;
            String desc = usefulDescription();
            wrappedDescription = desc == null ? List.of() : wrap(desc, width);
        }
        return wrappedDescription;
    }

    private float descriptionHeight(float width) {
        List<String> lines = descriptionLines(width);
        return lines.isEmpty() ? 0f : DESC_PAD + lines.size() * DESC_LINE + DESC_PAD;
    }

    private static List<String> wrap(String text, float width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && Fonts.REGULAR.getWidth(candidate, DESC_SIZE) > width) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }

    private int settingCount() {
        int count = 0;
        for (Setting s : module.settings()) {
            if (s.isVisible()) count++;
        }
        return count;
    }

    private float[] countBadge(float cx, float cw) {
        int count = settingCount();
        if (count == 0) return null;
        float badgeW = Fonts.BOLD.getWidth(String.valueOf(count), COUNT_TEXT) + 15f;
        return new float[]{cx + cw - SWITCH_W - PAD_X - COUNT_GAP - badgeW, badgeW};
    }

    private static String categoryIcon(ModuleCategory category) {
        return switch (category) {
            case COMBAT -> "a";
            case MOVEMENT -> "b";
            case RENDER -> "c";
            case PLAYER -> "d";
            default -> "e";
        };
    }

    public void render(float cx, float cy, float cw, float mx, float my, float dt, float alpha,
                       boolean showDescriptions, boolean showCategoryBadge, ColorTheme th) {
        lastWidth = cw;
        showCategory = showCategoryBadge;
        if (showDescription != showDescriptions) {
            showDescription = showDescriptions;
            wrappedWidth = -1f;
        }
        float ease = 1f - (float) Math.exp(-dt * 18f);
        toggleAnim += ((module.isState() ? 1f : 0f) - toggleAnim) * ease;
        hoverAnim += ((inside(mx, my, cx, cy, cw, CARD_H) ? 1f : 0f) - hoverAnim) * ease;
        float targetExpand = expanded ? 1f : 0f;
        expandAnim += (targetExpand - expandAnim) * (1f - (float) Math.exp(-dt * 14f));
        if (Math.abs(targetExpand - expandAnim) < 0.002f) expandAnim = targetExpand;

        float height = getHeight();

        Color surface = mix(th.cardGlass, th.cardHover, hoverAnim);
        Render2D.rect(cx, cy, cw, height, argb(mix(surface, th.accent, 0.07f * toggleAnim), 0.94f * alpha), 6f);
        Color border = mix(th.border, th.accent, toggleAnim * 0.6f);
        Render2D.outline(cx, cy, cw, height, 0.5f, argb(border, (0.55f + 0.3f * toggleAnim) * alpha), 6f);
        if (toggleAnim > 0.01f) {
            float railH = (CARD_H - 14f) * toggleAnim;
            Render2D.rect(cx + 1.5f, cy + (CARD_H - railH) / 2f, 2f, railH, argb(th.accent, alpha), 1f);
        }

        float titleY = centredTextY(cy, CARD_H, 6.8f);
        float titleX = cx + PAD_X;
        Color titleCol = mix(th.secondaryText, th.primaryText, Math.max(toggleAnim, hoverAnim));
        Fonts.BOLD.draw(module.getName(), titleX, titleY, 6.8f, argb(titleCol, alpha));

        float swH = 13f;
        float swX = cx + cw - SWITCH_W - PAD_X;
        float swY = cy + (CARD_H - swH) / 2f;
        float[] badge = countBadge(cx, cw);
        float tagLimit = (badge != null ? badge[0] : swX) - 6f;

        float tagX = titleX + Fonts.BOLD.getWidth(module.getName(), 6.8f) + 6f;
        if (module.getKey() != GLFW.GLFW_KEY_UNKNOWN || (binding && bindingSetting == null)) {
            String kName = binding && bindingSetting == null ? "..." : keyName(module.getKey());
            boolean live = binding && bindingSetting == null;
            float chipW = Fonts.BOLD.getWidth(kName, 5f) + 9f;
            float chipY = cy + (CARD_H - 11f) / 2f;
            if (tagX + chipW <= tagLimit) {
                Render2D.rect(tagX, chipY, chipW, 11f, argb(live ? th.accent : th.controlGlass, alpha), 3f);
                Fonts.BOLD.drawCentered(kName, tagX + chipW / 2f, centredTextY(chipY, 11f, 5f), 5f,
                        argb(live ? Color.WHITE : th.secondaryText, alpha));
                tagX += chipW + 5f;
            }
        }
        String cat = module.getCategory().getReadableName();
        float pillW = Fonts.BOLD.getWidth(cat, 4.8f) + 17f;
        if (showCategory && tagX + pillW <= tagLimit) {
            float pillY = cy + (CARD_H - 11f) / 2f;
            Render2D.rect(tagX, pillY, pillW, 11f, argb(mix(th.controlGlass, th.accent, 0.22f), 0.9f * alpha), 3f);
            Fonts.CATEGORY_ICONS.drawIconCentered(categoryIcon(module.getCategory()), tagX + 6.5f, pillY + 5.5f, 6f,
                    argb(th.accent, alpha));
            Fonts.BOLD.draw(cat, tagX + 11.5f, centredTextY(pillY, 11f, 4.8f), 4.8f, argb(th.secondaryText, alpha));
        }

        if (badge != null) {
            float lift = Math.max(hoverAnim, expandAnim);
            float badgeY = swY + 1f;
            Render2D.rect(badge[0], badgeY, badge[1], 11f,
                    argb(mix(th.controlGlass, th.accent, 0.3f * expandAnim), (0.5f + 0.5f * lift) * alpha), 3f);
            Color fg = mix(th.disabledText, th.primaryText, lift);
            Fonts.CATEGORY_ICONS.drawIconCentered(GEAR_ICON, badge[0] + 6.5f, badgeY + 5.5f, 6f, argb(fg, alpha));
            Fonts.BOLD.draw(String.valueOf(settingCount()), badge[0] + 11f,
                    centredTextY(badgeY, 11f, COUNT_TEXT), COUNT_TEXT, argb(fg, alpha));
        }
        drawSwitch(swX, swY, SWITCH_W, swH, toggleAnim, alpha, th);

        if (expandAnim > 0.001f) {
            float drawerTop = cy + CARD_H;
            float drawerAlpha = alpha * Math.min(1f, expandAnim * 1.4f);
            float drawerH = Math.max(0f, height - CARD_H);
            Scissor.enable(cx, drawerTop, cw, drawerH, WindowClickGui.FIXED_SCALE);
            Render2D.rect(cx + 1f, drawerTop, cw - 2f, drawerH - 1f, argb(th.backdropDim, 0.35f * drawerAlpha), 0f, 0f, 5f, 5f);
            Render2D.rect(cx + PAD_X, drawerTop, cw - PAD_X * 2, 0.5f, argb(th.border, 0.8f * drawerAlpha));

            float sx = cx + PAD_X;
            float sw = drawerWidth(cw);

            float metaY = drawerTop + DRAWER_PAD_TOP;
            drawMeta(sx, metaY, sw, drawerAlpha, th);

            List<String> descLines = descriptionLines(sw);
            if (!descLines.isEmpty()) {
                float dy = metaY + META_H + DESC_PAD - 1f;
                for (String line : descLines) {
                    Fonts.REGULAR.draw(line, sx, dy, DESC_SIZE, argb(th.secondaryText, 0.9f * drawerAlpha));
                    dy += DESC_LINE;
                }
            }
            float rowsTop = metaY + META_H + descriptionHeight(sw);
            Render2D.rect(sx, rowsTop - 1f, sw, 0.5f, argb(th.border, 0.5f * drawerAlpha));

            float railBottom = drawerTop + drawerH - DRAWER_PAD_BOTTOM + 2f;
            if (railBottom > rowsTop + 4f) {
                Render2D.rect(sx + 1.5f, rowsTop + 4f, 0.5f, railBottom - rowsTop - 4f,
                        argb(mix(th.border, th.accent, 0.35f), 0.55f * drawerAlpha), 0.25f);
            }

            float rowX = sx + RAIL_INSET;
            forEachRow(drawerTop, sw, (s, y, h) -> {
                renderRow(s, rowX, y, rowWidth(sw), mx, my, drawerAlpha, th);
                return false;
            });
            Scissor.disable();
        }
    }

    private void drawMeta(float x, float y, float w, float alpha, ColorTheme th) {
        ModuleCategory cat = module.getCategory();
        float baseline = centredTextY(y, META_H, 5.2f);
        Fonts.CATEGORY_ICONS.drawIconCentered(categoryIcon(cat), x + 3f, y + META_H / 2f, 7f, argb(th.accent, 0.9f * alpha));

        float tx = x + 9f;
        String name = cat.getReadableName();
        Fonts.BOLD.draw(name, tx, baseline, 5.2f, argb(th.secondaryText, alpha));
        tx += Fonts.BOLD.getWidth(name, 5.2f) + 5f;

        int count = settingCount();
        String settings = count == 0 ? "no settings" : count + (count == 1 ? " setting" : " settings");
        String bind = module.getKey() == GLFW.GLFW_KEY_UNKNOWN ? "unbound" : "bound to " + keyName(module.getKey());
        Fonts.REGULAR.draw("·  " + settings + "  ·  " + bind, tx, baseline, 5.2f, argb(th.disabledText, alpha));

        String state = module.isState() ? "ENABLED" : "DISABLED";
        float sw = Fonts.BOLD.getWidth(state, 4.6f);
        Fonts.BOLD.draw(state, x + w - sw, baseline + 0.3f, 4.6f,
                argb(module.isState() ? th.accent : th.disabledText, alpha));
    }

    private static void drawSwitch(float x, float y, float w, float h, float on, float alpha, ColorTheme th) {
        Render2D.rect(x, y, w, h, argb(mix(th.controlGlass, th.accent, on), alpha), h / 2f);
        float knob = h - 4f;
        float knobX = x + 2f + (w - knob - 4f) * on;
        Render2D.rect(knobX, y + 2f, knob, knob, argb(mix(th.secondaryText, Color.WHITE, on), alpha), knob / 2f);
    }

    private void drawLabel(String text, float x, float y, float h, float alpha, ColorTheme th) {
        Fonts.REGULAR.draw(text, x, centredTextY(y, h, LABEL_SIZE), LABEL_SIZE, argb(th.secondaryText, alpha));
    }

    private void drawChipButton(String text, float x, float y, float w, boolean active, boolean hover, float alpha, ColorTheme th) {
        Color bg = active ? th.accent : (hover ? th.cardHover : th.controlGlass);
        Render2D.rect(x, y, w, CTRL_H, argb(bg, alpha), 3.5f);
        if (!active) {
            Render2D.outline(x, y, w, CTRL_H, 0.5f, argb(hover ? th.secondaryText : th.border, 0.7f * alpha), 3.5f);
        }
        Color fg = active ? Color.WHITE : (hover ? th.primaryText : th.secondaryText);
        Fonts.BOLD.drawCentered(text, x + w / 2f, centredTextY(y, CTRL_H, VALUE_SIZE), VALUE_SIZE, argb(fg, alpha));
    }

    private static void drawRowHover(float sx, float y, float sw, float h, float alpha, ColorTheme th) {
        Render2D.rect(sx - 4f, y + 0.5f, sw + 8f, h - 1f, argb(th.cardHover, 0.5f * alpha), 4f);
    }

    private static final float TOOLTIP_DELAY = 0.35f;
    private static final float TOOLTIP_WIDTH = 150f;
    private static Setting tooltipSetting;
    private static Setting tooltipCandidate;
    private static float tooltipHover;

    public static void beginTooltipFrame() {
        tooltipCandidate = null;
    }

    public static void drawTooltip(float mx, float my, float dt, float minX, float minY, float maxX, float maxY,
                                   float alpha, ColorTheme th) {
        if (tooltipCandidate != tooltipSetting) {
            tooltipSetting = tooltipCandidate;
            tooltipHover = 0f;
        }
        if (tooltipSetting == null || mx < minX || mx > maxX || my < minY || my > maxY) return;
        tooltipHover += dt;
        if (tooltipHover < TOOLTIP_DELAY) return;
        float fade = Math.min(1f, (tooltipHover - TOOLTIP_DELAY) * 6f) * alpha;

        List<String> lines = wrap(tooltipSetting.getDescription(), TOOLTIP_WIDTH);
        float textW = 0f;
        for (String line : lines) textW = Math.max(textW, Fonts.REGULAR.getWidth(line, DESC_SIZE));
        String title = tooltipSetting.getName();
        textW = Math.max(textW, Fonts.BOLD.getWidth(title, DESC_SIZE));
        float w = textW + 12f;
        float h = 8f + DESC_LINE + lines.size() * DESC_LINE + 4f;
        float x = Math.min(mx + 9f, maxX - w - 2f);
        float y = my + 11f;
        if (y + h > maxY) y = my - h - 4f;

        Render2D.rect(x, y, w, h, argb(th.shellGlass, 0.97f * fade), 4f);
        Render2D.outline(x, y, w, h, 0.5f, argb(mix(th.border, th.accent, 0.5f), 0.9f * fade), 4f);
        Fonts.BOLD.draw(title, x + 6f, y + 5f, DESC_SIZE, argb(th.primaryText, fade));
        float ly = y + 5f + DESC_LINE;
        for (String line : lines) {
            Fonts.REGULAR.draw(line, x + 6f, ly, DESC_SIZE, argb(th.secondaryText, fade));
            ly += DESC_LINE;
        }
    }

    private static boolean hasUsefulDescription(Setting s) {
        String d = s.getDescription();
        return d != null && !d.isBlank() && !d.equalsIgnoreCase(s.getName());
    }

    private void renderRow(Setting s, float sx, float y, float sw, float mx, float my, float alpha, ColorTheme th) {
        float hoverH = s == null ? ROW_H : (openPicker == s ? ROW_H : rowHeight(s, sw));
        if (!(s instanceof ButtonSetting) && inside(mx, my, sx - 4f, y, sw + 8f, hoverH)) {
            drawRowHover(sx, y, sw, hoverH, alpha, th);
        }
        if (s != null && hasUsefulDescription(s) && inside(mx, my, sx - 4f, y, sw + 8f, hoverH)) {
            tooltipCandidate = s;
        }

        if (s == null) {
            boolean active = binding && bindingSetting == null;
            String text = active ? "..." : keyName(module.getKey());
            float w = chipWidth(text);
            float by = ctrlY(y, ROW_H);
            drawLabel("Keybind", sx, y, ROW_H, alpha, th);
            drawChipButton(text, sx + sw - w, by, w, active, inside(mx, my, sx + sw - w, by, w, CTRL_H), alpha, th);
        } else if (s instanceof BooleanSetting bs) {
            drawLabel(bs.getName(), sx, y, ROW_H, alpha, th);
            drawSwitch(sx + sw - 20f, y + (ROW_H - 11f) / 2f, 20f, 11f, bs.isValue() ? 1f : 0f, alpha, th);
        } else if (s instanceof SliderSettings ss) {
            String value = ss.isInteger() || ss.getValue() == Math.floor(ss.getValue())
                    ? String.valueOf(Math.round(ss.getValue())) : String.format("%.2f", ss.getValue());
            drawLabel(ss.getName(), sx, y, 15f, alpha, th);

            float vw = Fonts.BOLD.getWidth(value, VALUE_SIZE) + 9f;
            float vy = y + 2.5f;
            boolean live = draggingSlider == ss;
            Render2D.rect(sx + sw - vw, vy, vw, 11f, argb(live ? th.accent : th.controlGlass, alpha), 3f);
            Fonts.BOLD.drawCentered(value, sx + sw - vw / 2f, centredTextY(vy, 11f, VALUE_SIZE), VALUE_SIZE,
                    argb(live ? Color.WHITE : th.primaryText, alpha));

            float range = ss.getMax() - ss.getMin();
            float pct = range <= 0 ? 0 : Math.max(0f, Math.min(1f, (ss.getValue() - ss.getMin()) / range));
            float trackY = sliderTrackY(y);
            boolean hot = live || inside(mx, my, sx - 4f, trackY - 5f, sw + 8f, SLIDER_TRACK + 10f);
            Render2D.rect(sx, trackY, sw, SLIDER_TRACK, argb(th.controlGlass, alpha), SLIDER_TRACK / 2f);
            if (pct > 0f) {
                int a = Math.round(alpha * 255f) << 24;
                int from = a | (th.accent.getRGB() & 0xFFFFFF);
                int to = a | (th.secondaryAccent.getRGB() & 0xFFFFFF);
                Render2D.gradientRect(sx, trackY, Math.max(SLIDER_TRACK, sw * pct), SLIDER_TRACK,
                        new int[]{from, to, to, from}, SLIDER_TRACK / 2f);
            }
            float kr = hot ? 4.75f : 4f;
            float kx = sx + sw * pct;
            float kcy = trackY + SLIDER_TRACK / 2f;
            Render2D.rect(kx - kr - 0.75f, kcy - kr - 0.75f, (kr + 0.75f) * 2f, (kr + 0.75f) * 2f,
                    argb(Color.BLACK, 0.3f * alpha), kr + 0.75f);
            Render2D.rect(kx - kr, kcy - kr, kr * 2f, kr * 2f, argb(Color.WHITE, alpha), kr);
            Render2D.rect(kx - 1.5f, kcy - 1.5f, 3f, 3f, argb(th.accent, alpha), 1.5f);
        } else if (s instanceof SelectSetting sel) {
            drawLabel(sel.getName(), sx, y, ROW_H, alpha, th);
            String value = sel.getSelected() == null ? "None" : sel.getSelected();
            float w = selectWidth(value);
            float bx = sx + sw - w;
            float by = ctrlY(y, ROW_H);
            boolean hover = inside(mx, my, bx, by, w, CTRL_H);
            boolean leftHot = hover && mx < bx + ARROW_W;
            boolean rightHot = hover && mx > bx + w - ARROW_W;
            Render2D.rect(bx, by, w, CTRL_H, argb(hover ? th.cardHover : th.controlGlass, alpha), 3.5f);
            Render2D.outline(bx, by, w, CTRL_H, 0.5f, argb(hover ? th.secondaryText : th.border, 0.7f * alpha), 3.5f);
            if (leftHot) Render2D.rect(bx, by, ARROW_W, CTRL_H, argb(th.accent, 0.25f * alpha), 3.5f, 0f, 0f, 3.5f);
            if (rightHot) Render2D.rect(bx + w - ARROW_W, by, ARROW_W, CTRL_H, argb(th.accent, 0.25f * alpha), 0f, 3.5f, 3.5f, 0f);
            Fonts.BOLD.drawCentered(ARROW_LEFT, bx + ARROW_W / 2f, by + 2.5f, 7f,
                    argb(leftHot ? th.primaryText : th.secondaryText, alpha));
            Fonts.BOLD.drawCentered(ARROW_RIGHT, bx + w - ARROW_W / 2f, by + 2.5f, 7f,
                    argb(rightHot ? th.primaryText : th.secondaryText, alpha));
            Fonts.BOLD.drawCentered(value, bx + w / 2f, centredTextY(by, CTRL_H, VALUE_SIZE), VALUE_SIZE,
                    argb(th.primaryText, alpha));
        } else if (s instanceof MultiSelectSetting mss) {
            drawLabel(mss.getName(), sx, y, 15f, alpha, th);
            List<float[]> chips = layoutChips(mss, sx, y + 15f, sw);
            for (int i = 0; i < chips.size(); i++) {
                String item = mss.getList().get(i);
                float[] c = chips.get(i);
                boolean on = mss.isSelected(item);
                boolean hover = inside(mx, my, c[0], c[1], c[2], CHIP_H);
                Color bg = on ? mix(th.controlGlass, th.accent, 0.35f) : (hover ? th.cardHover : th.controlGlass);
                Render2D.rect(c[0], c[1], c[2], CHIP_H, argb(bg, alpha), 3f);
                Render2D.outline(c[0], c[1], c[2], CHIP_H, 0.5f,
                        argb(on ? th.accent : (hover ? th.secondaryText : th.border), (on ? 0.85f : 0.6f) * alpha), 3f);
                Fonts.REGULAR.drawCentered(item, c[0] + c[2] / 2f, centredTextY(c[1], CHIP_H, CHIP_TEXT), CHIP_TEXT,
                        argb(on ? th.primaryText : th.secondaryText, alpha));
            }
        } else if (s instanceof ColorSetting cs) {
            drawLabel(cs.getName(), sx, y, ROW_H, alpha, th);
            boolean open = openPicker == cs;
            float bx = sx + sw - SWATCH_BTN_W;
            float by = ctrlY(y, ROW_H);
            boolean hover = inside(mx, my, bx, by, SWATCH_BTN_W, CTRL_H);
            int fadeA = Math.round(alpha * 255f) << 24;
            Render2D.rect(bx, by, SWATCH_BTN_W, CTRL_H, argb(hover || open ? th.cardHover : th.controlGlass, alpha), 3.5f);
            Render2D.outline(bx, by, SWATCH_BTN_W, CTRL_H, 0.5f,
                    argb(open ? th.accent : (hover ? th.secondaryText : th.border), 0.8f * alpha), 3.5f);
            Render2D.rect(bx + 3f, by + 3f, 8f, 8f, fadeA | (cs.getColorNoAlpha() & 0xFFFFFF), 2f);
            Fonts.REGULAR.draw(ColorPicker.hex(cs.getColorNoAlpha()), bx + 14f, centredTextY(by, CTRL_H, 4.8f), 4.8f,
                    argb(open ? th.primaryText : th.secondaryText, alpha));

            if (open) {
                pickerX = sx;
                pickerY = y + ROW_H + 4f;
                pickerW = sw;
                float[] hsba = {cs.getHue(), cs.getSaturation(), cs.getBrightness(), cs.getAlpha()};
                ColorPicker.render(pickerX, pickerY, pickerW, hsba, true, cs.getPresets(), alpha, th, mx, my);
            }
        } else if (s instanceof BindSetting bs) {
            boolean active = binding && bindingSetting == bs;
            String text = active ? "..." : keyName(bs.getKey());
            float w = chipWidth(text);
            float by = ctrlY(y, ROW_H);
            drawLabel(bs.getName(), sx, y, ROW_H, alpha, th);
            drawChipButton(text, sx + sw - w, by, w, active, inside(mx, my, sx + sw - w, by, w, CTRL_H), alpha, th);
        } else if (s instanceof TextSetting ts) {
            drawLabel(ts.getName(), sx, y, ROW_H, alpha, th);
            float w = textFieldWidth(sw);
            float bx = sx + sw - w;
            float by = ctrlY(y, ROW_H);
            boolean editing = editingText == ts;
            boolean hover = inside(mx, my, bx, by, w, CTRL_H);
            Render2D.rect(bx, by, w, CTRL_H, argb(editing || hover ? th.cardHover : th.controlGlass, alpha), 3.5f);
            Render2D.outline(bx, by, w, CTRL_H, 0.5f,
                    argb(editing ? th.accent : (hover ? th.secondaryText : th.border), alpha), 3.5f);
            String text = ts.getText() == null ? "" : ts.getText();
            boolean empty = text.isEmpty();
            Scissor.enable(bx + 3f, by, w - 6f, CTRL_H, WindowClickGui.FIXED_SCALE);
            Fonts.REGULAR.draw(empty && !editing ? "Empty" : text, bx + 5f, centredTextY(by, CTRL_H, VALUE_SIZE), VALUE_SIZE,
                    argb(empty ? th.disabledText : th.primaryText, alpha));
            if (editing && System.currentTimeMillis() % 1000 < 500) {
                float caretX = bx + 5f + (empty ? 0f : Fonts.REGULAR.getWidth(text, VALUE_SIZE)) + 0.5f;
                Render2D.rect(caretX, by + 3f, 0.5f, CTRL_H - 6f, argb(th.accent, alpha));
            }
            Scissor.disable();
        } else if (s instanceof ButtonSetting btn) {
            float by = ctrlY(y, ROW_H);
            boolean hover = inside(mx, my, sx, by, sw, CTRL_H);
            Render2D.rect(sx, by, sw, CTRL_H, argb(hover ? mix(th.cardHover, th.accent, 0.25f) : th.controlGlass, alpha), 3.5f);
            Render2D.outline(sx, by, sw, CTRL_H, 0.5f, argb(hover ? th.accent : th.border, 0.8f * alpha), 3.5f);
            String label = btn.getButtonName() != null && !btn.getButtonName().isEmpty() ? btn.getButtonName() : btn.getName();
            Fonts.BOLD.drawCentered(label, sx + sw / 2f, centredTextY(by, CTRL_H, VALUE_SIZE), VALUE_SIZE,
                    argb(hover ? th.primaryText : th.secondaryText, alpha));
        }
    }

    private static float sliderTrackY(float rowY) {
        return rowY + 19f;
    }

    private static float textFieldWidth(float sw) {
        return Math.max(80f, sw * 0.45f);
    }

    public boolean mouseClicked(float cx, float cy, float cw, double mx, double my, int button) {
        if (inside(mx, my, cx, cy, cw, CARD_H)) {
            if (button == 1) {
                expanded = !expanded;
            } else if (button == 2) {
                binding = true;
                bindingSetting = null;
            } else if (button == 0) {
                float[] badge = countBadge(cx, cw);
                if (badge != null && mx >= badge[0] && mx < badge[0] + badge[1]) {
                    expanded = !expanded;
                } else {
                    module.switchState();
                    try {
                        SoundManager.playSound(module.isState() ? SoundManager.ON : SoundManager.OFF);
                    } catch (Exception ignored) {}
                }
            }
            return true;
        }

        if (!expanded || expandAnim < 0.5f || my < cy + CARD_H || my > cy + getHeight()) return false;

        float sw = drawerWidth(cw);
        float rowX = cx + PAD_X + RAIL_INSET;
        float rowW = rowWidth(sw);
        editingText = null;
        return forEachRow(cy + CARD_H, sw, (s, y, h) -> {
            if (my < y || my > y + h) return false;
            return clickRow(s, rowX, y, rowW, mx, my, button);
        });
    }

    private boolean clickRow(Setting s, float sx, float y, float sw, double mx, double my, int button) {
        float by = ctrlY(y, ROW_H);
        if (s == null) {
            float w = chipWidth(keyName(module.getKey()));
            if (button == 0 && inside(mx, my, sx + sw - w, by, w, CTRL_H)) {
                binding = true;
                bindingSetting = null;
                return true;
            }
        } else if (s instanceof BooleanSetting bs) {
            if (button == 0) {
                bs.setValue(!bs.isValue());
                return true;
            }
        } else if (s instanceof SliderSettings ss) {
            if (button == 0 && my >= sliderTrackY(y) - 5f) {
                draggingSlider = ss;
                updateSlider(ss, sx, sw, mx);
                return true;
            }
        } else if (s instanceof SelectSetting sel) {
            float w = selectWidth(sel.getSelected() == null ? "None" : sel.getSelected());
            float bx = sx + sw - w;
            if (inside(mx, my, bx, by, w, CTRL_H)) {
                if (button == 1) {
                    cycleSelect(sel, -1);
                    return true;
                }
                if (button == 0) {
                    cycleSelect(sel, mx < bx + ARROW_W ? -1 : 1);
                    return true;
                }
            }
        } else if (s instanceof MultiSelectSetting mss) {
            List<float[]> chips = layoutChips(mss, sx, y + 15f, sw);
            for (int i = 0; i < chips.size(); i++) {
                float[] c = chips.get(i);
                if (button == 0 && inside(mx, my, c[0], c[1], c[2], CHIP_H)) {
                    String item = mss.getList().get(i);
                    if (mss.isSelected(item)) mss.getSelected().remove(item);
                    else mss.getSelected().add(item);
                    return true;
                }
            }
        } else if (s instanceof ColorSetting cs) {
            float bx = sx + sw - SWATCH_BTN_W;
            if (button == 0 && inside(mx, my, bx, by, SWATCH_BTN_W, CTRL_H)) {
                openPicker = openPicker == cs ? null : cs;
                return true;
            }
            if (openPicker != cs || button != 0) return false;

            float px = sx, py = y + ROW_H + 4f, pw = sw;
            int preset = ColorPicker.presetIndex(px, py, pw, true, presetCount(cs), mx, my);
            if (preset >= 0) {
                float keep = cs.getAlpha();
                cs.setColor(cs.getPresets()[preset]);
                cs.setAlpha(keep);
                return true;
            }
            int part = ColorPicker.part(px, py, pw, true, mx, my);
            if (part != ColorPicker.NONE) {
                draggingColor = cs;
                draggingColorPart = part;
                pickerX = px;
                pickerY = py;
                pickerW = pw;
                updateColor(mx, my);
                return true;
            }
        } else if (s instanceof BindSetting bs) {
            float w = chipWidth(keyName(bs.getKey()));
            if (button == 0 && inside(mx, my, sx + sw - w, by, w, CTRL_H)) {
                binding = true;
                bindingSetting = bs;
                return true;
            }
        } else if (s instanceof TextSetting ts) {
            float w = textFieldWidth(sw);
            if (button == 0 && inside(mx, my, sx + sw - w, by, w, CTRL_H)) {
                editingText = ts;
                if (ts.getText() == null) ts.setText("");
                return true;
            }
        } else if (s instanceof ButtonSetting btn) {
            if (button == 0 && inside(mx, my, sx, by, sw, CTRL_H)) {
                if (btn.getRunnable() != null) btn.getRunnable().run();
                return true;
            }
        }
        return false;
    }

    public void updateDrag(float cx, float cw, double mx, double my) {
        if (draggingSlider != null) {
            updateSlider(draggingSlider, cx + PAD_X + RAIL_INSET, rowWidth(drawerWidth(cw)), mx);
        }
        if (draggingColor != null) updateColor(mx, my);
    }

    private void updateSlider(SliderSettings ss, float sx, float sw, double mx) {
        float pct = (float) Math.max(0d, Math.min(1d, (mx - sx) / sw));
        float val = ss.getMin() + (ss.getMax() - ss.getMin()) * pct;
        if (ss.isInteger()) val = Math.round(val);
        ss.setValue(Math.max(ss.getMin(), Math.min(ss.getMax(), val)));
    }

    private void updateColor(double mx, double my) {
        if (draggingColor == null || draggingColorPart == ColorPicker.NONE) return;
        float[] hsba = {draggingColor.getHue(), draggingColor.getSaturation(),
                draggingColor.getBrightness(), draggingColor.getAlpha()};
        ColorPicker.drag(pickerX, pickerY, pickerW, draggingColorPart, mx, my, hsba);
        draggingColor.setHue(hsba[0]);
        draggingColor.setSaturation(hsba[1]);
        draggingColor.setBrightness(hsba[2]);
        draggingColor.setAlpha(hsba[3]);
    }

    private static void cycleSelect(SelectSetting sel, int direction) {
        List<String> modes = sel.getList();
        if (modes == null || modes.isEmpty()) return;
        int idx = modes.indexOf(sel.getSelected());
        sel.setSelected(modes.get(Math.floorMod(idx + direction, modes.size())));
    }

    public void mouseReleased() {
        draggingSlider = null;
        draggingColor = null;
        draggingColorPart = ColorPicker.NONE;
    }

    public boolean keyPressed(int keyCode) {
        if (binding) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                finishBinding(GLFW.GLFW_KEY_UNKNOWN, 1);
            } else {
                finishBinding(keyCode, 1);
            }
            return true;
        }
        if (editingText != null) {
            String text = editingText.getText() == null ? "" : editingText.getText();
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !text.isEmpty()) {
                editingText.setText(text.substring(0, text.length() - 1));
            } else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_ESCAPE) {
                editingText = null;
            }
            return true;
        }
        return false;
    }

    public boolean charTyped(char c) {
        if (editingText == null) return false;
        String text = editingText.getText() == null ? "" : editingText.getText();
        int max = editingText.getMax() > 0 ? editingText.getMax() : 64;
        if (text.length() < max) editingText.setText(text + c);
        return true;
    }
}
