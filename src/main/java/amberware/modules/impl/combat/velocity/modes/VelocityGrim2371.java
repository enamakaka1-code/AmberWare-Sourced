package amberware.modules.impl.combat.velocity.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbBlink;
import amberware.lb.LbNet;
import amberware.lb.LbRotations;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbPlayerTickEvent;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;

public class VelocityGrim2371 extends VelocityMode {
    private static final int MAX_FREEZE_TICKS = 20;

    private volatile boolean cancelNextVelocity;
    private volatile boolean delay;
    private volatile boolean needClick;

    private volatile boolean waitForPing;
    private volatile boolean waitForUpdate;

    private BlockHitResult hitResult;
    private volatile boolean shouldSkip;

    private int freezeTicks;

    public VelocityGrim2371(ModeGroup group) {
        super(group, "Grim2371");
    }

    @Override
    public void enable() {
        cancelNextVelocity = false;
        delay = false;
        needClick = false;
        waitForUpdate = false;
        hitResult = null;
        shouldSkip = false;
        freezeTicks = 0;
    }

    @Override
    public void disable() {
        LbBlink.flush(false);
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        Packet<?> packet = event.getPacket();

        if (packet instanceof PlayerInteractEntityC2SPacket || packet instanceof PlayerInteractBlockC2SPacket) {
            shouldSkip = true;
        } else if (packet instanceof PlayerMoveC2SPacket move && move.changesPosition() && waitForUpdate) {
            event.cancel();
        } else if (packet instanceof CommonPongC2SPacket && waitForPing) {
            later(1, () -> {
                waitForUpdate = false;
                waitForPing = false;
            });
            return;
        }

        if (event.isCancelled()) {
            return;
        }

        if (packet instanceof BlockUpdateS2CPacket blockUpdate && waitForUpdate && blockUpdate.getPos().equals(player.getBlockPos())) {
            later(1, () -> {
                waitForPing = true;
                needClick = false;
            });
            return;
        }

        if (waitForUpdate || delay) {
            return;
        }

        if (VelocityUtil.isLocalPlayerDamage(packet)) {
            cancelNextVelocity = true;
        } else if (cancelNextVelocity && VelocityUtil.isLocalPlayerVelocity(packet)) {
            event.cancel();
            delay = true;
            cancelNextVelocity = false;
            needClick = true;
        }
    }

    @EventHandler
    public void onBlinkPacket(LbBlinkPacketEvent event) {
        if (paused()) return;
        if (waitForUpdate || !delay || event.isOutgoing()) {
            return;
        }

        event.setAction(LbBlink.Action.QUEUE);
    }

    @EventHandler
    public void onPlayerTick(LbPlayerTickEvent event) {
        if (paused()) return;
        ClientPlayerEntity player = mc.player;

        if (needClick && !shouldSkip && !player.isUsingItem()) {
            BlockHitResult trace = VelocityUtil.traceFromPlayer(LbRotations.serverYaw(), 90f);
            hitResult = trace.getBlockPos().offset(trace.getSide()).equals(player.getBlockPos()) ? trace : null;
        }

        BlockHitResult hit = hitResult;
        if (hit != null) {
            delay = false;

            LbBlink.flush(false);

            ActionResult result = mc.interactionManager.interactBlock(player, Hand.MAIN_HAND, hit);
            if (result instanceof ActionResult.Success success && success.swingSource() == ActionResult.SwingSource.CLIENT) {
                player.swingHand(Hand.MAIN_HAND);
            }

            if (LbRotations.serverPitch() != 90f) {
                LbNet.send(new PlayerMoveC2SPacket.LookAndOnGround(player.getYaw(), 90f, player.isOnGround(), player.horizontalCollision));
            } else {
                LbNet.send(new PlayerMoveC2SPacket.OnGroundOnly(player.isOnGround(), player.horizontalCollision));
            }

            freezeTicks = 0;
            waitForUpdate = true;
            hitResult = null;
            needClick = false;
        }

        if (waitForUpdate) {
            event.cancel();
            freezeTicks++;
            if (freezeTicks > MAX_FREEZE_TICKS) {
                waitForUpdate = false;
                waitForPing = false;
                needClick = false;
            }
        }

        shouldSkip = false;
    }
}
