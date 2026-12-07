package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public class TridentBoost extends ModuleStructure {
    private final SliderSettings multiplier = new SliderSettings("Multiplier",
            "How many times stronger the riptide launch is").range(1f, 5f).setValue(2f);
    private final BooleanSetting horizontalOnly = new BooleanSetting("Horizontal Only",
            "Only boosts sideways speed, keeps the vertical launch normal").setValue(false);

    private boolean wasRiptide;

    public TridentBoost() {
        super("TridentBoost", "Makes riptide trident launches stronger", ModuleCategory.HVH);
        setSection("Flight");
        settings(multiplier, horizontalOnly);
    }

    @Override
    public void activate() {
        wasRiptide = false;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;

        boolean riptide = player.isUsingRiptide();
        if (riptide && !wasRiptide) {
            Vec3d v = player.getVelocity();
            double m = multiplier.getValue();
            player.setVelocity(v.x * m, horizontalOnly.isValue() ? v.y : v.y * m, v.z * m);
        }
        wasRiptide = riptide;
    }
}
