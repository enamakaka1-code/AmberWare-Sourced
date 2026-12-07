package amberware.modules.impl.combat;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbModule;
import amberware.lb.LbModules;
import amberware.lb.LbTargets;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbPlayerTickEvent;
import amberware.mixin.lb.criticals.LbCritLivingEntityAccessor;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.player.PlayerSimulation;
import amberware.util.render.Render3D;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

public class TickBase extends LbModule {
    private final SelectSetting mode = new SelectSetting("Mode",
            "Safe doesn't run (any tick skipping fails Grim's timer check and gets you kicked). Past freezes you first and then catches up, Future runs the ticks right away and freezes after")
            .value("Safe", "Past", "Future").selected("Safe");
    private final SelectSetting call = new SelectSetting("Call",
            "Game runs whole game ticks, Player only runs your player's tick")
            .value("Game", "Player").selected("Game");

    private final SliderSettings minRange = new SliderSettings("Min Range", "Closest distance to the enemy to tick into")
            .range(0f, 8f).setValue(2.5f);
    private final SliderSettings maxRange = new SliderSettings("Max Range", "Only tickbases while an enemy is within this distance")
            .range(0f, 8f).setValue(4f);

    private final SliderSettings balanceRecoveryIncrement = new SliderSettings("Balance Recover Increment",
            "How much tick balance is gained back each tick").range(0f, 2f).setValue(1f);
    private final SliderSettings balanceMaxValue = new SliderSettings("Balance Max Value",
            "The most tick balance that can be saved up").range(0, 200).setValue(20);
    private final SliderSettings maxTicksAtATime = new SliderSettings("Max Ticks At A Time",
            "The most ticks skipped in one go").range(1, 20).setValue(4);
    private final BooleanSetting pauseOnFlag = new BooleanSetting("Pause On Flag",
            "Empties the tick balance when the server teleports you back").setValue(true);
    private final SliderSettings pause = new SliderSettings("Pause", "Extra ticks to freeze after skipping")
            .range(0, 20).setValue(0);
    private final SliderSettings cooldown = new SliderSettings("Cooldown", "Ticks to wait before the next tickbase")
            .range(0, 100).setValue(0);
    private final BooleanSetting forceGround = new BooleanSetting("Force Ground",
            "Only ticks into positions where you are on the ground").setValue(false);
    private final ColorSetting lineColor = new ColorSetting("Line", "Color of the predicted path line (transparent hides it)")
            .value(0xFFFFFFFF);

    private final BooleanSetting requiresKillAura = new BooleanSetting("Requires Aura",
            "Only tickbases when Aura is about to attack").setValue(true);

    private int ticksToSkip = 0;

    private volatile float tickBalance = 0f;
    private boolean reachedTheLimit = false;

    private final List<TickData> tickBuffer = new ArrayList<>();

    private int sequenceWait = 0;
    private Runnable sequenceNext = null;
    private boolean inTickCall = false;

    public TickBase() {
        super("TickBase", "Runs ticks ahead of time to reach enemies first", ModuleCategory.COMBAT);
        settings(mode, call, minRange, maxRange, balanceRecoveryIncrement, balanceMaxValue, maxTicksAtATime,
                pauseOnFlag, pause, cooldown, forceGround, lineColor, requiresKillAura);
    }

    @Override
    public void onDisabled() {
        ticksToSkip = 0;
        tickBalance = 0f;
        reachedTheLimit = false;
        tickBuffer.clear();
        sequenceWait = 0;
        sequenceNext = null;
    }

    private boolean blocked() {
        return mc.player.hasVehicle() || LbModules.isOn("Blink");
    }

    private boolean safe() {
        return mode.isSelected("Safe");
    }

    private void refuse() {
        chat("Safe mode doesn't run: skipping or catching up ticks always fails Grim's timer check and gets you kicked. "
                + "Turned off. Pick Past or Future in its settings to use it anyway (kick risk).");
        ticksToSkip = 0;
        tickBuffer.clear();
        sequenceNext = null;
        setState(false);
    }

    @EventHandler
    public void onPlayerTick(LbPlayerTickEvent event) {
        if (!running() || safe() || blocked()) {
            return;
        }

        if (ticksToSkip-- > 0) {
            event.cancel();
        }
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        if (!running() || inTickCall) {
            return;
        }
        if (safe()) {
            refuse();
            return;
        }

        if (sequenceNext != null) {
            if (--sequenceWait > 0) {
                return;
            }
            Runnable next = sequenceNext;
            sequenceNext = null;
            next.run();
            if (sequenceNext != null || !running()) {
                return;
            }
        }

        tickHandler();
    }

