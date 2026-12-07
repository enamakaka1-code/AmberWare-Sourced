package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.PlayerInput;

import java.util.concurrent.ThreadLocalRandom;

public class Confuse extends ModuleStructure {
    private final SliderSettings range = new SliderSettings("Range", "How close an enemy has to be before it starts").range(2f, 10f).setValue(5f);
    private final SliderSettings interval = new SliderSettings("Interval", "Ticks between picking a new random direction").range(1, 20).setValue(5f);
    private final SliderSettings hopChance = new SliderSettings("Hop Chance", "Chance in percent to hop each time the direction changes").range(0, 100).setValue(30f);
    private final BooleanSetting randomForward = new BooleanSetting("Random Forward", "Also randomly walks forward or back instead of only strafing").setValue(false);
    private final BooleanSetting onlyOnGround = new BooleanSetting("Only On Ground", "Only changes direction while you are on the ground").setValue(false);

    private int ticks;
    private int strafe;
    private int forward;
    private boolean hop;
    private boolean active;

    public Confuse() {
        super("Confuse", "Strafes and hops randomly near enemies to be harder to hit", ModuleCategory.HVH);
        setSection("Movement");
        settings(range, interval, hopChance, randomForward, onlyOnGround);
    }

    @Override
    public void activate() {
        ticks = 0;
        strafe = 0;
        forward = 0;
        hop = false;
        active = false;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) return;

        PlayerEntity enemy = HvhUtil.nearestEnemy(range.getValue());
        active = enemy != null && !player.hasVehicle() && !player.getAbilities().flying;
        if (!active) {
            ticks = 0;
            return;
        }
        if (ticks > 0) {
            ticks--;
            return;
        }
        if (onlyOnGround.isValue() && !player.isOnGround()) return;

        ThreadLocalRandom random = ThreadLocalRandom.current();
        int next = random.nextInt(3) - 1;
        if (next == strafe) next = strafe == 0 ? (random.nextBoolean() ? 1 : -1) : -strafe;
        strafe = next;
        forward = randomForward.isValue() ? random.nextInt(3) - 1 : 0;
        hop = random.nextInt(100) < hopChance.getInt();
        ticks = interval.getInt();
    }

    @EventHandler
    public void onInput(InputEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || !active) return;

        PlayerInput input = event.getInput();
        boolean forwardKey = input.forward();
        boolean backKey = input.backward();
        if (randomForward.isValue()) {
            forwardKey = forward > 0;
            backKey = forward < 0;
        }
        event.setDirectionalLow(forwardKey, backKey, strafe > 0, strafe < 0);

        if (hop && player.isOnGround()) {
            event.setJumping(true);
            hop = false;
        }
    }
}
