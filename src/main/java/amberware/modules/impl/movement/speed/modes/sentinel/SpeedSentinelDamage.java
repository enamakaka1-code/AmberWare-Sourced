package amberware.modules.impl.movement.speed.modes.sentinel;

import amberware.events.api.EventHandler;
import amberware.lb.LbModules;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.LbSequence;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.speed.SpeedUtil;
import amberware.modules.impl.movement.speed.modes.SpeedMode;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.MovementType;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

public class SpeedSentinelDamage extends SpeedMode {
    private final SliderSettings speed = setting(new SliderSettings(n("Sentinel Speed"), "Your speed while the damage boost lasts.")
            .range(0.1f, 5f).setValue(0.5f));
    private final SliderSettings reboostTicks = setting(new SliderSettings(n("Reboost Ticks"), "Ticks between self-damage boosts.")
            .range(10, 50).setValue(30));

    private boolean hasBeenHurt = false;
    private boolean adjusted = false;
    private long enabledTime = 0L;
    private int externalDamageAdjust = 0;
    private long lastDamage = 0L;

    public SpeedSentinelDamage(ModeGroup group) {
        super(group, "SentinelDamage");
    }

    @Override
    public void enable() {
        ModuleStructure pingSpoof = SpeedUtil.module("PingSpoof");
        if (pingSpoof != null && !pingSpoof.isState()) pingSpoof.setState(true);
        hasBeenHurt = false;
        adjusted = false;
        externalDamageAdjust = 0;
        enabledTime = System.currentTimeMillis();

        LbSequence.start(this, s -> {
            while (true) {
                if (LbMove.moving()) {
                    if (externalDamageAdjust != 0) s.waitTicks(externalDamageAdjust);
                    lastDamage = System.currentTimeMillis();
                    boost();
                    s.waitTicks(reboostTicks.getInt());
                }
                s.waitTicks(1);
            }
        });
    }

    @Override
    public void disable() {
        if (mc.player != null && turnedOff()) LbMove.stopXZVelocity();
    }

    @EventHandler
    public void onMove(LbPlayerMoveEvent event) {
        var player = mc.player;
        if (LbModules.isOn("Fly")) {
            speed().setState(false);
            return;
        }

        if (player.hurtTime > 0 && !hasBeenHurt) {
            hasBeenHurt = true;
            adjusted = true;
        } else if (player.hurtTime == 10) {
            externalDamageAdjust = (int) Math.ceil((System.currentTimeMillis() - lastDamage) / 50.0);
        }

        if (!hasBeenHurt && !adjusted) return;

        if (event.getType() == MovementType.SELF && LbMove.moving()) {
            var movement = event.getMovement();
            event.setMovement(LbMove.withStrafe(movement, speed.getValue(), 1.0));
        }
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (event.getDirectionalInput().isMoving() && hasBeenHurt) event.setJump(true);
    }

    private void boost() {
        var player = mc.player;
        externalDamageAdjust = 0;
        hasBeenHurt = false;
        enabledTime = System.currentTimeMillis();
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(player.getX(), player.getY(), player.getZ(), false, false));
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(player.getX(), player.getY() + 3.25, player.getZ(), false, false));
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(player.getX(), player.getY(), player.getZ(), false, false));
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(player.getX(), player.getY(), player.getZ(), true, false));
    }
}
