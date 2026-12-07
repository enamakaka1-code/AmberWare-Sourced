package amberware.modules.impl.movement.fly.modes.sentinel;

import amberware.events.api.EventHandler;
import amberware.lb.LbChat;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbPlayerMoveEvent;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec3d;

public class FlySentinel20thApr extends Mode {
    private final SliderSettings horizontalSpeed = setting(new SliderSettings("Apr Horizontal Speed",
            "Horizontal speed after the damage boost.").range(0.1f, 10f).setValue(3.5f));
    private final BooleanSetting constantSpeed = setting(new BooleanSetting("Constant Speed",
            "Keeps the boost speed the whole time.").setValue(false));
    private final SliderSettings verticalSpeed = setting(new SliderSettings("Apr Vertical Speed",
            "Up/down speed while flying.").range(0.1f, 1f).setValue(0.7f));
    private final SliderSettings reboostTicks = setting(new SliderSettings("Reboost Ticks",
            "Ticks between damage boosts.").range(10, 50).setValue(30));
    private final BooleanSetting boostOnce = setting(new BooleanSetting("Boost Once",
            "Turns Fly off after the first boost.").setValue(false));
    private final BooleanSetting nostalgia = setting(new BooleanSetting("Apr Nostalgia",
            "Teleports you up a bit when the boost starts.").setValue(false));

    private boolean hasBeenHurt = false;
    private boolean hasBeenTeleported = false;

    private LbSequence loop;

    public FlySentinel20thApr(ModeGroup group) {
        super(group, "Sentinel20thApr");
    }

    @Override
    public void enable() {
        FlyUtil.setModuleState("PingSpoof", true);
        FlyUtil.setModuleState("Speed", false);

        hasBeenHurt = false;
        hasBeenTeleported = false;
        loop = null;

        getModule().chat("Fly only works through damage abuse. Wait a few seconds until you're ready to fly on a round start!");
    }

    @Override
    public void disable() {
        if (mc.player != null) LbMove.stopXZVelocity();
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (loop == null || loop.isDone()) loop = LbSequence.start(this, this::tick);
    }

    private void tick(LbSequence s) {
        boost();
        s.waitTicks(reboostTicks.getInt());

        if (boostOnce.isValue()) {
            ((Fly) module).disableFly();
            LbMove.stopXZVelocity();
        }
    }

    @EventHandler
    public void onPlayerMove(LbPlayerMoveEvent event) {
        if (mc.player.hurtTime > 0 && !hasBeenHurt) {
            hasBeenHurt = true;
            mc.player.setVelocity(LbMove.withStrafe(mc.player.getVelocity(), horizontalSpeed.getValue()));
            LbChat.notify("Fly", "You have been hurt, boosting..");

            if (!hasBeenTeleported && nostalgia.isValue()) {
                hasBeenTeleported = true;
                mc.player.setPosition(mc.player.getX(), mc.player.getY() + 0.42, mc.player.getZ());
            }
        }

        if (!hasBeenHurt) {
            return;
        }

        double y;
        if (mc.options.jumpKey.isPressed()) {
            y = verticalSpeed.getValue();
        } else if (mc.options.sneakKey.isPressed()) {
            y = -verticalSpeed.getValue();
        } else {
            y = 0.0;
        }
        Vec3d movement = event.getMovement();
        event.setMovement(new Vec3d(movement.x, y, movement.z));

        if (constantSpeed.isValue()) {
            event.setMovement(LbMove.withStrafe(event.getMovement(), horizontalSpeed.getValue()));
        }
    }

    private void boost() {
        hasBeenHurt = false;
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        boolean collision = mc.player.horizontalCollision;
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, false, collision));
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y + 3.25, z, false, collision));
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, false, collision));
        LbNet.send(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, true, collision));
    }
}
