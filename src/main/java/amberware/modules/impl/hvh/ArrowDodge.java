package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public class ArrowDodge extends ModuleStructure {
    private static final double DRAG = 0.99;
    private static final double GRAVITY = 0.05;

    private final SliderSettings ticks = new SliderSettings("Ticks", "How many ticks ahead it predicts each projectile").range(1, 20).setValue(8f);
    private final SliderSettings strength = new SliderSettings("Strength", "How hard it pushes you sideways").range(0.1f, 2f).setValue(0.6f);
    private final BooleanSetting tridents = new BooleanSetting("Tridents", "Also dodges thrown tridents").setValue(true);

    public ArrowDodge() {
        super("ArrowDodge", "Steps out of the way of incoming arrows", ModuleCategory.HVH);
        setSection("Defence");
        settings(ticks, strength, tridents);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;

        Box hitbox = mc.player.getBoundingBox().expand(0.3);
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof PersistentProjectileEntity projectile)) continue;
            if (!projectile.isAlive() || projectile.isInGround()) continue;
            if (projectile instanceof TridentEntity && !tridents.isValue()) continue;
            if (projectile.getOwner() == mc.player) continue;

            Vec3d velocity = projectile.getVelocity();
            if (velocity.horizontalLengthSquared() < 1.0E-4) continue;
            if (!willHit(projectile.getEntityPos(), velocity, hitbox)) continue;

            dodge(projectile.getEntityPos(), velocity);
            return;
        }
    }

    private boolean willHit(Vec3d pos, Vec3d velocity, Box hitbox) {
        for (int i = 0; i < ticks.getInt(); i++) {
            Vec3d next = pos.add(velocity);
            if (hitbox.contains(pos) || hitbox.raycast(pos, next).isPresent()) return true;
            pos = next;
            velocity = velocity.multiply(DRAG).add(0, -GRAVITY, 0);
        }
        return false;
    }

    private void dodge(Vec3d projectilePos, Vec3d velocity) {
        Vec3d dir = new Vec3d(velocity.x, 0, velocity.z).normalize();
        Vec3d side = new Vec3d(-dir.z, 0, dir.x);
        Vec3d offset = mc.player.getEntityPos().subtract(projectilePos);
        if (offset.dotProduct(side) < 0) side = side.multiply(-1);

        double push = strength.getValue();
        mc.player.setVelocity(side.x * push, mc.player.getVelocity().y, side.z * push);
    }
}
