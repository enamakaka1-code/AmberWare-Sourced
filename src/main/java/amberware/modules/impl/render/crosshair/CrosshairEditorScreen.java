package amberware.modules.impl.render.crosshair;

import amberware.modules.impl.render.CrossHair;
import amberware.util.render.Render2D;
import amberware.util.render.font.Fonts;
import amberware.util.render.fx.FxColor;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class CrosshairEditorScreen extends Screen {
    private static final float SCALE = 2f;

    private final CrossHair module;
    private final Screen parent;
    private boolean mirrorX = true;
    private boolean mirrorY = true;
    private int paintMode = -1;
    private float canvasX, canvasY, canvasSize, cell;
    private float mx, my;

    public CrosshairEditorScreen(CrossHair module, Screen parent) {
        super(Text.literal("Crosshair Editor"));
        this.module = module;
        this.parent = parent;
        module.syncedGrid();
    }

    private float fixedWidth() {
        return client.getWindow().getFramebufferWidth() / SCALE;
    }

    private float fixedHeight() {
        return client.getWindow().getFramebufferHeight() / SCALE;
    }

    private float toFixed(double coord) {
        return (float) (coord * client.getWindow().getScaleFactor() / SCALE);
    }

    private void layout() {
        float w = fixedWidth(), h = fixedHeight();
        canvasSize = Math.max(110f, Math.min(Math.min(w * 0.5f, h - 150f), 320f));
        canvasX = w / 2f - canvasSize / 2f - 40f;
        canvasY = 56f;
        cell = canvasSize / CrosshairGrid.SIZE;
    }

    private float[] mirrorXBox() {
        return new float[]{canvasX, canvasY + canvasSize + 8f, canvasSize / 2f - 3f, 14f};
    }

    private float[] mirrorYBox() {
        return new float[]{canvasX + canvasSize / 2f + 3f, canvasY + canvasSize + 8f, canvasSize / 2f - 3f, 14f};
    }

    private float[] clearBox() {
        return new float[]{canvasX, canvasY + canvasSize + 28f, canvasSize / 3f - 4f, 18f};
    }

    private float[] resetBox() {
        return new float[]{canvasX + canvasSize / 3f, canvasY + canvasSize + 28f, canvasSize / 3f - 4f, 18f};
    }

    private float[] doneBox() {
        return new float[]{canvasX + canvasSize * 2f / 3f, canvasY + canvasSize + 28f, canvasSize / 3f, 18f};
    }

    private boolean over(float[] b) {
        return mx >= b[0] && my >= b[1] && mx < b[0] + b[2] && my < b[1] + b[3];
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        mx = toFixed(mouseX);
        my = toFixed(mouseY);
        layout();
        float w = fixedWidth(), h = fixedHeight();
        CrosshairGrid grid = module.grid;

        Render2D.beginOverlay();
        Render2D.rect(0f, 0f, w, h, FxColor.getColor(0, 0.6f));
        Fonts.BOLD.drawCentered("Crosshair editor", canvasX + canvasSize / 2f, 18f, 9f, FxColor.getColor(240));
        Fonts.REGULAR.drawCentered("Left click draws  -  right click erases  -  Esc saves", canvasX + canvasSize / 2f, 33f, 6f,
                FxColor.getColor(255, 0.5f));

        Render2D.rect(canvasX, canvasY, canvasSize, canvasSize, FxColor.getColor(18, 0.9f), 4f);
        int c = grid.center();
        for (int i = 1; i < CrosshairGrid.SIZE; i++) {
            boolean axis = i == c || i == c + 1;
            int line = FxColor.getColor(255, axis ? 0.18f : 0.07f);
            float offset = i * cell;
            Render2D.rect(canvasX + offset, canvasY, 0.5f, canvasSize, line);
            Render2D.rect(canvasX, canvasY + offset, canvasSize, 0.5f, line);
        }
        for (int gy = 0; gy < CrosshairGrid.SIZE; gy++) {
            for (int gx = 0; gx < CrosshairGrid.SIZE; gx++) {
                if (!grid.get(gx, gy)) continue;
                Render2D.rect(canvasX + gx * cell + 0.5f, canvasY + gy * cell + 0.5f, cell - 1f, cell - 1f,
                        module.colorAt((gx + gy) * 9, 1f), 1f);
            }
        }
        int hx = cellAt(mx, canvasX), hy = cellAt(my, canvasY);
        if (grid.inBounds(hx, hy)) {
            for (int[] p : mirrored(hx, hy)) {
                Render2D.rect(canvasX + p[0] * cell + 0.5f, canvasY + p[1] * cell + 0.5f, cell - 1f, cell - 1f,
                        module.colorAt((p[0] + p[1]) * 9, 0.35f), 1f);
            }
        }
        Render2D.outline(canvasX, canvasY, canvasSize, canvasSize, 0.5f, FxColor.replAlpha(FxColor.theme(), 0.4f), 4f);

        toggle(mirrorXBox(), "Mirror X", mirrorX);
        toggle(mirrorYBox(), "Mirror Y", mirrorY);
        button(clearBox(), "Clear", false);
        button(resetBox(), "Reset", false);
        button(doneBox(), "Save", true);

        float px = canvasX + canvasSize + 40f;
        float py = canvasY + 10f;
        Fonts.REGULAR.draw("Preview", px, py, 6f, FxColor.getColor(255, 0.6f));
        Render2D.rect(px, py + 10f, 70f, 70f, FxColor.getColor(60, 0.9f), 4f);
        Render2D.rect(px, py + 88f, 70f, 70f, FxColor.getColor(210, 0.9f), 4f);
        module.drawPixels(px + 35f, py + 45f, 0f, 1f);
        module.drawPixels(px + 35f, py + 123f, 0f, 1f);
        Render2D.endOverlay();
    }

    private void toggle(float[] b, String label, boolean on) {
        Render2D.rect(b[0], b[1], b[2], b[3], FxColor.getColor(255, over(b) ? 0.1f : 0.05f), 3f);
        Render2D.rect(b[0] + 4f, b[1] + 4f, 6f, 6f, on ? FxColor.theme() : FxColor.getColor(255, 0.15f), 2f);
        Fonts.REGULAR.draw(label, b[0] + 14f, b[1] + 4.5f, 6f, FxColor.getColor(235));
    }

    private void button(float[] b, String label, boolean accent) {
        int bg = accent ? FxColor.replAlpha(FxColor.theme(), over(b) ? 1f : 0.85f) : FxColor.getColor(255, over(b) ? 0.12f : 0.06f);
        Render2D.rect(b[0], b[1], b[2], b[3], bg, 4f);
        Fonts.BOLD.drawCentered(label, b[0] + b[2] / 2f, b[1] + 6f, 6.5f, FxColor.getColor(245));
    }

    private int cellAt(float mouse, float origin) {
        return cell <= 0f ? -1 : (int) Math.floor((mouse - origin) / cell);
    }

    private boolean overCanvas() {
        return mx >= canvasX && my >= canvasY && mx < canvasX + canvasSize && my < canvasY + canvasSize;
    }

    private int[][] mirrored(int gx, int gy) {
        int last = CrosshairGrid.SIZE - 1;
        if (mirrorX && mirrorY) return new int[][]{{gx, gy}, {last - gx, gy}, {gx, last - gy}, {last - gx, last - gy}};
        if (mirrorX) return new int[][]{{gx, gy}, {last - gx, gy}};
        if (mirrorY) return new int[][]{{gx, gy}, {gx, last - gy}};
        return new int[][]{{gx, gy}};
    }

    private void paint() {
        if (paintMode < 0 || !overCanvas()) return;
        int gx = cellAt(mx, canvasX), gy = cellAt(my, canvasY);
        if (!module.grid.inBounds(gx, gy)) return;
        for (int[] p : mirrored(gx, gy)) module.grid.put(p[0], p[1], paintMode == 1);
        module.saveGrid();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        mx = toFixed(click.x());
        my = toFixed(click.y());
        layout();
        int button = click.button();
        if (overCanvas() && (button == 0 || button == 1)) {
            paintMode = button == 1 ? 0 : 1;
            paint();
            return true;
        }
        if (button != 0) return true;
        if (over(mirrorXBox())) mirrorX = !mirrorX;
        else if (over(mirrorYBox())) mirrorY = !mirrorY;
        else if (over(clearBox())) {
            module.grid.clear();
            module.saveGrid();
        } else if (over(resetBox())) {
            module.grid.reset();
            module.saveGrid();
        } else if (over(doneBox())) close();
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        mx = toFixed(click.x());
        my = toFixed(click.y());
        paint();
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        paintMode = -1;
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.getKeycode() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        module.saveGrid();
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
