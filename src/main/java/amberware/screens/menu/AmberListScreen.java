package amberware.screens.menu;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.Click;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import amberware.util.render.Render2D;
import amberware.util.render.shader.Scissor;

import java.util.List;

import static amberware.screens.menu.GlassUI.*;

public abstract class AmberListScreen extends Screen {
    protected final Screen parent;

    private static final float ROW_H = 40f;
    private static final float PAD = 16f;
    private static final float HEADER_H = 44f;
    private static final float FOOTER_H = 48f;
    private static final float BTN_H = 24f;

    private float scroll;
    private float targetScroll;
    private long lastRenderTime;
    private float fade;
    private float selectY = -1f;

    protected int hoveredRow = -1;
    protected int hoveredAction = -1;
    protected int selectedRow = -1;

    private final float[] rowHover = new float[256];
    private final float[] actionHover = new float[8];

    protected AmberListScreen(Screen parent, String title) {
        super(Text.literal(title));
        this.parent = parent;
    }

    protected abstract String titleText();

    protected abstract String titleNote();

    protected abstract int rowCount();

    protected abstract String rowName(int index);

    protected abstract String rowDetail(int index);

    protected String rowStatus(int index) {
        return null;
    }

    protected Identifier rowIcon(int index) {
        return null;
    }

    protected abstract String[] actions();

    protected boolean actionIsDanger(int index) {
        return false;
    }

    protected abstract void onAction(int index);

    protected abstract void onActivate(int index);

    protected String emptyText() {
        return "Nothing here yet";
    }

    protected int fixedWidth() {
        return client == null || client.getWindow() == null ? 960
                : (int) Math.ceil(client.getWindow().getFramebufferWidth() / MenuStyle.GUI_SCALE);
    }

    protected int fixedHeight() {
        return client == null || client.getWindow() == null ? 540
                : (int) Math.ceil(client.getWindow().getFramebufferHeight() / MenuStyle.GUI_SCALE);
    }

    protected float toFixed(double coord) {
        float currentScale = (float) client.getWindow().getScaleFactor();
        return (float) (coord * currentScale / MenuStyle.GUI_SCALE);
    }

    private float logoWidth() {
        return 150f;
    }

    private float panelW() {
        return Math.min(640f, fixedWidth() - 60f);
    }

    private float panelX() {
        return fixedWidth() / 2f - panelW() / 2f;
    }

    private float panelY() {
        return 22f + logoWidth() * (MenuStyle.LOGO_H / MenuStyle.LOGO_W) + 2f;
    }

    private float panelH() {
        return fixedHeight() - panelY() - 22f;
    }

    private float listTop() {
        return panelY() + HEADER_H + 4f;
    }

    private float listBottom() {
        return panelY() + panelH() - FOOTER_H - 4f;
    }

    private float rowX() {
        return panelX() + 8f;
    }

    private float rowW() {
        return panelW() - 16f - (maxScroll() > 0f ? 8f : 0f);
    }

    private float rowY(int index) {
        return listTop() + index * ROW_H - scroll;
    }

    private float maxScroll() {
        return Math.max(0f, rowCount() * ROW_H - (listBottom() - listTop()));
    }

    private static String label(String action) {
        if (action == null || action.isEmpty()) return "";
        return action.substring(0, 1).toUpperCase() + action.substring(1).toLowerCase();
    }

    private boolean isBack(int index) {
        return "back".equalsIgnoreCase(actions()[index]);
    }

    private float buttonW(int index) {
        return TITLE.getWidth(label(actions()[index]), 7.2f) + 30f;
    }

    private float[] actionXs() {
        String[] actions = actions();
        float[] xs = new float[actions.length];
        float y0 = panelX() + PAD;
        for (int i = 0; i < actions.length; i++) {
            if (isBack(i)) continue;
            xs[i] = y0;
            y0 += buttonW(i) + 6f;
        }
        for (int i = 0; i < actions.length; i++) {
            if (isBack(i)) xs[i] = panelX() + panelW() - PAD - buttonW(i);
        }
        return xs;
    }

