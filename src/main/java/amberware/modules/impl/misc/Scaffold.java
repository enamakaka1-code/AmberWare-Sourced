package amberware.modules.impl.misc;

import lombok.Getter;
import net.minecraft.item.BlockItem;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;

@Getter
public class Scaffold extends ModuleStructure {
    private final SelectSetting mode = new SelectSetting("Scaffold Mode", "Scaffold placement mode").value("Normal", "Expand", "GodBridge").selected("Normal");
    private final BooleanSetting safeWalk = new BooleanSetting("Safe Walk", "Prevent stepping off edges").setValue(true);
    private final BooleanSetting sprint = new BooleanSetting("Allow Sprinting", "Allow sprinting while scaffolding").setValue(false);
    private final SliderSettings delay = new SliderSettings("Place Delay (ms)", "Delay between placements").range(0.0f, 300.0f).setValue(0.0f);

    private long lastPlaceTime = 0;

    public Scaffold() {
        super("Scaffold", "Automatically places blocks under player feet", ModuleCategory.MISC);
        settings(mode, safeWalk, sprint, delay);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) return;
        if (!sprint.isValue()) mc.player.setSprinting(false);

        BlockPos under = mc.player.getBlockPos().down();
        if (mc.world.getBlockState(under).isAir()) {
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getStack(i).getItem() instanceof BlockItem) {
                    mc.player.getInventory().setSelectedSlot(i);
                    break;
                }
            }

            long now = System.currentTimeMillis();
            if (now - lastPlaceTime >= delay.getValue()) {
                lastPlaceTime = now;
                BlockHitResult hit = new BlockHitResult(new Vec3d(under.getX() + 0.5, under.getY() + 0.5, under.getZ() + 0.5), Direction.UP, under, false);
                if (mc.interactionManager != null) {
                    mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
                    mc.player.swingHand(Hand.MAIN_HAND);
                }
            }
        }
    }
}
