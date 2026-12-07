package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.TickEvent;
import amberware.lb.LbMove;
import amberware.lb.event.LbPlayerJumpEvent;
import amberware.lb.event.LbSprintEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.client.network.ClientPlayerEntity;

public class Omnisprint extends ModuleStructure {
    private static Omnisprint instance;

    private final BooleanSetting jumpDirection = new BooleanSetting("Jump Direction",
            "Sends the sprint-jump boost the way you are walking instead of where you look").setValue(true);
    private final BooleanSetting whileUsing = new BooleanSetting("While Using",
            "Keeps sprinting while you eat, block or draw a bow").setValue(false);

    public Omnisprint() {
        super("Omnisprint", "Sprints in every direction, even sideways and backwards", ModuleCategory.HVH);
        setSection("Movement");
        settings(jumpDirection, whileUsing);
        instance = this;
    }

    public static boolean active() {
        Omnisprint module = instance;
        return module != null && module.isState() && mc.player != null && module.canSprint(mc.player);
    }

    private boolean canSprint(ClientPlayerEntity player) {
        if (player.isSneaking() || player.hasVehicle()) return false;
        if (!whileUsing.isValue() && player.isUsingItem()) return false;
        return player.getHungerManager().canSprint() || player.getAbilities().allowFlying;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null) return;
        if (LbMove.moving() && canSprint(player)) player.setSprinting(true);
    }

    @EventHandler(Priority.LOWEST)
    public void onSprint(LbSprintEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || !event.getDirectionalInput().isMoving() || !canSprint(player)) return;
        event.setSprint(true);
    }

    @EventHandler(Priority.LOWEST)
    public void onJump(LbPlayerJumpEvent event) {
        if (mc.player == null || !jumpDirection.isValue() || !LbMove.moving()) return;
        event.setYaw(LbMove.movementDirection());
    }
}
