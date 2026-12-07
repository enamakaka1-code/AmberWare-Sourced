package amberware.screens.clickgui.panel;

import amberware.modules.module.category.ModuleCategory;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.pipeline.LiquidGlassPipeline;
import amberware.util.render.shader.Scissor;

import java.awt.Color;
import java.util.List;

import static amberware.screens.clickgui.window.ColorTheme.argb;
import static amberware.screens.clickgui.window.ColorTheme.mix;

final class CategoryPanel {
    private static final float CAP_TOP = 0.95f - 0.335f;

    final ModuleCategory category;
    final List<ModuleRow> rows;

    float x, y;
    float tx, ty;
    boolean collapsed;
    boolean dragging;
    float grabX, grabY;
    private float body = 1f;
    private float headerHover, lift;
    private float scroll, targetScroll;
    private float lastHeight;

    CategoryPanel(ModuleCategory category, List<ModuleRow> rows) {
        this.category = category;
        this.rows = rows;
    }

    static String icon(ModuleCategory category) {
        return switch (category) {
            case COMBAT -> "a";
            case MOVEMENT -> "b";
            case RENDER -> "c";
            case PLAYER -> "d";
            default -> "e";
        };
    }

    float contentHeight(PanelStyle st) {
        float h = 0f;
        for (ModuleRow row : rows) h += row.height(st, st.width);
        return h + 3f;
    }

    private float maxBody(PanelStyle st, float screenH) {
        return Math.max(40f, screenH - y - st.headerH() - 8f);
    }

    float bodyHeight(PanelStyle st, float screenH) {
        return Math.min(contentHeight(st), maxBody(st, screenH)) * body;
    }

    float height(PanelStyle st, float screenH) {
        return st.headerH() + bodyHeight(st, screenH);
    }

    float lastHeight() {
        return lastHeight;
    }

    boolean contains(double mx, double my, PanelStyle st) {
        return mx >= x && mx <= x + st.width && my >= y && my <= y + Math.max(st.headerH(), lastHeight);
    }

    boolean onHeader(double mx, double my, PanelStyle st) {
        return mx >= x && mx <= x + st.width && my >= y && my <= y + st.headerH();
    }

    private boolean onToggle(double mx, double my, PanelStyle st) {
        return onHeader(mx, my, st) && mx >= x + st.width - st.headerH();
    }

    int matches() {
        int count = 0;
        for (ModuleRow row : rows) {
            if (row.matches()) count++;
        }
        return count;
    }

    void update(PanelStyle st, float dt, float mx, float my, float screenW, float screenH) {
        if (dragging) {
            tx = mx - grabX;
            ty = my - grabY;
        }
        tx = Math.max(2f, Math.min(screenW - st.width - 2f, tx));
        ty = Math.max(2f, Math.min(screenH - st.headerH() - 2f, ty));
        float follow = dragging ? 60f - 46f * st.dragSmoothing : 18f;
        float k = 1f - (float) Math.exp(-dt * follow);
        x += (tx - x) * k;
        y += (ty - y) * k;
        if (Math.abs(tx - x) < 0.05f) x = tx;
        if (Math.abs(ty - y) < 0.05f) y = ty;

        body += ((collapsed ? 0f : 1f) - body) * st.ease(dt, 12f);
        if (Math.abs((collapsed ? 0f : 1f) - body) < 0.002f) body = collapsed ? 0f : 1f;
        headerHover += ((onHeader(mx, my, st) && !dragging ? 1f : 0f) - headerHover) * st.ease(dt, 16f);
        lift += ((dragging ? 1f : 0f) - lift) * st.ease(dt, 12f);

        float maxScroll = Math.max(0f, contentHeight(st) - maxBody(st, screenH));
        targetScroll = Math.max(0f, Math.min(maxScroll, targetScroll));
        scroll += (targetScroll - scroll) * st.ease(dt, 16f);
    }

    void scrollBy(float amount) {
        targetScroll += amount;
    }

