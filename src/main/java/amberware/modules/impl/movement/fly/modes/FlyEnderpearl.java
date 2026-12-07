package amberware.modules.impl.movement.fly.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbMove;
import amberware.lb.LbRotations;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.fly.FlyHotbar;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.math.TaskPriority;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public class FlyEnderpearl extends Mode {
    private final SliderSettings speed = setting(new SliderSettings("Pearl Speed",
            "Fly speed after the pearl landed.").range(0.5f, 2f).setValue(1f));
    private final BooleanSetting moveCorrection = setting(new BooleanSetting("Pearl Move Correction",
            "Keeps your movement in line while looking down to throw.").setValue(true));

    private volatile boolean threwPearl = false;
    private volatile boolean shouldFly = false;

    private LbSequence loop;

    public FlyEnderpearl(ModeGroup group) {
        super(group, "Enderpearl");
    }

    @Override
    public void enable() {
        threwPearl = false;
        shouldFly = false;
        loop = null;
    }

    @Override
    public void disable() {
        FlyHotbar.resetSlot(this);
        threwPearl = false;
        shouldFly = false;
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (loop == null || loop.isDone()) loop = LbSequence.start(this, this::tick);
    }

    private void tick(LbSequence s) {
        if (mc.player.isDead() || mc.player.isSpectator() || mc.player.getAbilities().creativeMode) {
            return;
        }

        if (shouldFly) {
            mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), speed.getValue()));

            if (mc.options.jumpKey.isPressed()) {
                FlyUtil.setVelocityY(speed.getValue());
            } else if (mc.options.sneakKey.isPressed()) {
                FlyUtil.setVelocityY(-speed.getValue());
            } else {
                FlyUtil.setVelocityY(0.0);
            }
            return;
        }

        if (threwPearl) return;

        int slot = FlyHotbar.findSlot(Items.ENDER_PEARL);
        if (slot == -1) return;

        boolean aim = mc.player.getPitch() <= 80;
        float pitch = FlyUtil.random(80f, 90f);
        for (int i = 0; i < 2; i++) {
            if (aim) LbRotations.aim(module, mc.player.getYaw(), pitch, moveCorrection.isValue(), TaskPriority.HIGH_IMPORTANCE_2);
            s.waitTicks(1);
        }

        slot = FlyHotbar.findSlot(Items.ENDER_PEARL);
        if (slot == -1) return;
        FlyHotbar.selectSlotSilently(this, slot, 1);
        FlyHotbar.useItem(FlyHotbar.useHand(slot), LbRotations.serverYaw(), LbRotations.serverPitch());

        threwPearl = true;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (mc.player == null || mc.world == null) return;
        if (event.isSend() && event.getPacket() instanceof TeleportConfirmC2SPacket && isABitAboveGround() && threwPearl) {
            shouldFly = true;
        }
    }

    private boolean isABitAboveGround() {
        for (int y = 0; y <= 5; y++) {
            Box box = mc.player.getBoundingBox();
            Box detection = box.withMinY(box.minY - y);
            BlockPos.Mutable pos = new BlockPos.Mutable(0, (int) Math.floor(detection.minY), 0);
            for (int x = (int) Math.floor(detection.minX); x <= (int) Math.floor(detection.maxX); x++) {
                for (int z = (int) Math.floor(detection.minZ); z <= (int) Math.floor(detection.maxZ); z++) {
                    pos.setX(x);
                    pos.setZ(z);
                    if (mc.world.getBlockState(pos).getBlock() != null) return true;
                }
            }
        }
        return false;
    }
}
