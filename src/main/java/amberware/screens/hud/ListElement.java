package amberware.screens.hud;

import amberware.client.draggables.AbstractHudElement;
import amberware.modules.impl.render.Hud;
import amberware.util.animations.Direction;
import amberware.util.render.shader.Scissor;
import net.minecraft.client.gui.DrawContext;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public abstract class ListElement extends AbstractHudElement {
    protected static final String EXAMPLE = "\u0000example";

    private final Map<String, Float> anims = new LinkedHashMap<>();
    private final Spring width = new Spring();
    private final Spring height = new Spring();
    private long last = System.currentTimeMillis();

    protected ListElement(String name, int x, int y) {
        super(name, x, y, 100, (int) HudKit.listHeight(1), true);
        stopAnimation();
    }

    protected abstract List<String> rows();

    protected abstract String title();

    protected abstract float rowWidth(String id);

    protected abstract void drawRow(DrawContext context, String id, float x, float cy, float w, float a);

    protected float minWidth() {
        return 96f;
    }

    @Override
    public float getRoundingRadius() {
        Hud hud = Hud.getInstance();
        return hud == null ? 3f : hud.panelRadius(getHeight());
    }

    @Override
    public boolean visible() {
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        Hud hud = Hud.getInstance();
        if (alpha <= 0 || hud == null || !hud.isState()) return;

        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        float a = alpha / 255f;

        List<String> ids = rows();
        int count = ids.size();
        if (ids.isEmpty() && isChat(mc.currentScreen)) {
            ids = List.of(EXAMPLE);
            count = 1;
        }
        Set<String> live = new HashSet<>(ids);
        for (String id : ids) anims.putIfAbsent(id, 0f);

        float k = (float) (1.0 - Math.exp(-dt * 12.0));
        Iterator<Map.Entry<String, Float>> it = anims.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Float> e = it.next();
            float target = live.contains(e.getKey()) ? 1f : 0f;
            float v = e.getValue() + (target - e.getValue()) * k;
            if (Math.abs(v - target) < 0.01f) v = target;
            if (v <= 0f && target == 0f) it.remove();
            else e.setValue(v);
        }

        String countText = String.valueOf(count);
        float targetW = Math.max(minWidth(), HudKit.width(title().toUpperCase(), HudKit.TITLE) + HudKit.width(countText, HudKit.TITLE) + 24f);
        float rowCount = 0f;
        for (Map.Entry<String, Float> e : anims.entrySet()) {
            targetW = Math.max(targetW, rowWidth(e.getKey()) + HudKit.PAD * 2f);
            rowCount += e.getValue();
        }

        float w = width.update(targetW, dt);
        float h = height.update(HudKit.listHeight(rowCount), dt);
        float x = getX();
        float y = getY();

        HudKit.panel(x, y, w, h, a);
        HudKit.header(x, y, w, title(), countText, a);
        Scissor.enable(x, y, w, h, 2);
        float offset = 0f;
        for (Map.Entry<String, Float> e : anims.entrySet()) {
            float an = e.getValue();
            if (an <= 0.01f) continue;
            float ry = HudKit.rowY(y, offset);
            drawRow(context, e.getKey(), x + HudKit.PAD, ry + HudKit.ROW / 2f, w - HudKit.PAD * 2f, a * an * an);
            offset += an * HudKit.ROW;
        }
        Scissor.disable();

        setWidth((int) Math.ceil(w));
        setHeight((int) Math.ceil(h));
    }

    protected boolean hasRows() {
        return !anims.isEmpty();
    }
}
