package amberware.modules.impl.movement.fly.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbNet;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbGameTickEvent;
import amberware.mixin.lb.fly.LbFlyPlayerAccessor;
import amberware.modules.impl.movement.fly.FlyUtil;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec3d;

public class FlyCreative extends Mode {
    private final SliderSettings speed = setting(new SliderSettings("Creative Speed",
            "Creative flying speed.").range(0.1f, 5f).setValue(0.1f));

    private final SprintSpeed sprintSpeed = new SprintSpeed(this);

    private final SliderSettings maxVelocity = setting(new SliderSettings("Max Velocity",
            "Caps how fast you can move in total.").range(1f, 20f).setValue(4f));
    private final BooleanSetting bypassVanillaCheck = setting(new BooleanSetting("Creative Bypass Check",
            "Drops you a tiny bit every 2 seconds in midair so vanilla's fly kick doesn't trigger.").setValue(true));
    private final BooleanSetting forceFlight = setting(new BooleanSetting("Force Flight",
            "Keeps creative flying switched on.").setValue(true));

    public FlyCreative(ModeGroup group) {
        super(group, "Creative");
    }

    public static final class SprintSpeed extends ToggleGroup {
        final SliderSettings speed = setting(new SliderSettings("Creative Sprint Fly Speed",
                "Creative flying speed while sprinting.").range(0.1f, 5f).setValue(0.1f));

        SprintSpeed(FlyCreative mode) {
            super(mode.getModule(), mode, "Creative Sprint Speed", "Use another speed while holding sprint.", true);
        }
    }

    private boolean shouldFlyDown() {
        if (!bypassVanillaCheck.isValue()) return false;
        if (mc.player.age % 40 != 0) return false;

        return mc.world.getStatesInBox(mc.player.getBoundingBox().offset(0.0, -0.55, 0.0)).allMatch(state -> state.isAir());
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        mc.player.getAbilities().setFlySpeed(mc.options.sprintKey.isPressed() && sprintSpeed.enabled()
                ? sprintSpeed.speed.getValue() : speed.getValue());

        if (forceFlight.isValue()) mc.player.getAbilities().flying = true;

        Vec3d velocity = mc.player.getVelocity();
        float max = maxVelocity.getValue();
        if (velocity.lengthSquared() > max * max) {
            mc.player.setVelocity(velocity.normalize().multiply(max));
        }

        if (shouldFlyDown()) {
            LbNet.send(LbNet.MovePacketType.POSITION_AND_ON_GROUND.generate(mc.player.isOnGround()));
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (mc.player == null || mc.world == null) return;
        if (event.isSend() && event.getPacket() instanceof PlayerMoveC2SPacket packet && shouldFlyDown()) {
            FlyUtil.setY(packet, ((LbFlyPlayerAccessor) mc.player).amberware$flyGetLastYClient() - 0.04);
        }
    }

    @Override
    public void disable() {
        if (mc.player != null) mc.player.getAbilities().flying = false;
    }
}
