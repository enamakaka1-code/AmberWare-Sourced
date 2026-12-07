package amberware.modules.impl.movement.fly;

import amberware.IMinecraft;
import amberware.events.impl.MouseRotationEvent;
import amberware.lb.LbModule;
import amberware.modules.impl.combat.pvpbot.BotAim;
import amberware.util.input.SimInput;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.concurrent.ThreadLocalRandom;

public final class WindChargeBoost implements IMinecraft {
    private enum Look { NONE, DOWN, BACK }

    private final BotAim aim = new BotAim();
    private Look look = Look.NONE;
    private float throwPitch = 86f, backPitch;
    private int tick, lookTick, thrownTick = -100, holdDown;
    private int ourSlot = -1, prevSlot = -1, switchBackAt = -1;
    private boolean warned;

    public WindChargeBoost() {
        aim.setTickCap(45f, 55f);
    }

    public void tick() {
        tick++;
    }

    public int ticks() {
        return tick;
    }

    public void reset() {
        stop();
        warned = false;
        thrownTick = -100;
    }

    public void stop() {
        look = Look.NONE;
        aim.reset();
        ourSlot = prevSlot = switchBackAt = -1;
    }

    public int windSlot() {
        ClientPlayerEntity player = mc.player;
        if (player == null) return -1;
        int selected = player.getInventory().getSelectedSlot();
        if (player.getInventory().getStack(selected).isOf(Items.WIND_CHARGE)) return selected;
        for (int i = 0; i < 9; i++) if (player.getInventory().getStack(i).isOf(Items.WIND_CHARGE)) return i;
        return -1;
    }

    public boolean charged(int slot) {
        if (slot < 0 || mc.player == null) return false;
        ItemStack stack = mc.player.getInventory().getStack(slot);
        return stack.isOf(Items.WIND_CHARGE) && !mc.player.getItemCooldownManager().isCoolingDown(stack);
    }

    public void warnNoCharges(LbModule module, String message) {
        if (warned) return;
        warned = true;
        module.chat(message);
    }

    public void chargesFound() {
        warned = false;
    }

    public void lookDown() {
        if (look == Look.DOWN || mc.player == null) return;
        if (look == Look.NONE) backPitch = mc.player.getPitch();
        throwPitch = 84f + ThreadLocalRandom.current().nextFloat() * 5f;
        aim.quickFlick(0.12f, 0.2f);
        look = Look.DOWN;
        lookTick = tick;
    }

    public void lookBack() {
        if (look != Look.DOWN) return;
        aim.quickFlick(0.15f, 0.26f);
        look = Look.BACK;
        lookTick = tick;
    }

    public boolean lookingDown() {
        return look == Look.DOWN;
    }

    public boolean aimedDown() {
        return mc.player != null && mc.player.getPitch() >= throwPitch - 7f;
    }

    public boolean throwNow(int slot) {
        ClientPlayerEntity player = mc.player;
        if (player == null || slot < 0 || SimInput.busy()) return false;
        lookDown();
        int selected = player.getInventory().getSelectedSlot();
        if (selected != slot) {
            if (prevSlot < 0) prevSlot = selected;
            ourSlot = slot;
            SimInput.select(slot);
            return false;
        }
        if (!aimedDown() || !SimInput.useReady() || !charged(slot) || !canThrowHere(player) || wouldUseBlock()) return false;
        if (!SimInput.use()) return false;
        thrownTick = tick;
        holdDown = 1 + ThreadLocalRandom.current().nextInt(3);
        switchBackAt = -1;
        return true;
    }

    public void relax(boolean switchBack) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        if (look == Look.DOWN && tick - thrownTick >= holdDown && tick - lookTick >= 2) lookBack();
        if (prevSlot < 0) return;
        if (!switchBack) {
            ourSlot = prevSlot = -1;
            return;
        }
        if (switchBackAt < 0) switchBackAt = tick + 3 + ThreadLocalRandom.current().nextInt(7);
        if (tick < switchBackAt || SimInput.busy()) return;
        if (player.getInventory().getSelectedSlot() == ourSlot && prevSlot != ourSlot) SimInput.select(prevSlot);
        ourSlot = prevSlot = switchBackAt = -1;
    }

    public void onMouse(MouseRotationEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || look == Look.NONE) return;
        Vec3d eyes = player.getEyePos();
        if (look == Look.DOWN) {
            Vec3d feet = player.getEntityPos();
            Vec3d flat = Vec3d.fromPolar(0f, player.getYaw());
            double eyeHeight = player.getEyeY() - player.getY();
            Vec3d point = feet.add(flat.multiply(eyeHeight / Math.tan(Math.toRadians(throwPitch))));
            aim.apply(event, eyes, point, point, "wind-down", 6f, 0.6f, false, 6f, 0.2f);
            return;
        }
        if (Math.abs(player.getPitch() - backPitch) < 5f || tick - lookTick > 20) {
            look = Look.NONE;
            aim.reset();
            return;
        }
        Vec3d point = eyes.add(Vec3d.fromPolar(backPitch, player.getYaw()).multiply(8.0));
        aim.apply(event, eyes, point, point, "wind-back", 6f, 0.6f, false, 8f, 0.2f);
    }

    public static boolean canThrowHere(ClientPlayerEntity player) {
        return !player.isTouchingWater() && !player.isInLava() && !player.isClimbing() && !player.hasVehicle()
                && !player.isGliding() && !player.getAbilities().flying && !player.isUsingItem()
                && !mc.options.useKey.isPressed() && mc.currentScreen == null && mc.getOverlay() == null;
    }

    private static boolean wouldUseBlock() {
        if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || mc.world == null) {
            return false;
        }
        BlockState state = mc.world.getBlockState(hit.getBlockPos());
        return state.hasBlockEntity() || state.isIn(BlockTags.DOORS) || state.isIn(BlockTags.TRAPDOORS)
                || state.isIn(BlockTags.FENCE_GATES) || state.isIn(BlockTags.BUTTONS) || state.isIn(BlockTags.ANVIL)
                || state.isOf(Blocks.LEVER) || state.isOf(Blocks.REPEATER) || state.isOf(Blocks.NOTE_BLOCK)
                || state.isOf(Blocks.CAKE) || state.isOf(Blocks.CRAFTING_TABLE);
    }

    public static double feetAboveGround(ClientPlayerEntity player) {
        BlockPos pos = player.getBlockPos();
        for (int i = 0; i <= 5; i++) {
            BlockPos below = pos.down(i);
            VoxelShape shape = mc.world.getBlockState(below).getCollisionShape(mc.world, below);
            if (!shape.isEmpty()) {
                double top = below.getY() + shape.getMax(Direction.Axis.Y);
                if (top <= player.getY() + 1.0E-4) return player.getY() - top;
            }
        }
        return 99;
    }
}
