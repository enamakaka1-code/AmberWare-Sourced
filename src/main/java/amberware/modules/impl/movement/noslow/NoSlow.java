package amberware.modules.impl.movement.noslow;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.lb.LbModule;
import amberware.lb.LbRuntime;
import amberware.lb.event.LbPlayerTickEvent;
import amberware.lb.event.LbPlayerUseMultiplierEvent;
import amberware.modules.impl.movement.noslow.modes.blocking.NoSlowBlock;
import amberware.modules.impl.movement.noslow.modes.bow.NoSlowBow;
import amberware.modules.impl.movement.noslow.modes.bundle.NoSlowBundle;
import amberware.modules.impl.movement.noslow.modes.consume.NoSlowConsume;
import amberware.modules.impl.movement.noslow.modes.fluid.NoSlowFluid;
import amberware.modules.impl.movement.noslow.modes.honey.NoSlowHoney;
import amberware.modules.impl.movement.noslow.modes.powdersnow.NoSlowPowderSnow;
import amberware.modules.impl.movement.noslow.modes.slime.NoSlowSlime;
import amberware.modules.impl.movement.noslow.modes.slowness.NoSlowSlowness;
import amberware.modules.impl.movement.noslow.modes.sneaking.NoSlowSneaking;
import amberware.modules.impl.movement.noslow.modes.soulsand.NoSlowSoulsand;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.Setting;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec2f;

import java.util.function.Supplier;

public class NoSlow extends LbModule {
    private static NoSlow instance;

    private final BooleanSetting safe = new BooleanSetting("Safe",
            "Removes no slowdown at all (the module does nothing). Grim simulates every vanilla slowdown (eating, "
                    + "blocking, bows, sneaking, soul sand, honey, slime, powder snow, fluids, Slowness), so removing "
                    + "any of them gets you set back or kicked. Turn off to use the groups below.").setValue(true);

    public final NoSlowBlock block;
    public final NoSlowConsume consume;
    public final NoSlowBow bow;
    public final NoSlowBundle bundle;
    public final NoSlowSneaking sneaking;
    public final NoSlowSoulsand soulsand;
    public final NoSlowSlime slime;
    public final NoSlowHoney honey;
    public final NoSlowPowderSnow powderSnow;
    public final NoSlowFluid fluid;
    public final NoSlowSlowness slowness;

    public NoSlow() {
        super("NoSlow", "Cancels slowness effects caused by blocks and using items (Safe: cancels nothing, Grim simulates them all).",
                ModuleCategory.MOVEMENT);
        instance = this;
        settings(safe);
        NoSlowInteractionTracker.init();

        block = new NoSlowBlock(this);
        consume = new NoSlowConsume(this);
        bow = new NoSlowBow(this);
        bundle = new NoSlowBundle(this);
        sneaking = new NoSlowSneaking(this);
        soulsand = new NoSlowSoulsand(this);
        slime = new NoSlowSlime(this);
        honey = new NoSlowHoney(this);
        powderSnow = new NoSlowPowderSnow(this);
        fluid = new NoSlowFluid(this);
        slowness = new NoSlowSlowness(this);

        for (Setting setting : settings()) {
            if (setting == safe) continue;
            Supplier<Boolean> visible = setting.getVisible();
            setting.setVisible(() -> !safe.isValue() && (visible == null || visible.get()));
        }
    }

    public static NoSlow getInstance() {
        return instance;
    }

    @Override
    public boolean running() {
        return super.running() && !safe.isValue();
    }

    public static boolean isRunning() {
        return instance != null && instance.running();
    }

    @EventHandler(Priority.HIGHEST)
    public void onPlayerTick(LbPlayerTickEvent event) {
        if (running()) LbRuntime.sync(this);
    }

    @EventHandler
    public void onUseMultiplier(LbPlayerUseMultiplierEvent event) {
        if (!running()) return;
        Vec2f mul = multiplier(event.getForward(), event.getSideways());

        event.setForward(mul.x);
        event.setSideways(mul.y);
    }

    private Vec2f multiplier(float forward, float sideways) {
        ClientPlayerEntity player = mc.player;
        ItemStack itemStack = player.getActiveItem();
        if (NoSlowUtil.isBlockingServerside(player)) {
            return block.getMultiplier(forward, sideways);
        }

        return switch (itemStack.getUseAction()) {
            case NONE -> new Vec2f(forward, sideways);
            case EAT, DRINK -> consume.getMultiplier(forward, sideways);
            case BLOCK, SPYGLASS, TOOT_HORN, BRUSH -> block.getMultiplier(forward, sideways);
            case BOW, TRIDENT, CROSSBOW -> bow.getMultiplier(forward, sideways);
            case BUNDLE -> bundle.getMultiplier(forward, sideways);
            case SPEAR -> new Vec2f(1f, 1f);
        };
    }
}
