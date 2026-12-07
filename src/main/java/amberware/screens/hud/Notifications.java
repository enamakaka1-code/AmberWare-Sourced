package amberware.screens.hud;

import net.minecraft.client.gui.DrawContext;
import amberware.client.draggables.AbstractHudElement;
import amberware.modules.impl.render.Hud;
import amberware.util.ColorUtil;
import amberware.util.animations.Animation;
import amberware.util.animations.Decelerate;
import amberware.util.animations.Direction;
import amberware.util.render.Render2D;

import java.util.ArrayList;
import java.util.List;

public class Notifications extends AbstractHudElement {
    private static final int FORCED_GUI_SCALE = 2;
    private static final float H = 16f;
    private static final float GAP = 3f;
    private static final String DEMO = "Notifications show up here";

    private static Notifications instance;

    public static Notifications getInstance() {
        return instance;
    }

    private final List<Notification> list = new ArrayList<>();
    private long last = System.currentTimeMillis();

    public Notifications() {
        super("Notifications", 0, 0, 120, 16, false);
        instance = this;
    }

    @Override
    public boolean visible() {
        return !list.isEmpty();
    }

    @Override
    public void tick() {
        long now = System.currentTimeMillis();
        boolean chat = isChat(mc.currentScreen);
        for (Notification n : list) {
            if (now > n.removeTime || (n.demo && !chat)) n.anim.setDirection(Direction.BACKWARDS);
        }
        list.removeIf(n -> n.anim.isFinished(Direction.BACKWARDS));

        if (chat && list.stream().noneMatch(n -> n.demo)) {
            push(DEMO, null, Long.MAX_VALUE / 4).demo = true;
        }
    }

    public void addNotification(String text, long duration) {
        push(text, null, duration);
    }

    public void addToggle(String module, boolean enabled) {
        push(module, enabled, 1600);
    }

    private Notification push(String text, Boolean state, long duration) {
        long now = System.currentTimeMillis();
        for (Notification n : list) {
            if (state != null && n.state != null && text.equals(n.text)) {
                n.state = state;
                n.startTime = now;
                n.removeTime = now + duration;
                n.anim.setDirection(Direction.FORWARDS);
                return n;
            }
        }
        Animation anim = new Decelerate().setMs(220).setValue(1);
        anim.setDirection(Direction.FORWARDS);
        Notification n = new Notification(text, state, anim, now, now + duration);
        n.y.snap(list.size() * (H + GAP));
        list.add(n);
        if (list.size() > 6) list.removeFirst();
        return n;
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        Hud hud = Hud.getInstance();
        if (alpha <= 0 || hud == null || !hud.isState() || mc.getWindow() == null) return;

        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        float a = alpha / 255f;

        float centerX = mc.getWindow().getFramebufferWidth() / (float) FORCED_GUI_SCALE / 2f;
        float baseY = mc.getWindow().getFramebufferHeight() / (float) FORCED_GUI_SCALE / 2f + 70f;

        float offset = 0f;
        float maxW = 0f;
        for (Notification n : list) {
            float an = Math.max(0f, Math.min(1f, n.anim.getOutput().floatValue()));
            float slot = n.y.update(offset, dt);
            offset += (H + GAP) * an;
            if (an <= 0.01f) continue;

            float ia = an * a;
            float w = width(n);
            float x = centerX - w / 2f;
            float y = baseY + slot + (1f - an) * 4f;
            maxW = Math.max(maxW, w);

            HudKit.panel(x, y, w, H, ia);
            int mark = n.state == null ? HudKit.primary(ia)
                    : n.state ? ColorUtil.rgba(74, 222, 128, (int) (255 * ia)) : ColorUtil.rgba(248, 113, 113, (int) (255 * ia));
            Render2D.rect(x + 5f, y + 4.5f, 1.5f, H - 9f, mark, 0f);

            float cy = y + H / 2f;
            float tx = x + 11f;
            HudKit.draw(n.text, tx, HudKit.ty(cy, HudKit.TEXT), HudKit.TEXT, HudKit.text(ia));
            if (n.state != null) {
                HudKit.draw(n.state ? "enabled" : "disabled", tx + HudKit.width(n.text, HudKit.TEXT) + 3f,
                        HudKit.ty(cy, HudKit.SMALL) + 0.35f, HudKit.SMALL, HudKit.muted(ia));
            }

            float total = n.removeTime - n.startTime;
            if (!n.demo && total > 0) {
                float left = Math.max(0f, Math.min(1f, (n.removeTime - now) / total));
                Render2D.rect(x + 1f, y + H - 1f, (w - 2f) * left, 0.75f, HudKit.primary(0.6f * ia), 0f);
            }
        }

        float bw = Math.max(120f, maxW);
        setX((int) (centerX - bw / 2f));
        setY((int) baseY);
        setWidth((int) Math.ceil(bw));
        setHeight((int) Math.ceil(Math.max(H, offset)));
    }

    private float width(Notification n) {
        float w = 11f + HudKit.width(n.text, HudKit.TEXT) + 7f;
        if (n.state != null) w += 3f + HudKit.width(n.state ? "enabled" : "disabled", HudKit.SMALL);
        return w;
    }

    public static class Notification {
        final String text;
        final Animation anim;
        final Spring y = new Spring();
        Boolean state;
        long startTime;
        long removeTime;
        boolean demo;

        Notification(String text, Boolean state, Animation anim, long startTime, long removeTime) {
            this.text = text;
            this.state = state;
            this.anim = anim;
            this.startTime = startTime;
            this.removeTime = removeTime;
        }
    }
}
