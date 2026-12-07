package amberware.modules.impl.movement.safewalk;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.lb.DirectionalInput;
import amberware.lb.LbModule;
import amberware.lb.LbMove;
import amberware.lb.LbNode;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.NoneMode;
import amberware.lb.event.LbMovementInputEvent;
import amberware.modules.impl.movement.safewalk.event.LbPlayerSafeWalkEvent;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

public class SafeWalk extends LbModule {
    private final SafeWalkSneak sneakAtEdges = new SafeWalkSneak(this);
    private final ModesGate modesGate = new ModesGate(this, sneakAtEdges);

    public final ModeGroup modes = new ModeGroup(this, modesGate, "Mode",
            "Safe stops you at edges like sneaking, OnEdge changes your input near edges (only while the Safe switch is off)", "Safe");
    private final NoneMode none = new NoneMode(modes);
    private final Safe safe = new Safe(modes);
    private final OnEdge onEdge = new OnEdge(modes);

    public SafeWalk() {
        super("SafeWalk", "Stops you from walking off block edges (Safe: by pressing sneak at the edge)", ModuleCategory.MOVEMENT);
    }

    private static final class ModesGate extends LbNode {
        private final SafeWalkSneak sneakAtEdges;

        ModesGate(LbModule module, SafeWalkSneak sneakAtEdges) {
            super(module, null);
            this.sneakAtEdges = sneakAtEdges;
        }

        @Override
        protected boolean selected() {
            return !sneakAtEdges.enabled();
        }
    }

    public static class Safe extends Mode {
        public Safe(ModeGroup group) {
            super(group, "Safe");
        }

        @EventHandler
        public void onSafeWalk(LbPlayerSafeWalkEvent event) {
            event.setSafeWalk(true);
        }
    }

    public static class OnEdge extends Mode {
        private final SliderSettings minDistance = setting(new SliderSettings("Min Distance", "Shortest distance to an edge that counts as being on it")
                .range(0.05f, 0.5f).setValue(0.1f));
        private final SliderSettings maxDistance = setting(new SliderSettings("Max Distance", "Longest distance to an edge that counts as being on it")
                .range(0.05f, 0.5f).setValue(0.15f));

        private final SliderSettings minKeep = setting(new SliderSettings("Min Keep", "Fewest ticks the input stays changed after reaching an edge")
                .range(1, 20).setValue(1));
        private final SliderSettings maxKeep = setting(new SliderSettings("Max Keep", "Most ticks the input stays changed after reaching an edge")
                .range(1, 20).setValue(2));

        private final SelectSetting mode = setting(new SelectSetting("Edge Mode", "Stop halts you, Invert walks you back, Center walks you to the last safe block")
                .value("Stop", "Invert", "Center").selected("Stop"));

        private final SliderSettings minSneak = setting(new SliderSettings("Min Sneak", "Fewest ticks to sneak at an edge")
                .range(0, 20).setValue(0));
        private final SliderSettings maxSneak = setting(new SliderSettings("Max Sneak", "Most ticks to sneak at an edge")
                .range(0, 20).setValue(0));

        private final BooleanSetting jump = setting(new BooleanSetting("Jump", "Jumps while the input is changed at an edge")
                .setValue(false));

        private Vec3d center;
        private int overwriteTicks;
        private int sneakTicks;
        private float edgeDistance = Float.NaN;

        public OnEdge(ModeGroup group) {
            super(group, "OnEdge");
        }

        private float edgeDistance() {
            if (Float.isNaN(edgeDistance)) refreshEdgeDistance();
            return edgeDistance;
        }

        private void refreshEdgeDistance() {
            float min = Math.min(minDistance.getValue(), maxDistance.getValue());
            float max = Math.max(minDistance.getValue(), maxDistance.getValue());
            edgeDistance = max > min ? min + ThreadLocalRandom.current().nextFloat() * (max - min) : min;
        }

        private static int random(SliderSettings minSetting, SliderSettings maxSetting) {
            int min = Math.min(minSetting.getInt(), maxSetting.getInt());
            int max = Math.max(minSetting.getInt(), maxSetting.getInt());
            return min + ThreadLocalRandom.current().nextInt(max - min + 1);
        }

        @EventHandler(Priority.LOWEST)
        public void onMovementInput(LbMovementInputEvent event) {
            ClientPlayerEntity player = mc.player;
            if (player == null) return;

            boolean shouldBeActive = player.isOnGround() && !event.isSneak();
            if (shouldBeActive) {
                boolean isOnEdge = SafeWalkEdge.isCloseToEdge(
                        event.getDirectionalInput(),
                        Math.min(LbMove.horizontalSpeed(), (double) edgeDistance())
                );
                if (isOnEdge) {
                    Vec3d center = this.center;
                    if (center != null) {
                        Vec3d nextTickPos = SafeWalkEdge.simulateNextTickPos();

                        double currentDistance = center.subtract(player.getEntityPos()).horizontalLengthSquared();
                        double nextDistance = center.subtract(nextTickPos).horizontalLengthSquared();

                        if (nextDistance <= currentDistance) {
                            return;
                        }
                    }

                    if (overwriteTicks == 0) {
                        refreshEdgeDistance();
                        overwriteTicks = random(minKeep, maxKeep);
                    }

                    if (sneakTicks == 0) {
                        sneakTicks = random(minSneak, maxSneak);
                    }
                }
            }

            if (overwriteTicks > 0) {
                overwriteTicks--;

                if (mode.isSelected("Invert")) {
                    event.setDirectionalInput(event.getDirectionalInput().invert());
                    event.setJump(false);
                } else if (mode.isSelected("Center") || LbMove.horizontalSpeed() > 0.05) {
                    Vec3d center = this.center != null ? this.center : Vec3d.ofBottomCenter(player.getBlockPos());
                    float degrees = SafeWalkEdge.getDegreesRelativeToView(
                            center.subtract(player.getEntityPos()),
                            player.getYaw()
                    );
                    event.setDirectionalInput(SafeWalkEdge.getDirectionalInputForDegrees(
                            DirectionalInput.NONE,
                            degrees, 20.0F
                    ));
                } else if (mode.isSelected("Stop")) {
                    event.setDirectionalInput(DirectionalInput.NONE);
                    event.setJump(false);
                }

                if (jump.isValue()) {
                    event.setJump(true);
                }
            }

            if (sneakTicks > 0) {
                sneakTicks--;
                event.setSneak(true);
            }

            Vec3d blockPos = Vec3d.ofBottomCenter(player.getBlockPos());
            if (!SafeWalkEdge.wouldBeCloseToFallOff(blockPos)) {
                this.center = blockPos;
            }
        }

        @Override
        public void disable() {
            center = null;
            overwriteTicks = 0;
            refreshEdgeDistance();
        }
    }
}
