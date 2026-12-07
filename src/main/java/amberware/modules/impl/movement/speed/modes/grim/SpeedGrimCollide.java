package amberware.modules.impl.movement.speed.modes.grim;

import amberware.events.api.EventHandler;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbPlayerTickEvent;
import amberware.modules.impl.movement.speed.modes.SpeedMode;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec2f;

public class SpeedGrimCollide extends SpeedMode {
    private final SliderSettings speed = setting(new SliderSettings(n("Boost Speed"), "Boost per entity you touch (blocks per tick).")
            .range(0.01f, 0.08f).setValue(0.08f));
    private final SliderSettings shrinkBox = setting(new SliderSettings(n("Shrink Box"), "How far around you entities count as touching.")
            .range(0.1f, 2f).setValue(0.5f));

    public SpeedGrimCollide(ModeGroup group) {
        super(group, "GrimCollide");
    }

    @EventHandler
    public void onPlayerTick(LbPlayerTickEvent event) {
        var player = mc.player;
        if (player.input.getMovementInput().equals(Vec2f.ZERO)) return;

        Box box = player.getBoundingBox().expand(shrinkBox.getValue());
        long collisions = mc.world.getOtherEntities(player, box, entity -> entity instanceof LivingEntity && !(entity instanceof ArmorStandEntity))
                .stream().map(Entity::getBoundingBox).filter(box::intersects).count();

        double yaw = Math.toRadians(player.getYaw());
        double boost = speed.getValue() * collisions;
        player.addVelocity(-Math.sin(yaw) * boost, 0.0, Math.cos(yaw) * boost);
    }
}
