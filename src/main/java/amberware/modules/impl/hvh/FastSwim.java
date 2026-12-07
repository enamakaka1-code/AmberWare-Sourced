package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.MoveEvent;
import amberware.lb.LbMove;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class FastSwim extends ModuleStructure {
    private final SliderSettings multiplier = new SliderSettings("Multiplier",
            "How much faster you move sideways in liquids").range(1f, 5f).setValue(1.8f);
    private final BooleanSetting lava = new BooleanSetting("Lava", "Also speeds you up in lava").setValue(true);

    public FastSwim() {
        super("FastSwim", "Moves faster in water and lava", ModuleCategory.HVH);
        setSection("Movement");
        settings(multiplier, lava);
    }

    @EventHandler
    public void onMove(MoveEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || player.getAbilities().flying || player.hasVehicle() || !LbMove.moving()) return;
        boolean inLiquid = player.isTouchingWater() || (lava.isValue() && player.isInLava());
        if (!inLiquid) return;

        double m = multiplier.getValue();
        Vec3d movement = event.getMovement();
        event.setMovement(new Vec3d(movement.x * m, movement.y, movement.z * m));
    }
}
