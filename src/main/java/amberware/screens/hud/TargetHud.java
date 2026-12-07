package amberware.screens.hud;

import amberware.modules.impl.render.TargetHUD;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import amberware.client.draggables.AbstractHudElement;
import amberware.modules.impl.combat.Aura;
import amberware.modules.impl.render.Hud;
import amberware.util.ColorUtil;
import amberware.util.network.Network;
import amberware.util.render.Render2D;
import amberware.util.render.item.ItemRender;
import amberware.util.timer.StopWatch;

public class TargetHud extends AbstractHudElement {
    private static final float W = 128f;
    private static final float H = 38f;
    private static final float FACE = 26f;
    private static final EquipmentSlot[] GEAR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };

    private final StopWatch stopWatch = new StopWatch();
    private LivingEntity lastTarget;

    private float health;
    private float trail;
    private float absorption;
    private float shownHealth;
    private long last = System.currentTimeMillis();

    public TargetHud() {
        super("TargetHud", 10, 80, (int) W, (int) H, true);
    }

    @Override
    public float getRoundingRadius() {
        Hud hud = Hud.getInstance();
        return hud == null ? 3f : hud.panelRadius(H);
    }

    @Override
    public void tick() {
        TargetHUD settings = TargetHUD.getInstance();
        LivingEntity target = settings != null ? settings.pickTarget() : Aura.target;
        if (target != null) {
            lastTarget = target;
            startAnimation();
            stopWatch.reset();
        } else if (isChat(mc.currentScreen) && (settings == null || settings.getSelfInChat().isValue())) {
            lastTarget = mc.player;
            startAnimation();
            stopWatch.reset();
        } else if (stopWatch.finished(10)) {
            stopAnimation();
        }
    }

    private boolean hidden() {
        return lastTarget != null && lastTarget.isInvisible() && !Network.isSpookyTime() && !Network.isCopyTime();
    }

    private static float approach(float current, float target, float dt, float speed) {
        return current + (target - current) * (float) (1.0 - Math.exp(-dt * speed));
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        Hud hud = Hud.getInstance();
        if (alpha <= 0 || lastTarget == null || hud == null) return;

        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;

        float a = (alpha / 255f) * scaleAnimation.getOutput().floatValue();
        if (a <= 0f) return;
        float x = getX();
        float y = getY();
        setWidth((int) W);
        setHeight((int) H);

        HudKit.panel(x, y, W, H, a);
        drawFace(x + HudKit.PAD, y + (H - FACE) / 2f, a);
        drawContent(context, x, y, a, dt);
    }

    private void drawFace(float fx, float fy, float a) {
        EntityRenderer<? super LivingEntity, ?> base = mc.getEntityRenderDispatcher().getRenderer(lastTarget);
        if (!(base instanceof LivingEntityRenderer<?, ?, ?>)) return;

        @SuppressWarnings("unchecked")
        LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?> renderer =
                (LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?>) base;
        LivingEntityRenderState state = renderer.getAndUpdateRenderState(lastTarget, lastTickDelta);
        Identifier texture = renderer.getTexture(state);

        float hurt = lastTarget.hurtTime > 0 ? lastTarget.hurtTime / 10f : 0f;
        int gb = (int) (255 * (1f - hurt * 0.6f));
        int color = ColorUtil.rgba(255, gb, gb, (int) (255 * a));
        float rad = Math.min(3f, HudKit.hud().pillRadius(FACE));
        Render2D.texture(texture, fx, fy, FACE, FACE, 8f / 64f, 8f / 64f, 16f / 64f, 16f / 64f, color, 1f, rad);
        float hat = FACE * 1.08f;
        float off = (hat - FACE) / 2f;
        Render2D.texture(texture, fx - off, fy - off, hat, hat, 40f / 64f, 8f / 64f, 48f / 64f, 16f / 64f, color, 1f, rad);
    }

    private void drawContent(DrawContext context, float x, float y, float a, float dt) {
        float cx = x + HudKit.PAD + FACE + 6f;
        float right = x + W - HudKit.PAD;
        boolean hidden = hidden();

        float hp = hidden ? lastTarget.getMaxHealth() : lastTarget.getHealth();
        float max = Math.max(1f, lastTarget.getMaxHealth());
        float abs = hidden ? 0f : lastTarget.getAbsorptionAmount();

        shownHealth = approach(shownHealth, hidden ? max : hp + abs, dt, 10f);
        String hpText = hidden ? "?" : String.format("%.1f", Math.round(shownHealth * 2f) / 2f);
        float hpW = HudKit.width(hpText, HudKit.TEXT);

        float top = y + (H - FACE) / 2f;
        String name = HudKit.ellipsize(lastTarget.getName().getString(), HudKit.TEXT, right - cx - hpW - 6f);
        HudKit.draw(name, cx, top + 0.5f, HudKit.TEXT, HudKit.text(a));
        HudKit.drawRight(hpText, right, top + 0.5f, HudKit.TEXT, HudKit.text(a));

        float ix = cx - 0.5f;
        float iy = top + 9f;
        boolean any = false;
        for (EquipmentSlot slot : GEAR) {
            ItemStack stack = lastTarget.getEquippedStack(slot);
            if (stack.isEmpty()) continue;
            if (ItemRender.needsContextRender(stack)) ItemRender.drawItemWithContext(context, stack, ix, iy, 0.5f, a);
            else ItemRender.drawItem(stack, ix, iy, 0.5f, a);
            ix += 9.5f;
            any = true;
        }
        if (mc.player != null && lastTarget != mc.player) {
            String dist = String.format("%.1fm", mc.player.distanceTo(lastTarget));
            HudKit.draw(dist, any ? ix + 2f : cx, iy + 1.6f, HudKit.SMALL, HudKit.muted(a));
        } else if (!any) {
            HudKit.draw("no gear", cx, iy + 1.6f, HudKit.SMALL, HudKit.faint(a));
        }

        float target = hidden ? 1f : Math.min(1f, hp / max);
        health = approach(health, target, dt, 12f);
        if (target > trail) trail = target;
        trail = approach(trail, target, dt, 3f);
        absorption = approach(absorption, hidden ? 0f : Math.min(1f, abs / max), dt, 8f);

        float by = top + FACE - 2.5f;
        float bw = right - cx;
        float bh = 2.5f;
        Render2D.rect(cx, by, bw, bh, ColorUtil.rgba(255, 255, 255, (int) (16 * a)), 0f);
        if (trail > health + 0.002f) {
            Render2D.rect(cx, by, bw * trail, bh, ColorUtil.rgba(255, 255, 255, (int) (60 * a)), 0f);
        }
        if (health > 0.002f) {
            int c1 = HudKit.primary(a);
            int c2 = HudKit.secondary(a);
            Render2D.gradientRect(cx, by, bw * health, bh, new int[]{c1, c2, c2, c1}, 0f);
        }
        if (absorption > 0.01f && !Network.isFunTime()) {
            Render2D.rect(cx, by - 1.5f, bw * absorption, 1f, ColorUtil.rgba(250, 204, 21, (int) (230 * a)), 0f);
        }
    }
}
