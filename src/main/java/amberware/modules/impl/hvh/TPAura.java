package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

public class TPAura extends ModuleStructure {
    private final SliderSettings range = new SliderSettings("Range", "How far away a target can be").range(4f, 60f).setValue(20f);
    private final SliderSettings minDistance = new SliderSettings("Min Distance", "Targets closer than this are left to your normal aura").range(0f, 6f).setValue(3f);
    private final SliderSettings step = new SliderSettings("Step", "Most blocks moved per position packet").range(1f, 10f).setValue(8f);
    private final SliderSettings cooldown = new SliderSettings("Cooldown", "Attack charge (0-1) needed before it teleports and hits").range(0f, 1f).setValue(0.9f);

    public TPAura() {
        super("TPAura", "Teleports to far-away enemies, hits them and teleports back", ModuleCategory.HVH);
        setSection("Kills");
        settings(range, minDistance, step, cooldown);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) return;
        if (mc.player.getAttackCooldownProgress(0.5f) < cooldown.getValue()) return;

        PlayerEntity target = HvhUtil.nearestEnemy(range.getValue());
        if (target == null) return;
        if (mc.player.distanceTo(target) < minDistance.getValue()) return;

        Vec3d home = mc.player.getEntityPos();
        Vec3d enemy = target.getEntityPos();
        Vec3d away = new Vec3d(home.x - enemy.x, 0, home.z - enemy.z);
        Vec3d spot = away.horizontalLength() < 1.0E-3 ? enemy : enemy.add(away.normalize());

        walk(home, spot);
        mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(target, mc.player.isSneaking()));
        mc.player.swingHand(Hand.MAIN_HAND);
        mc.player.resetTicksSinceLastAttack();
        walk(spot, home);
    }

    private void walk(Vec3d from, Vec3d to) {
        double dist = from.distanceTo(to);
        int steps = Math.max(1, (int) Math.ceil(dist / step.getValue()));
        for (int i = 1; i <= steps; i++) {
            Vec3d p = from.lerp(to, (double) i / steps);
            mc.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(p.x, p.y, p.z, true, false));
        }
    }
}
