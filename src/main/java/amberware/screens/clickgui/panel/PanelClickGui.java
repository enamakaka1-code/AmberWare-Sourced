package amberware.screens.clickgui.panel;

import amberware.Initialization;
import amberware.modules.impl.render.ClickGUI;
import amberware.modules.impl.render.CustomCursor;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.screens.clickgui.ClickGui;
import amberware.screens.clickgui.window.WindowClickGui;
import amberware.util.config.impl.bind.BindConfig;
import amberware.util.math.FrameRateCounter;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.pipeline.LiquidGlassPipeline;
import amberware.util.render.shader.Scissor;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.render.RenderTickCounter;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static amberware.screens.clickgui.window.ColorTheme.argb;
import static amberware.screens.clickgui.window.ColorTheme.mix;

public final class PanelClickGui extends ClickGui {
    public static final PanelClickGui INSTANCE = new PanelClickGui();

    private static final float SCALE = 2f;
    private static final float GAP = 8f;
    private static final float TOP = 34f;
    private static final float SEARCH_W = 170f;
    private static final float BAR_H = 16f;
    private static final float BUTTON_W = 44f;
    private static final float CAP_TOP = 0.95f - 0.335f;
    private static final float CLOSE_TIME = 0.16f;
    private static final ModuleCategory[] ORDER = {
            ModuleCategory.COMBAT, ModuleCategory.MOVEMENT, ModuleCategory.RENDER, ModuleCategory.PLAYER, ModuleCategory.MISC,
            ModuleCategory.HVH
    };

    private final List<CategoryPanel> panels = new ArrayList<>();
    private boolean built;
    private boolean closing;
    private long openedAt, closedAt;
    private long lastFrame = System.nanoTime();
    private float screenW = 960f, screenH = 540f;

    private String query = "";
    private boolean searchFocused;
    private float searchFocusAnim, searchHover, configsHover, settingsHover;

    private Object tipOwner;
    private float tipTime;

    private PanelClickGui() {
        super();
    }

    @Override
    public void openGui() {
        if (mc.currentScreen == null) mc.setScreen(this);
    }

    @Override
    protected void init() {
        closing = false;
        openedAt = System.nanoTime();
        lastFrame = openedAt;
        searchFocused = false;
        build();
        GLFW.glfwSetCursorPos(mc.getWindow().getHandle(), mc.getWindow().getWidth() / 2.0, mc.getWindow().getHeight() / 2.0);
        CustomCursor.reset();
    }

    @Override
    public void removed() {
        CustomCursor.syncSystemCursor(mc.getWindow().getHandle(), false);
        for (CategoryPanel panel : panels) panel.dragging = false;
        saveLayout();
        super.removed();
    }

    @Override
    public boolean isClosing() {
        return closing;
    }

    @Override
    public void close() {
        if (closing) return;
        closing = true;
        closedAt = System.nanoTime();
        searchFocused = false;
        forEachRow(ModuleRow::stopTyping);
        long handle = mc.getWindow().getHandle();
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        GLFW.glfwSetCursorPos(handle, mc.getWindow().getWidth() / 2.0, mc.getWindow().getHeight() / 2.0);
    }

