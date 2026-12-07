package amberware.modules.impl.movement.speed;

import amberware.events.api.EventHandler;
import amberware.lb.LbModule;
import amberware.lb.LbModules;
import amberware.lb.LbTargets;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.modules.impl.movement.speed.modes.SpeedCustom;
import amberware.modules.impl.movement.speed.modes.SpeedLegitHop;
import amberware.modules.impl.movement.speed.modes.SpeedPiercingAttack;
import amberware.modules.impl.movement.speed.modes.SpeedSafe;
import amberware.modules.impl.movement.speed.modes.SpeedSpeedYPort;
import amberware.modules.impl.movement.speed.modes.blocksmc.SpeedBlocksMC;
import amberware.modules.impl.movement.speed.modes.grim.SpeedGrimCollide;
import amberware.modules.impl.movement.speed.modes.hylex.SpeedHylexGround;
import amberware.modules.impl.movement.speed.modes.hylex.SpeedHylexLowHop;
import amberware.modules.impl.movement.speed.modes.intave.SpeedIntave14;
import amberware.modules.impl.movement.speed.modes.intave.SpeedIntave14Fast;
import amberware.modules.impl.movement.speed.modes.matrix.SpeedMatrix7;
import amberware.modules.impl.movement.speed.modes.ncp.SpeedNCP;
import amberware.modules.impl.movement.speed.modes.sentinel.SpeedSentinelDamage;
import amberware.modules.impl.movement.speed.modes.spartan.SpeedSpartanV4043;
import amberware.modules.impl.movement.speed.modes.spartan.SpeedSpartanV4043FastFall;
import amberware.modules.impl.movement.speed.modes.verus.SpeedVerusB3882;
import amberware.modules.impl.movement.speed.modes.vulcan.SpeedVulcan286;
import amberware.modules.impl.movement.speed.modes.vulcan.SpeedVulcan288;
import amberware.modules.impl.movement.speed.modes.vulcan.SpeedVulcanGround286;
import amberware.modules.impl.movement.speed.modes.watchdog.SpeedHypixelBHop;
import amberware.modules.impl.movement.speed.modes.watchdog.SpeedHypixelLowHop;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import net.minecraft.entity.LivingEntity;

public class Speed extends LbModule {
    private static final int PAUSE_COMBAT = 40;

    public final SpeedModeGroup modes;

    private final MultiSelectSetting notCondition = new MultiSelectSetting("Not", "Pauses speed in these situations.")
            .value("While Using Item", "During Scaffold", "While Sneaking", "While Fall Flying", "In Liquid")
            .selected("During Scaffold");

    private final BooleanSetting avoidEdgeBump = new BooleanSetting("Avoid Edge Bump", "Waits a moment before jumping so you don't bump into block edges.")
            .setValue(true);

    public final OnlyInCombat onlyInCombat;
    public final OnlyOnPotionEffect onlyOnPotionEffect;
    public final SpeedYawOffset yawOffset;

    private int duringCombat;

    public Speed() {
        super("Speed", "Makes you move faster with bunny hops and anti-cheat bypasses.", ModuleCategory.MOVEMENT);
        modes = new SpeedModeGroup(this, null, "", "Which speed method to use.", this::mainModesActive);
        initializeSpeeds(modes);
        settings(notCondition, avoidEdgeBump);
        onlyInCombat = new OnlyInCombat(this);
        onlyOnPotionEffect = new OnlyOnPotionEffect(this);
        yawOffset = new SpeedYawOffset(this);
    }

    static void initializeSpeeds(SpeedModeGroup group) {
        new SpeedSafe(group);
        new SpeedLegitHop(group);
        new SpeedCustom(group);
        new SpeedSpeedYPort(group);
        new SpeedPiercingAttack(group);

        new SpeedVerusB3882(group);

        new SpeedHypixelBHop(group);
        new SpeedHypixelLowHop(group);

        new SpeedSpartanV4043(group);
        new SpeedSpartanV4043FastFall(group);

        new SpeedSentinelDamage(group);

        new SpeedVulcan286(group);
        new SpeedVulcan288(group);
        new SpeedVulcanGround286(group);
        new SpeedGrimCollide(group);

        new SpeedNCP(group);

        new SpeedIntave14(group);
        new SpeedIntave14Fast(group);

        new SpeedHylexLowHop(group);
        new SpeedHylexGround(group);

        new SpeedBlocksMC(group);

        new SpeedMatrix7(group);
    }

    @Override
    public boolean running() {
        return super.running() && passesRequirements();
    }

    public boolean mainModesActive() {
        if (onlyInCombat != null && onlyInCombat.enabled() && isInCombat()) return false;
        if (onlyOnPotionEffect != null && onlyOnPotionEffect.enabled() && onlyOnPotionEffect.checkPotionEffects()) return false;
        return true;
    }

    private boolean passesRequirements() {
        if (mc.player == null) return false;
        if (notCondition.isSelected("While Using Item") && mc.player.isUsingItem()) return false;
        if (notCondition.isSelected("During Scaffold") && (LbModules.scaffoldRunning() || LbModules.isOn("Fly"))) return false;
        if (notCondition.isSelected("While Sneaking") && mc.player.isSneaking()) return false;
        if (notCondition.isSelected("While Fall Flying") && mc.player.isGliding()) return false;
        if (notCondition.isSelected("In Liquid") && (mc.player.isTouchingWater() || mc.player.isInLava())) return false;
        return true;
    }

    public boolean doOptimizationsPreventJump() {
        if (SpeedUtil.criticalsJumpRunning() && SpeedUtil.criticalsShouldWaitForJump(0.42f)) return true;
        return avoidEdgeBump.isValue() && SpeedAntiCornerBump.shouldDelayJump();
    }

    public boolean isInCombat() {
        return duringCombat > 0 || LbTargets.auraTarget() != null;
    }

    @EventHandler
    public void onCombatTick(LbGameTickEvent event) {
        if (duringCombat > 0) duringCombat--;
    }

    @EventHandler
    public void onCombatAttack(LbAttackEntityEvent event) {
        if (event.getEntity() instanceof LivingEntity && LbTargets.shouldBeAttacked(event.getEntity())) {
            duringCombat = PAUSE_COMBAT;
        }
    }
}