    private void tickHandler() {
        if (blocked() || tickBuffer.isEmpty()) {
            return;
        }

        LivingEntity nearbyEnemy = LbTargets.findEnemy(maxRange.getValue());
        if (nearbyEnemy == null) {
            return;
        }
        Vec3d enemyPos = nearbyEnemy.getEntityPos();
        double currentDistance = mc.player.getEntityPos().squaredDistanceTo(enemyPos);
        double minSq = minRange.getValue() * minRange.getValue();
        double maxSq = maxRange.getValue() * maxRange.getValue();

        List<Integer> possibleTicks = new ArrayList<>();
        for (int i = 0; i < tickBuffer.size(); i++) {
            TickData tick = tickBuffer.get(i);
            double distSq = tick.position().squaredDistanceTo(enemyPos);
            if (distSq < currentDistance && distSq >= minSq && distSq <= maxSq
                    && (!forceGround.isValue() || tick.onGround())) {
                possibleTicks.add(i);
            }
        }

        Integer criticalTick = null;
        for (int index : possibleTicks) {
            if (tickBuffer.get(index).fallDistance() > 0.0f) {
                criticalTick = index;
                break;
            }
        }

        Integer best = criticalTick != null ? criticalTick : (possibleTicks.isEmpty() ? null : possibleTicks.get(0));
        if (best == null) {
            return;
        }
        int bestTick = best;

        if (bestTick == 0) {
            return;
        }

        if (breakRequirement(bestTick)) {
            return;
        }

        if (mode.isSelected("Past")) {
            ticksToSkip = bestTick + pause.getInt();
            waitThen(ticksToSkip, () -> {
                for (int i = 0; i < bestTick; i++) {
                    if (!callTick()) break;
                    tickBalance -= 1;
                }

                ticksToSkip = 0;
                waitThen(cooldown.getInt(), null);
            });
        } else {
            int totalSkipped = 0;

            for (int i = 0; i < bestTick; i++) {
                if (!callTick()) break;
                tickBalance -= 1;
                totalSkipped++;

                if (breakRequirement(bestTick)) {
                    break;
                }
            }

            ticksToSkip = totalSkipped + pause.getInt();
            waitThen(ticksToSkip, () -> {
                ticksToSkip = 0;
                waitThen(cooldown.getInt(), null);
            });
        }
    }

    private void waitThen(int ticks, Runnable next) {
        if (ticks <= 0) {
            if (next != null) next.run();
            return;
        }
        sequenceWait = ticks;
        sequenceNext = next != null ? next : () -> {
        };
    }

    private boolean callTick() {
        if (mc.player == null || mc.world == null) {
            return false;
        }
        inTickCall = true;
        try {
            if (call.isSelected("Player")) {
                mc.player.tick();
            } else {
                mc.tick();
            }
        } finally {
            inTickCall = false;
        }
        return mc.player != null;
    }

    private boolean breakRequirement(int bestTick) {
        return requiresKillAura.isValue() && !(LbTargets.auraRunning() && auraWillAttackAt(bestTick));
    }

    private boolean auraWillAttackAt(int ticks) {
        ClientPlayerEntity player = mc.player;
        if (player == null || LbTargets.auraTarget() == null) {
            return false;
        }
        float perTick = player.getAttackCooldownProgressPerTick();
        int since = ((LbCritLivingEntityAccessor) player).amberware$critTicksSinceLastAttack();
        return (since + ticks + 0.5f) / perTick >= 0.9f;
    }

    @EventHandler
    public void onMovementInput(LbMovementInputEvent event) {
        if (!running() || safe() || blocked()) {
            return;
        }

        tickBuffer.clear();

        if (tickBalance <= 0) {
            reachedTheLimit = true;
        }
        if (tickBalance * 2 > balanceMaxValue.getValue()) {
            reachedTheLimit = false;
        }
        if (tickBalance <= balanceMaxValue.getValue()) {
            tickBalance += balanceRecoveryIncrement.getValue();
        }

        if (reachedTheLimit) {
            return;
        }

        int count = Math.min((int) tickBalance, maxTicksAtATime.getInt());
        if (count <= 0) {
            return;
        }

        DirectionalInput input = event.getDirectionalInput();
        PlayerInput playerInput = new PlayerInput(input.forwards(), input.backwards(), input.left(), input.right(),
                event.isJump(), event.isSneak(), mc.player.isSprinting());
        PlayerSimulation simulatedPlayer = PlayerSimulation.fromClientPlayer(
                PlayerSimulation.SimulatedPlayerInput.fromClientPlayer(playerInput));

        for (int i = 0; i < count; i++) {
            if (i > 0) {
                simulatedPlayer.tick();
            }
            tickBuffer.add(new TickData(simulatedPlayer.pos, simulatedPlayer.fallDistance, simulatedPlayer.velocity,
                    simulatedPlayer.onGround));
        }
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent event) {
        if (!running() || safe()) {
            return;
        }

        int color = lineColor.getColor();
        if ((color >>> 24) == 0 || tickBuffer.size() < 2) {
            return;
        }

        for (int i = 1; i < tickBuffer.size(); i++) {
            Render3D.drawLine(tickBuffer.get(i - 1).position(), tickBuffer.get(i).position(), color, 1.5f, false);
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() && event.getPacket() instanceof PlayerPositionLookS2CPacket && pauseOnFlag.isValue() && running()) {
            tickBalance = 0f;
        }
    }

    private record TickData(Vec3d position, double fallDistance, Vec3d velocity, boolean onGround) {
    }
}