    void render(PanelStyle st, float mx, float my, float dt, float alpha, float dx, float dy, float screenH,
                boolean searching, boolean mouseFree) {
        float px = x + dx, py = y + dy - lift * 1.5f;
        float w = st.width;
        float hh = st.headerH();
        float bodyH = bodyHeight(st, screenH);
        float h = hh + bodyH;
        lastHeight = h;
        float r = st.radius;
        int found = searching ? matches() : rows.size();
        float a = alpha * (searching && found == 0 ? 0.4f : 1f);
        if (a <= 0.004f) return;

        Render2D.softGlow(px, py + 2f + lift * 2f, w, h, r, 12f + lift * 8f, argb(Color.BLACK, (0.42f + 0.15f * lift) * a));
        if (lift > 0.01f) Render2D.softGlow(px, py, w, h, r, 14f, argb(st.accent, 0.18f * lift * a));

        if (st.glass) {
            LiquidGlassPipeline.INSTANCE.draw(px, py, w, h, r, new LiquidGlassPipeline.Look(
                    st.blur * 2f, st.refraction, st.edge, st.fringe ? 1f : 0f, st.rim, st.saturation,
                    argb(st.theme.shellGlass, st.tint), a));
        } else {
            Render2D.rect(px, py, w, h, argb(st.theme.shellGlass, 0.94f * a), r);
        }

        boolean open = bodyH > 0.5f;
        float bottom = open ? 0f : r;
        int al = Math.round(a * 255f) << 24;
        switch (st.header) {
            case "Accent" -> Render2D.rect(px, py, w, hh, argb(st.accent, 0.9f * a), r, r, bottom, bottom);
            case "Glass" -> {
                int from = al | (st.accent.getRGB() & 0xFFFFFF);
                int to = al | (st.accent2.getRGB() & 0xFFFFFF);
                if (open) Render2D.gradientRect(px + 5f, py + hh - 1f, w - 10f, 1f, new int[]{from, to, to, from}, 0.5f);
            }
            case "Line" -> {
                int from = al | (st.accent.getRGB() & 0xFFFFFF);
                int to = al | (st.accent2.getRGB() & 0xFFFFFF);
                Render2D.gradientRect(px + r * 0.6f, py, w - r * 1.2f, 1.5f, new int[]{from, to, to, from}, 0.75f);
            }
            default -> {
                int ga = Math.round(a * 0.9f * 255f) << 24;
                int from = ga | (st.accent.getRGB() & 0xFFFFFF);
                int to = ga | (st.accent2.getRGB() & 0xFFFFFF);
                Render2D.gradientRect(px, py, w, hh, new int[]{from, to, to, from}, r, r, bottom, bottom);
            }
        }
        boolean filled = st.header.equals("Accent") || st.header.equals("Gradient");
        if (headerHover > 0.01f) Render2D.rect(px, py, w, hh, argb(Color.WHITE, 0.06f * headerHover * a), r, r, bottom, bottom);

        Color titleColour = filled ? Color.WHITE : st.theme.primaryText;
        float titleSize = st.text * 1.08f;
        float tx0 = px + 7f;
        if (st.icons) {
            Fonts.CATEGORY_ICONS.drawIconCentered(icon(category), px + 9.5f, py + hh / 2f, titleSize * 1.35f,
                    argb(filled ? Color.WHITE : st.accent, a));
            tx0 = px + 17f;
        }
        Fonts.BOLD.draw(category.getReadableName(), tx0, py + hh / 2f - CAP_TOP * titleSize, titleSize, argb(titleColour, a));

        int on = 0;
        for (ModuleRow row : rows) {
            if (row.module.isState()) on++;
        }
        String count = searching ? found + " found" : on + "/" + rows.size();
        float cs = st.label * 0.85f;
        float cw = Fonts.REGULAR.getWidth(count, cs);
        Color soft = filled ? new Color(255, 255, 255, 190) : st.theme.disabledText;
        Fonts.REGULAR.draw(count, px + w - hh - cw + 1f, py + hh / 2f - CAP_TOP * cs, cs, argb(soft, a));
        float cx = px + w - hh / 2f - 1f, cy = py + hh / 2f;
        Render2D.rect(cx - 3f, cy - 0.5f, 6f, 1f, argb(titleColour, 0.9f * a), 0.5f);
        float vertical = 1f - body;
        if (vertical > 0.01f) Render2D.rect(cx - 0.5f, cy - 3f * vertical, 1f, 6f * vertical, argb(titleColour, 0.9f * a), 0.5f);

        Render2D.outline(px, py, w, h, 0.5f, argb(mix(st.theme.border, st.accent, 0.3f + 0.4f * lift), 0.85f * a), r);

        if (!open) return;
        float top = py + hh;
        Scissor.enable(px, top, w, bodyH, 2f);
        float rowY = top + 1.5f - scroll;
        boolean inBody = mouseFree && mx >= px && mx <= px + w && my >= top && my <= top + bodyH;
        for (ModuleRow row : rows) {
            float rh = row.height(st, w);
            if (rowY + rh >= top && rowY <= top + bodyH) {
                row.render(px, rowY, w, st, mx, my, dt, a, inBody);
            } else {
                row.animate(st, dt, false);
            }
            rowY += rh;
        }
        Scissor.disable();

        float content = contentHeight(st);
        if (content > bodyH + 1f && body > 0.99f) {
            float thumbH = Math.max(14f, bodyH * bodyH / content);
            float thumbY = top + (scroll / (content - bodyH)) * (bodyH - thumbH);
            Render2D.rect(px + w - 2.5f, thumbY + 1f, 1.5f, thumbH - 2f, argb(st.accent, 0.6f * a), 0.75f);
        }
    }

    boolean clickBody(PanelStyle st, double mx, double my, int button, float screenH) {
        float top = y + st.headerH();
        float bodyH = bodyHeight(st, screenH);
        if (my < top || my > top + bodyH || mx < x || mx > x + st.width) return false;
        float rowY = top + 1.5f - scroll;
        for (ModuleRow row : rows) {
            float rh = row.height(st, st.width);
            if (my >= rowY && my <= rowY + rh && row.mouseClicked(x, rowY, st.width, st, mx, my, button)) return true;
            rowY += rh;
        }
        return true;
    }

    boolean clickHeader(PanelStyle st, double mx, double my, int button) {
        if (!onHeader(mx, my, st)) return false;
        if (button == 1 || (button == 0 && onToggle(mx, my, st))) {
            collapsed = !collapsed;
            return true;
        }
        if (button == 0) {
            dragging = true;
            grabX = (float) mx - tx;
            grabY = (float) my - ty;
        }
        return true;
    }
}
