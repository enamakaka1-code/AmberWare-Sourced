package amberware.modules.impl.movement.noweb;

import amberware.events.api.EventHandler;
import amberware.events.impl.MouseRotationEvent;
import amberware.lb.LbModule;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbClickTickEvent;
import amberware.modules.impl.combat.pvpbot.BotAim;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.util.input.SimInput;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class NoWebSafe extends ToggleGroup {
    private final BooleanSetting aimAtWeb = setting(new BooleanSetting("Look At Web",
            "Turns your mouse onto a web the crosshair isn't on (like the one at your feet). Off: only mines webs you look at.")
            .setValue(true));
    private final BooleanSetting switchBack = setting(new BooleanSetting("Switch Back",
            "Goes back to the slot you held before, a moment after you are out.").setValue(true));

    private final BotAim aim = new BotAim();

    private final Map<BlockPos, Integer> touched = new LinkedHashMap<>();

    private BlockPos target;
    private Vec3d targetPoint;
    private boolean holding;
    private int reactTicks = -1;
    private int previousSlot = -1;
    private int toolSlot = -1;
    private int switchBackTicks;

    public NoWebSafe(LbModule module) {
        super(module, "Safe", "Never removes the web's slowdown (Grim simulates it). Gets you out legitimately: "
                + "switches to a sword or shears, looks at the web and holds left click until it is mined. "
                + "Turn off to use Mode.", true);
        aim.setNatural(true);
        aim.setTickCap(45f, 30f);
    }

    void touched(BlockPos pos) {
        if (mc.player != null) touched.put(pos.toImmutable(), mc.player.age);
    }

    @Override
    public void disable() {
        release();
        clearTarget();
        touched.clear();
        reactTicks = -1;
        previousSlot = -1;
        toolSlot = -1;
    }

    @EventHandler
    public void onClickTick(LbClickTickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        int age = mc.player.age;

        for (Iterator<Map.Entry<BlockPos, Integer>> it = touched.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<BlockPos, Integer> entry = it.next();
            if (age - entry.getValue() > 2 || !mc.world.getBlockState(entry.getKey()).isOf(Blocks.COBWEB)) it.remove();
        }

        if (SimInput.botPlaying() || mc.currentScreen != null || mc.player.isSpectator()) {
            release();
            clearTarget();
            return;
        }

        if (touched.isEmpty()) {
            release();
            clearTarget();
            reactTicks = -1;
            switchBackIfDone();
            return;
        }

        switchBackTicks = 0;
        if (reactTicks < 0) reactTicks = 2 + ThreadLocalRandom.current().nextInt(5);
        if (reactTicks > 0) {
            reactTicks--;
            return;
        }

        int slot = bestToolSlot();
        if (slot < 0 || mc.player.isUsingItem()) {
            release();
            clearTarget();
            return;
        }

        BlockPos onCrosshair = crosshairWeb();
        if (onCrosshair != null) {
            setTarget(onCrosshair);
        } else if (target == null || !touched.containsKey(target)) {
            setTarget(aimAtWeb.isValue() ? nearestToLook() : null);
        }

        int selected = mc.player.getInventory().getSelectedSlot();
        if (selected != slot) {
            release();
            if (previousSlot < 0) previousSlot = selected;
            toolSlot = slot;
            SimInput.select(slot);
            return;
        }

        if (onCrosshair == null || !onCrosshair.equals(target)) {
            release();
            return;
        }

        if (!holding) {
            if (mc.options.attackKey.isPressed()) return;
            if (!SimInput.attackReady() || !SimInput.attack()) return;
            holding = true;
        }
        setAttackDown(true);
    }

    @EventHandler
    public void onMouseRotation(MouseRotationEvent event) {
        BlockPos web = target;
        Vec3d point = targetPoint;
        if (web == null || point == null || mc.player == null || !aimAtWeb.isValue() || SimInput.botPlaying()) return;

        Vec3d eyes = mc.player.getEyePos();
        Box box = new Box(web);
        aim.apply(event, eyes, point, point, web, 5f, 0.7f, web.equals(crosshairWeb()),
                BotAim.angularSize(eyes, box), 1f);
    }

    private void setTarget(BlockPos web) {
        if (web == null) {
            clearTarget();
            return;
        }
        if (web.equals(target)) return;
        target = web;
        targetPoint = aimPoint(web);
    }

    private void clearTarget() {
        if (target != null) aim.reset();
        target = null;
        targetPoint = null;
    }

    private Vec3d aimPoint(BlockPos web) {
        Vec3d eyes = mc.player.getEyePos();
        Vec3d look = mc.player.getRotationVector();
        double flat = Math.sqrt(look.x * look.x + look.z * look.z);
        double ax = flat > 1.0E-3 ? look.x / flat * 0.3 : 0.0;
        double az = flat > 1.0E-3 ? look.z / flat * 0.3 : 0.0;
        double x = MathHelper.clamp(eyes.x + ax, web.getX() + 0.15, web.getX() + 0.85);
        double z = MathHelper.clamp(eyes.z + az, web.getZ() + 0.15, web.getZ() + 0.85);
        return new Vec3d(x, web.getY() + 0.5, z);
    }

    private BlockPos crosshairWeb() {
        if (mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && touched.containsKey(hit.getBlockPos())) {
            return hit.getBlockPos().toImmutable();
        }
        return null;
    }

    private BlockPos nearestToLook() {
        Vec3d eyes = mc.player.getEyePos();
        Vec3d look = mc.player.getRotationVector();
        double range = mc.player.getBlockInteractionRange();
        BlockPos best = null;
        double bestDot = -2.0;
        for (BlockPos pos : touched.keySet()) {
            Vec3d to = Vec3d.ofCenter(pos).subtract(eyes);
            if (to.lengthSquared() > range * range) continue;
            double dot = to.lengthSquared() < 1.0E-6 ? 1.0 : to.normalize().dotProduct(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = pos;
            }
        }
        return best;
    }

    private int bestToolSlot() {
        BlockState web = Blocks.COBWEB.getDefaultState();
        int selected = mc.player.getInventory().getSelectedSlot();
        float bestSpeed = mc.player.getInventory().getStack(selected).getMiningSpeedMultiplier(web);
        int best = bestSpeed > 1.0f ? selected : -1;
        for (int slot = 0; slot < 9; slot++) {
            float speed = mc.player.getInventory().getStack(slot).getMiningSpeedMultiplier(web);
            if (speed > 1.0f && speed > bestSpeed) {
                bestSpeed = speed;
                best = slot;
            }
        }
        return best;
    }

    private void switchBackIfDone() {
        if (previousSlot < 0) return;
        int selected = mc.player.getInventory().getSelectedSlot();
        if (!switchBack.isValue() || selected != toolSlot) {
            previousSlot = -1;
            return;
        }
        if (switchBackTicks <= 0) switchBackTicks = 4 + ThreadLocalRandom.current().nextInt(7);
        if (--switchBackTicks > 0) return;
        if (SimInput.select(previousSlot)) previousSlot = -1;
    }

    private void release() {
        if (!holding) return;
        holding = false;
        boolean toggled = mc.options.getAttackToggled().getValue();
        setAttackDown(!toggled && physicallyHeld(mc.options.attackKey));
    }

    private void setAttackDown(boolean down) {
        KeyBinding attack = mc.options.attackKey;
        if (attack.isPressed() == down) return;
        attack.setPressed(mc.options.getAttackToggled().getValue() || down);
    }

    private boolean physicallyHeld(KeyBinding key) {
        InputUtil.Key bound = InputUtil.fromTranslationKey(key.getBoundKeyTranslationKey());
        long window = mc.getWindow().getHandle();
        if (bound.getCategory() == InputUtil.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, bound.getCode()) == GLFW.GLFW_PRESS;
        }
        return bound.getCode() != -1 && InputUtil.isKeyPressed(mc.getWindow(), bound.getCode());
    }
}