    private float actionsY() {
        return panelY() + panelH() - FOOTER_H / 2f - BTN_H / 2f;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        MenuScene.tick();
        MenuScene.render(1f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = Util.getMeasuringTimeMs();
        float dt = lastRenderTime == 0 ? 0.016f : MathHelper.clamp((now - lastRenderTime) / 1000f, 0.001f, 0.1f);
        lastRenderTime = now;
        fade = approach(fade, 1f, dt, 7f);

        float mx = toFixed(mouseX);
        float my = toFixed(mouseY);
        computeHover(mx, my);
        animate(dt);
        scroll = approach(scroll, targetScroll, dt, 16f);

        Render2D.beginOverlay();
        MenuScene.tick();
        MenuScene.render(fade);

        float rise = (1f - fade) * 14f;
        logo(fixedWidth() / 2f, 22f - rise * 0.5f, logoWidth(), fade);

        float px = panelX(), py = panelY() + rise, pw = panelW(), ph = panelH();
        panel(px, py, pw, ph, fade);

        TITLE.draw(titleText(), px + PAD, py + 15f, 11.5f, argb(TEXT, fade));
        String note = titleNote();
        if (note != null && !note.isEmpty()) {
            float tw = TITLE.getWidth(titleText(), 11.5f);
            float nw = BODY.getWidth(note, 6.2f) + 12f;
            float nx = px + PAD + tw + 8f;
            Render2D.rect(nx, py + 15f, nw, 12f, argb(ACCENT, 0.16f * fade), 6f);
            BODY.drawCentered(note, nx + nw / 2f, py + 17.5f, 6.2f, argb(ACCENT_HI, fade));
        }
        divider(px + PAD, py + HEADER_H - 1f, pw - PAD * 2f, fade);

        float top = listTop() + rise, bottom = listBottom() + rise;
        Scissor.enable(px, top - 2f, pw, bottom - top + 4f, (int) MenuStyle.GUI_SCALE);
        drawSelection(rise);
        for (int i = 0; i < rowCount(); i++) {
            float y = rowY(i) + rise;
            if (y + ROW_H < top - 4f || y > bottom + 4f) continue;
            drawRow(i, y);
        }
        Scissor.disable();

        if (rowCount() == 0) {
            BODY.drawCentered(emptyText(), px + pw / 2f, top + (bottom - top) / 2f - 6f, 7.4f, argb(TEXT_FAINT, fade));
        }

        drawScrollbar(top, bottom);
        divider(px + PAD, py + ph - FOOTER_H, pw - PAD * 2f, fade);
        drawActions(rise);

        Render2D.endOverlay();
    }

    private void drawSelection(float rise) {
        if (selectedRow < 0 || selectedRow >= rowCount() || selectY < 0f) return;
        float y = selectY - scroll + rise;
        Render2D.rect(rowX(), y + 2f, rowW(), ROW_H - 4f, argb(ACCENT, 0.13f * fade), 7f);
        Render2D.outline(rowX(), y + 2f, rowW(), ROW_H - 4f, 0.6f, argb(ACCENT_HI, 0.35f * fade), 7f);
    }

    private void drawRow(int index, float y) {
        float hover = rowHover[Math.min(index, rowHover.length - 1)];
        float x = rowX();
        float w = rowW();
        float cy = y + ROW_H / 2f;

        if (hover > 0.01f && index != selectedRow) {
            Render2D.rect(x, y + 2f, w, ROW_H - 4f, argb(0xFFFFFF, 0.05f * hover * fade), 7f);
        }

        float icon = ROW_H - 14f;
        float ix = x + 7f, iy = cy - icon / 2f;
        Identifier id = rowIcon(index);
        if (id != null) {
            Render2D.texture(id, ix, iy, icon, icon, 0f, 5f, argb(0xFFFFFF, fade));
        } else {
            vgrad(ix, iy, icon, icon, argb(0x3A2D5C, fade), argb(0x251C3D, fade), 5f);
            String name = rowName(index);
            String letter = name == null || name.isBlank() ? "?" : name.substring(0, 1).toUpperCase();
            TITLE.drawCentered(letter, ix + icon / 2f, cy - TITLE.getHeight(10f) / 2f, 10f, argb(ACCENT_HI, fade));
        }

        float tx = ix + icon + 10f;
        float textMax = w - (tx - x) - 70f;
        TITLE.draw(fit(rowName(index), TITLE, 8.6f, textMax), tx, cy - 9.5f, 8.6f,
                argb(mix(TEXT_DIM, TEXT, Math.max(hover, index == selectedRow ? 1f : 0f)), fade));
        String detail = rowDetail(index);
        if (detail != null) {
            BODY.draw(fit(detail, BODY, 6.4f, textMax), tx, cy + 1.5f, 6.4f, argb(TEXT_FAINT, fade));
        }

        String status = rowStatus(index);
        if (status != null) {
            float sw = BODY.getWidth(status, 6.2f);
            BODY.draw(status, x + w - sw - 10f, cy - 3.5f, 6.2f, argb(mix(TEXT_FAINT, TEXT_DIM, hover), fade));
        }
    }

    private static String fit(String text, amberware.util.render.font.Font font, float size, float max) {
        if (text == null) return "";
        if (font.getWidth(text, size) <= max) return text;
        String dots = "…";
        int end = text.length();
        while (end > 0 && font.getWidth(text.substring(0, end) + dots, size) > max) end--;
        return text.substring(0, Math.max(0, end)) + dots;
    }

    private void drawScrollbar(float top, float bottom) {
        float max = maxScroll();
        if (max <= 0f) return;
        float trackH = bottom - top;
        float thumbH = Math.max(18f, trackH * (trackH / (rowCount() * ROW_H)));
        float t = MathHelper.clamp(scroll / max, 0f, 1f);
        float x = panelX() + panelW() - 10f;
        Render2D.rect(x, top, 2f, trackH, argb(0xFFFFFF, 0.06f * fade), 1f);
        Render2D.rect(x, top + (trackH - thumbH) * t, 2f, thumbH, argb(ACCENT_HI, 0.8f * fade), 1f);
    }

    private void drawActions(float rise) {
        String[] actions = actions();
        float[] xs = actionXs();
        boolean hasSelection = selectedRow >= 0 && selectedRow < rowCount();
        for (int i = 0; i < actions.length; i++) {
            Kind kind = i == 0 ? Kind.PRIMARY : actionIsDanger(i) ? Kind.DANGER : isBack(i) ? Kind.GHOST : Kind.NORMAL;
            boolean needsRow = i == 0 || actionIsDanger(i);
            float a = fade * (needsRow && !hasSelection ? 0.45f : 1f);
            button(xs[i], actionsY() + rise, buttonW(i), BTN_H, label(actions[i]), null, actionHover[i], kind, true, a);
        }
    }

    private void computeHover(float mx, float my) {
        hoveredRow = -1;
        float top = listTop(), bottom = listBottom();
        if (my >= top && my <= bottom && mx >= rowX() && mx <= rowX() + rowW()) {
            for (int i = 0; i < rowCount(); i++) {
                float y = rowY(i);
                if (my >= y && my <= y + ROW_H) {
                    hoveredRow = i;
                    break;
                }
            }
        }
        hoveredAction = -1;
        float[] xs = actionXs();
        for (int i = 0; i < xs.length; i++) {
            if (inside(mx, my, xs[i], actionsY(), buttonW(i), BTN_H)) hoveredAction = i;
        }
    }

    private void animate(float dt) {
        for (int i = 0; i < Math.min(rowCount(), rowHover.length); i++) {
            rowHover[i] = approach(rowHover[i], i == hoveredRow ? 1f : 0f, dt, 14f);
        }
        for (int i = 0; i < actionHover.length; i++) {
            actionHover[i] = approach(actionHover[i], hoveredAction == i ? 1f : 0f, dt, 14f);
        }
        if (selectedRow >= 0) {
            float target = listTop() + selectedRow * ROW_H;
            selectY = selectY < 0f ? target : approach(selectY, target, dt, 18f);
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0) return super.mouseClicked(click, doubled);
        computeHover(toFixed(click.x()), toFixed(click.y()));
        if (hoveredAction >= 0) {
            onAction(hoveredAction);
            return true;
        }
        if (hoveredRow >= 0) {
            if (doubled && hoveredRow == selectedRow) {
                onActivate(hoveredRow);
            } else {
                selectedRow = hoveredRow;
            }
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        targetScroll = MathHelper.clamp(targetScroll - (float) verticalAmount * 30f, 0f, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            client.setScreen(parent);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER && selectedRow >= 0 && selectedRow < rowCount()) {
            onActivate(selectedRow);
            return true;
        }
        if (key == GLFW.GLFW_KEY_DOWN && rowCount() > 0) {
            selectedRow = Math.min(rowCount() - 1, selectedRow + 1);
            ensureVisible(selectedRow);
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP && rowCount() > 0) {
            selectedRow = Math.max(0, selectedRow - 1);
            ensureVisible(selectedRow);
            return true;
        }
        return super.keyPressed(input);
    }

    private void ensureVisible(int index) {
        float y = index * ROW_H;
        float viewH = listBottom() - listTop();
        if (y < targetScroll) {
            targetScroll = MathHelper.clamp(y, 0f, maxScroll());
        } else if (y + ROW_H > targetScroll + viewH) {
            targetScroll = MathHelper.clamp(y + ROW_H - viewH, 0f, maxScroll());
        }
    }

    protected void clearSelection() {
        selectedRow = -1;
        selectY = -1f;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    protected static String join(List<String> parts, String sep) {
        return String.join(sep, parts);
    }
}
