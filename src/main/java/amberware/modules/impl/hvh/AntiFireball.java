package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.AbstractFireballEntity;
import net.minecraft.entity.projectile.FireballEntity;
import net.minecraft.entity.projectile.SmallFireballEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

public class AntiFireball extends ModuleStructure {
    private final SliderSettings range = new SliderSettings("Range", "How close a fireball must be before it's hit").range(2f, 6f).setValue(4.5f);
    private final SliderSettings delay = new SliderSettings("Delay", "Ticks to wait between two hits").range(0, 10).setValue(2f);
    private final BooleanSetting small = new BooleanSetting("Small Fireballs", "Also hits blaze and dispenser fireballs (older servers ignore this)").setValue(false);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards the fireball before hitting it").setValue(true);

    private int cooldown;

    public AntiFireball() {
        super("AntiFireball", "Hits incoming fireballs back before they reach you", ModuleCategory.HVH);
        setSection("Melee");
        settings(range, delay, small, rotate);
    }

    @Override
    public void activate() {
        cooldown = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        Vec3d eyes = mc.player.getEyePos();
        double r = range.getValue();
        AbstractFireballEntity target = null;
        double bestDist = r * r;
        for (AbstractFireballEntity fireball : mc.world.getEntitiesByClass(AbstractFireballEntity.class,
                mc.player.getBoundingBox().expand(r + 1.0), Entity::isAlive)) {
            if (!(fireball instanceof FireballEntity) && !(small.isValue() && fireball instanceof SmallFireballEntity)) continue;
            if (fireball.getOwner() == mc.player) continue;

            Vec3d center = fireball.getBoundingBox().getCenter();
            double dist = eyes.squaredDistanceTo(center);
            if (dist > bestDist || !comingAtMe(fireball, center, eyes)) continue;
            bestDist = dist;
            target = fireball;
        }
        if (target == null) return;

        if (rotate.isValue()) HvhUtil.lookAt(target.getBoundingBox().getCenter());
        mc.interactionManager.attackEntity(mc.player, target);
        mc.player.swingHand(Hand.MAIN_HAND);
        cooldown = delay.getInt();
    }

    private static boolean comingAtMe(Entity fireball, Vec3d center, Vec3d eyes) {
        Vec3d motion = fireball.getVelocity();
        if (motion.lengthSquared() < 1.0E-6) {
            motion = fireball.getEntityPos().subtract(fireball.lastX, fireball.lastY, fireball.lastZ);
        }
        if (motion.lengthSquared() < 1.0E-6) return false;
        return motion.dotProduct(eyes.subtract(center)) > 0;
    }
}