    @Override
    public void tick() {
        if (closing && (System.nanoTime() - closedAt) / 1e9f * PanelStyle.read().speed >= CLOSE_TIME) {
            closing = false;
            mc.setScreen(null);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        FrameRateCounter.INSTANCE.recordFrame();
    }

    private void build() {
        List<CategoryPanel> old = new ArrayList<>(panels);
        panels.clear();
        List<ModuleStructure> modules = new ArrayList<>();
        try {
            var repo = Initialization.getInstance().getManager().getModuleRepository();
            if (repo != null) modules.addAll(repo.modules());
        } catch (Exception ignored) {
        }
        for (ModuleCategory category : ORDER) {
            List<ModuleRow> rows = new ArrayList<>();
            CategoryPanel previous = old.stream().filter(p -> p.category == category).findFirst().orElse(null);
            for (ModuleStructure module : modules) {
                if (module.getCategory() != category) continue;
                ModuleRow kept = previous == null ? null
                        : previous.rows.stream().filter(r -> r.module == module).findFirst().orElse(null);
                rows.add(kept != null ? kept : new ModuleRow(module));
            }
            if (category == ModuleCategory.HVH) {
                rows.sort(Comparator
                        .comparingInt((ModuleRow r) -> ModuleCategory.sectionRank(r.module.getSection()))
                        .thenComparing(r -> r.module.getSection())
                        .thenComparing(r -> r.module.getName().toLowerCase(Locale.ROOT)));
            } else {
                rows.sort(Comparator.comparing(r -> r.module.getName().toLowerCase(Locale.ROOT)));
            }
            CategoryPanel panel = new CategoryPanel(category, rows);
            if (previous != null) {
                panel.x = previous.x;
                panel.y = previous.y;
                panel.tx = previous.tx;
                panel.ty = previous.ty;
                panel.collapsed = previous.collapsed;
            }
            panels.add(panel);
        }
        if (!built) {
            loadLayout();
            built = true;
        }
        applyQuery();
    }

    private void forEachRow(java.util.function.Consumer<ModuleRow> action) {
        for (CategoryPanel panel : panels) panel.rows.forEach(action);
    }

    private ModuleRow findRow(java.util.function.Predicate<ModuleRow> test) {
        for (CategoryPanel panel : panels) {
            for (ModuleRow row : panel.rows) {
                if (test.test(row)) return row;
            }
        }
        return null;
    }

    private void defaultLayout() {
        PanelStyle st = PanelStyle.read();
        float sw = Math.max(200f, mc.getWindow().getFramebufferWidth() / SCALE);
        int perRow = Math.max(1, (int) ((sw - GAP) / (st.width + GAP)));
        int columns = Math.min(perRow, panels.size());
        float total = columns * st.width + (columns - 1) * GAP;
        float left = Math.max(GAP, (sw - total) / 2f);
        for (int i = 0; i < panels.size(); i++) {
            CategoryPanel p = panels.get(i);
            p.tx = left + (i % perRow) * (st.width + GAP);
            p.ty = TOP + (i / perRow) * 150f;
            p.x = p.tx;
            p.y = p.ty;
            p.collapsed = false;
        }
    }

    public void resetLayout() {
        if (panels.isEmpty()) build();
        defaultLayout();
        saveLayout();
    }

    private void loadLayout() {
        ClickGUI settings = ClickGUI.getInstance();
        String text = settings == null ? null : settings.layout.getText();
        defaultLayout();
        if (text == null || text.isBlank()) return;
        for (String entry : text.split(";")) {
            String[] parts = entry.split("[:,]");
            if (parts.length < 4) continue;
            for (CategoryPanel p : panels) {
                if (!p.category.name().equals(parts[0])) continue;
                try {
                    p.tx = p.x = Float.parseFloat(parts[1]);
                    p.ty = p.y = Float.parseFloat(parts[2]);
                    p.collapsed = parts[3].equals("1");
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    private void saveLayout() {
        ClickGUI settings = ClickGUI.getInstance();
        if (settings == null || panels.isEmpty()) return;
        StringBuilder out = new StringBuilder();
        for (CategoryPanel p : panels) {
            if (!out.isEmpty()) out.append(';');
            out.append(p.category.name()).append(':').append(Math.round(p.tx * 10f) / 10f).append(',')
                    .append(Math.round(p.ty * 10f) / 10f).append(',').append(p.collapsed ? 1 : 0);
        }
        settings.layout.setText(out.toString());
    }

    private void snap(CategoryPanel moved, PanelStyle st) {
        float best = 7f;
        float snapX = moved.tx, snapY = moved.ty;
        float bestY = 7f;
        List<Float> xs = new ArrayList<>(List.of(GAP, screenW - st.width - GAP));
        List<Float> ys = new ArrayList<>(List.of(GAP, TOP));
        for (CategoryPanel other : panels) {
            if (other == moved) continue;
            xs.add(other.tx);
            xs.add(other.tx + st.width + GAP);
            xs.add(other.tx - st.width - GAP);
            ys.add(other.ty);
            ys.add(other.ty + other.lastHeight() + GAP);
        }
        for (float candidate : xs) {
            float d = Math.abs(candidate - moved.tx);
            if (d < best) {
                best = d;
                snapX = candidate;
            }
        }
        for (float candidate : ys) {
            float d = Math.abs(candidate - moved.ty);
            if (d < bestY) {
                bestY = d;
                snapY = candidate;
            }
        }
        moved.tx = snapX;
        moved.ty = snapY;
    }

    private void bringToFront(CategoryPanel panel) {
        panels.remove(panel);
        panels.add(panel);
    }

    private float barsWidth(PanelStyle st) {
        return (st.search ? SEARCH_W + 4f : 0f) + BUTTON_W * 2f + 4f;
    }

    private float[] searchBox(PanelStyle st) {
        float left = (screenW - barsWidth(st)) / 2f;
        return new float[]{left, 9f, SEARCH_W, BAR_H};
    }

    private float[] button(PanelStyle st, int index) {
        float left = (screenW - barsWidth(st)) / 2f + (st.search ? SEARCH_W + 4f : 0f);
        return new float[]{left + index * (BUTTON_W + 4f), 9f, BUTTON_W, BAR_H};
    }

    private static boolean inside(double mx, double my, float[] box) {
        return mx >= box[0] && mx <= box[0] + box[2] && my >= box[1] && my <= box[1] + box[3];
    }

    private float[] mouse() {
        int guiScale = mc.getWindow().calculateScaleFactor(mc.options.getGuiScale().getValue(), mc.forcesUnicodeFont());
        float scale = SCALE / guiScale;
        return new float[]{(float) mc.mouse.getScaledX(mc.getWindow()) / scale, (float) mc.mouse.getScaledY(mc.getWindow()) / scale};
    }

    private double[] toGui(double x, double y) {
        int guiScale = mc.getWindow().calculateScaleFactor(mc.options.getGuiScale().getValue(), mc.forcesUnicodeFont());
        float scale = SCALE / guiScale;
        return new double[]{x / scale, y / scale};
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float outCubic(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private static float outBack(float t) {
        float c = 1.5f;
        float u = t - 1f;
        return 1f + (c + 1f) * u * u * u + c * u * u;
    }

    private float[] appear(PanelStyle st, int index, CategoryPanel panel) {
        if (closing) {
            float t = clamp01((System.nanoTime() - closedAt) / 1e9f * st.speed / CLOSE_TIME);
            float p = 1f - t * t;
            return new float[]{p, p, 0f, (1f - p) * -10f};
        }
        float t = (System.nanoTime() - openedAt) / 1e9f * st.speed;
        return switch (st.opening) {
            case "Drop" -> {
                float p = clamp01(t / 0.45f);
                float e = outBack(p);
                yield new float[]{p, clamp01(p * 2.2f), 0f, (1f - e) * -36f};
            }
            case "Slide" -> {
                float p = outCubic(clamp01((t - index * 0.03f) / 0.38f));
                float side = panel.x + PanelStyle.read().width / 2f < screenW / 2f ? -1f : 1f;
                yield new float[]{p, p, (1f - p) * 70f * side, 0f};
            }
            case "Fade" -> {
                float p = clamp01(t / 0.24f);
                yield new float[]{p, p, 0f, 0f};
            }
            default -> {
                float p = outCubic(clamp01((t - index * 0.055f) / 0.34f));
                yield new float[]{p, p, 0f, (1f - p) * -20f};
            }
        };
    }

    private float overall(PanelStyle st) {
        if (closing) return 1f - clamp01((System.nanoTime() - closedAt) / 1e9f * st.speed / CLOSE_TIME);
        return outCubic(clamp01((System.nanoTime() - openedAt) / 1e9f * st.speed / 0.25f));
    }

    @Override
    public void renderOverlay(DrawContext context, RenderTickCounter tickCounter) {
        if (mc.getWindow() == null) return;
        PanelStyle st = PanelStyle.read();
        long now = System.nanoTime();
        float dt = Math.min((now - lastFrame) / 1e9f, 0.05f);
        lastFrame = now;
        screenW = mc.getWindow().getFramebufferWidth() / SCALE;
        screenH = mc.getWindow().getFramebufferHeight() / SCALE;
        float[] m = mouse();
        float mx = m[0], my = m[1];
        float fade = overall(st);
        if (closing && fade <= 0.001f) return;

        context.createNewRootLayer();
        if (st.blurWorld && fade > 0.01f) {
            LiquidGlassPipeline.INSTANCE.draw(0, 0, screenW, screenH, 0f, new LiquidGlassPipeline.Look(
                    st.worldBlur * 2f * fade, 0f, 1f, 0f, 0f, 1f, 0, 1f));
        }
        if (st.dim > 0.001f) Render2D.rect(0, 0, screenW, screenH, argb(st.theme.backdropDim, st.dim * fade), 0);

        boolean anyDragging = false;
        for (CategoryPanel panel : panels) {
            panel.update(st, dt, mx, my, screenW, screenH);
            anyDragging |= panel.dragging;
        }

        CategoryPanel hovered = null;
        for (int i = panels.size() - 1; i >= 0; i--) {
            if (panels.get(i).contains(mx, my, st)) {
                hovered = panels.get(i);
                break;
            }
        }

        ModuleRow.beginFrame();
        boolean searching = !query.isBlank();
        for (CategoryPanel panel : panels) {
            int index = indexOf(panel.category);
            float[] ap = appear(st, index, panel);
            if (ap[1] <= 0.004f) continue;
            boolean free = !anyDragging && panel == hovered;
            panel.render(st, mx, my, dt, ap[1], ap[2], ap[3], screenH, searching, free);
        }
        forEachRow(row -> row.updateDrag(mx, my));

        drawBars(st, mx, my, dt, fade);
        drawTooltip(st, mx, my, dt, fade, anyDragging);

        long handle = mc.getWindow().getHandle();
        CustomCursor.syncSystemCursor(handle, !closing);
        if (!closing) CustomCursor.render(handle, mx, my, dt, fade);
    }

    private int indexOf(ModuleCategory category) {
        for (int i = 0; i < ORDER.length; i++) {
            if (ORDER[i] == category) return i;
        }
        return 0;
    }

    private void glassPill(PanelStyle st, float[] b, float alpha) {
        float r = b[3] / 2f;
        Render2D.softGlow(b[0], b[1] + 1.5f, b[2], b[3], r, 9f, argb(Color.BLACK, 0.35f * alpha));
        if (st.glass) {
            LiquidGlassPipeline.INSTANCE.draw(b[0], b[1], b[2], b[3], r, new LiquidGlassPipeline.Look(
                    st.blur * 2f, st.refraction * 0.6f, Math.min(st.edge, r), st.fringe ? 1f : 0f, st.rim, st.saturation,
                    argb(st.theme.shellGlass, st.tint), alpha));
        } else {
            Render2D.rect(b[0], b[1], b[2], b[3], argb(st.theme.shellGlass, 0.94f * alpha), r);
        }
    }

    private void drawBars(PanelStyle st, float mx, float my, float dt, float fade) {
        float t = (System.nanoTime() - openedAt) / 1e9f * st.speed;
        float drop = closing ? fade : outCubic(clamp01(t / 0.32f));
        float a = closing ? fade : drop;
        if (a <= 0.004f) return;
        float dy = (1f - drop) * -16f;

        if (st.search) {
            float[] s = searchBox(st);
            s[1] += dy;
            searchHover += ((inside(mx, my, s) ? 1f : 0f) - searchHover) * st.ease(dt, 16f);
            searchFocusAnim += ((searchFocused || !query.isEmpty() ? 1f : 0f) - searchFocusAnim) * st.ease(dt, 14f);
            glassPill(st, s, a);
            Render2D.outline(s[0], s[1], s[2], s[3], 0.5f,
                    argb(mix(mix(st.theme.border, st.theme.secondaryText, searchHover * 0.5f), st.accent, searchFocusAnim), a), s[3] / 2f);

            float ix = s[0] + 9f, iy = s[1] + s[3] / 2f - 0.5f;
            Color iconColour = mix(st.theme.disabledText, st.accent, searchFocusAnim);
            Render2D.outline(ix - 2.6f, iy - 2.6f, 5.2f, 5.2f, 0.8f, argb(iconColour, a), 2.6f);
            Render2D.rect(ix + 1.6f, iy + 1.6f, 2.4f, 0.9f, argb(iconColour, a), 0.45f);

            float ts = st.label;
            float textX = s[0] + 16f;
            Scissor.enable(textX - 1f, s[1], s[2] - 24f, s[3], SCALE);
            if (query.isEmpty()) {
                Fonts.REGULAR.draw(searchFocused ? "" : "Search modules", textX, s[1] + s[3] / 2f - CAP_TOP * ts, ts,
                        argb(st.theme.disabledText, a));
            } else {
                Fonts.REGULAR.draw(query, textX, s[1] + s[3] / 2f - CAP_TOP * ts, ts, argb(st.theme.primaryText, a));
            }
            if (searchFocused && System.currentTimeMillis() % 1000 < 500) {
                float caret = textX + Fonts.REGULAR.getWidth(query, ts) + 0.5f;
                Render2D.rect(caret, s[1] + 4f, 0.5f, s[3] - 8f, argb(st.accent, a));
            }
            Scissor.disable();
            if (!query.isEmpty()) {
                int found = 0;
                for (CategoryPanel p : panels) found += p.matches();
                String count = String.valueOf(found);
                float cs = st.label * 0.85f;
                Fonts.BOLD.draw(count, s[0] + s[2] - 8f - Fonts.BOLD.getWidth(count, cs), s[1] + s[3] / 2f - CAP_TOP * cs, cs,
                        argb(found == 0 ? st.theme.danger : st.accent, a));
            }
        }

        String[] labels = {"Configs", "Settings"};
        for (int i = 0; i < 2; i++) {
            float[] b = button(st, i);
            b[1] += dy;
            boolean over = inside(mx, my, b);
            if (i == 0) configsHover += ((over ? 1f : 0f) - configsHover) * st.ease(dt, 16f);
            else settingsHover += ((over ? 1f : 0f) - settingsHover) * st.ease(dt, 16f);
            float hover = i == 0 ? configsHover : settingsHover;
            glassPill(st, b, a);
            if (hover > 0.01f) Render2D.rect(b[0], b[1], b[2], b[3], argb(st.accent, 0.22f * hover * a), b[3] / 2f);
            Render2D.outline(b[0], b[1], b[2], b[3], 0.5f, argb(mix(st.theme.border, st.accent, hover), a), b[3] / 2f);
            float ts = st.label * 0.95f;
            Fonts.BOLD.drawCentered(labels[i], b[0] + b[2] / 2f, b[1] + b[3] / 2f - CAP_TOP * ts, ts,
                    argb(mix(st.theme.secondaryText, st.theme.primaryText, hover), a));
        }
    }

    private void drawTooltip(PanelStyle st, float mx, float my, float dt, float fade, boolean dragging) {
        Object owner = st.tooltips && !dragging ? ModuleRow.tipOwner : null;
        if (owner != tipOwner) {
            tipOwner = owner;
            tipTime = 0f;
        }
        if (owner == null || ModuleRow.tipText == null || ModuleRow.tipText.isBlank()) return;
        tipTime += dt;
        if (tipTime < 0.45f) return;
        float a = clamp01((tipTime - 0.45f) * 6f) * fade;

        float size = st.label;
        List<String> lines = wrap(ModuleRow.tipText, 150f, size);
        float width = Fonts.BOLD.getWidth(ModuleRow.tipTitle, size);
        for (String line : lines) width = Math.max(width, Fonts.REGULAR.getWidth(line, size));
        float w = width + 12f, line = size + 2.6f;
        float h = 8f + line * (lines.size() + 1);
        float x = Math.min(mx + 10f, screenW - w - 4f);
        float y = my + 12f;
        if (y + h > screenH - 4f) y = my - h - 6f;
        if (st.glass) {
            LiquidGlassPipeline.INSTANCE.draw(x, y, w, h, 4f, new LiquidGlassPipeline.Look(
                    st.blur * 2f, st.refraction * 0.4f, 5f, 0f, st.rim, st.saturation, argb(st.theme.shellGlass, Math.max(0.6f, st.tint)), a));
        } else {
            Render2D.rect(x, y, w, h, argb(st.theme.shellGlass, 0.96f * a), 4f);
        }
        Render2D.outline(x, y, w, h, 0.5f, argb(mix(st.theme.border, st.accent, 0.5f), a), 4f);
        Fonts.BOLD.draw(ModuleRow.tipTitle, x + 6f, y + 4.5f, size, argb(st.theme.primaryText, a));
        float ly = y + 4.5f + line;
        for (String text : lines) {
            Fonts.REGULAR.draw(text, x + 6f, ly, size, argb(st.theme.secondaryText, a));
            ly += line;
        }
    }

    private static List<String> wrap(String text, float width, float size) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (!current.isEmpty() && Fonts.REGULAR.getWidth(candidate, size) > width) {
                lines.add(current.toString());
                current = new StringBuilder(word);
            } else {
                current = new StringBuilder(candidate);
            }
        }
        if (!current.isEmpty()) lines.add(current.toString());
        return lines;
    }

    private void applyQuery() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        forEachRow(row -> row.setQuery(q));
    }

    private void setQuery(String value) {
        query = value;
        applyQuery();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (closing) return false;
        double[] m = toGui(click.x(), click.y());
        double mx = m[0], my = m[1];
        int button = click.button();
        PanelStyle st = PanelStyle.read();

        ModuleRow binding = findRow(ModuleRow::isBinding);
        if (binding != null) {
            if (button != 0) binding.bindMouse(button);
            else binding.cancelBinding();
            return true;
        }
        forEachRow(ModuleRow::stopTyping);
        searchFocused = false;

        if (st.search && inside(mx, my, searchBox(st))) {
            float[] s = searchBox(st);
            if (!query.isEmpty() && mx >= s[0] + s[2] - 14f) setQuery("");
            else searchFocused = true;
            return true;
        }
        if (inside(mx, my, button(st, 0))) {
            WindowClickGui.INSTANCE.showConfigs();
            return true;
        }
        if (inside(mx, my, button(st, 1))) {
            WindowClickGui.INSTANCE.showSettings();
            return true;
        }

        for (int i = panels.size() - 1; i >= 0; i--) {
            CategoryPanel panel = panels.get(i);
            if (!panel.contains(mx, my, st)) continue;
            bringToFront(panel);
            if (panel.clickHeader(st, mx, my, button)) {
                if (!panel.dragging) saveLayout();
                return true;
            }
            if (panel.clickBody(st, mx, my, button, screenH)) return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        PanelStyle st = PanelStyle.read();
        for (CategoryPanel panel : panels) {
            if (panel.dragging) {
                panel.dragging = false;
                if (st.snap) snap(panel, st);
                saveLayout();
            }
        }
        forEachRow(ModuleRow::mouseReleased);
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (closing) return false;
        float[] m = mouse();
        PanelStyle st = PanelStyle.read();
        for (int i = panels.size() - 1; i >= 0; i--) {
            CategoryPanel panel = panels.get(i);
            if (panel.contains(m[0], m[1], st)) {
                panel.scrollBy((float) (-vertical * 24.0));
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        ModuleRow active = findRow(r -> r.isBinding() || r.isTyping());
        if (active != null) {
            active.keyPressed(key);
            return true;
        }
        if (searchFocused) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
                setQuery(query.substring(0, query.length() - 1));
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER) {
                searchFocused = false;
                return true;
            }
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (searchFocused || !query.isEmpty()) {
                searchFocused = false;
                setQuery("");
                return true;
            }
            close();
            return true;
        }
        if (key == BindConfig.getInstance().getBindKey() && !searchFocused) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (closing) return false;
        char c = (char) input.codepoint();
        if (!Character.isDefined(c) || Character.isISOControl(c)) return super.charTyped(input);
        ModuleRow typing = findRow(ModuleRow::isTyping);
        if (typing != null) return typing.charTyped(c);
        if (PanelStyle.read().search && (searchFocused || c != ' ')) {
            searchFocused = true;
            if (query.length() < 32) setQuery(query + c);
            return true;
        }
        return super.charTyped(input);
    }
}
