package amberware.modules.impl.movement.step;

import amberware.events.api.EventHandler;
import amberware.events.impl.InputEvent;
import amberware.lb.LbBlink;
import amberware.lb.LbEventState;
import amberware.lb.LbModule;
import amberware.lb.LbModules;
import amberware.lb.LbMove;
import amberware.lb.LbNet;
import amberware.lb.LbPriority;
import amberware.lb.LbSequence;
import amberware.lb.LbTimer;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbBlinkPacketEvent;
import amberware.lb.event.LbGameTickEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbNetworkMovementTickEvent;
import amberware.modules.impl.movement.step.event.LbAllowAutoJumpEvent;
import amberware.modules.impl.movement.step.event.LbPlayerStepEvent;
import amberware.modules.impl.movement.step.event.LbPlayerStepSuccessEvent;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.stat.Stats;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.concurrent.ThreadLocalRandom;

public class Step extends LbModule {
    public final ModeGroup modes = new ModeGroup(this, "Mode", "How you step up blocks.", "Safe");
    private final Safe safe = new Safe(modes);
    private final Instant instant = new Instant(modes);
    private final Legit legit = new Legit(modes);
    private final Vulcan286 vulcan286 = new Vulcan286(modes);
    private final BlocksMC blocksMC = new BlocksMC(modes);
    private final Hypixel hypixel = new Hypixel(modes);

    public Step() {
        super("Step", "Lets you step up blocks", ModuleCategory.MOVEMENT);
    }

    static boolean canStep(double height) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null || !player.horizontalCollision || player.isDescending() || !player.isOnGround()) {
            return false;
        }

        Box box = player.getBoundingBox();
        double angle = Math.toRadians(player.getYaw());
        double xOffset = -Math.sin(angle) * 0.1;
        double zOffset = Math.cos(angle) * 0.1;

        Box offsetBox = box.offset(xOffset, 0.0, zOffset);
        Box stepBox = offsetBox.offset(0.0, height, 0.0);

        return allEmpty(player.getEntityWorld().getBlockCollisions(player, stepBox))
                && anyNotEmpty(player.getEntityWorld().getBlockCollisions(player, offsetBox));
    }

    private static boolean allEmpty(Iterable<VoxelShape> shapes) {
        for (VoxelShape shape : shapes) if (!shape.isEmpty()) return false;
        return true;
    }

    private static boolean anyNotEmpty(Iterable<VoxelShape> shapes) {
        for (VoxelShape shape : shapes) if (!shape.isEmpty()) return true;
        return false;
    }

    private static void setVelocityY(double y) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        Vec3d v = player.getVelocity();
        player.setVelocity(v.x, y, v.z);
    }

    private static void strafe(double speed) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        player.setVelocity(LbMove.withStrafe(player.getVelocity(), speed));
    }

    static final class Safe extends Mode {
        private int pressLeft;
        private double lead = 0.15;

        Safe(ModeGroup group) {
            super(group, "Safe");
        }

        @Override
        public void enable() {
            pressLeft = 0;
        }

        @EventHandler
        public void onInput(InputEvent event) {
            ClientPlayerEntity player = mc.player;
            if (player == null || SimInput.botPlaying()) return;
            PlayerInput in = event.getInput();
            if (pressLeft > 0) {
                pressLeft--;
                press(event, in);
                return;
            }
            if (in.jump() || in.sneak() || !player.isOnGround() || player.isTouchingWater() || player.isInLava()
                    || player.isClimbing() || player.hasVehicle() || player.getAbilities().flying || player.isGliding()) {
                return;
            }
            Vec3d dir = moveDirection(in, player.getYaw());
            if (dir == null) return;
            Vec3d v = player.getVelocity();
            double reach = lead + Math.hypot(v.x, v.z) / 0.6 * 2.5;
            if (!stepAhead(player, dir, reach)) return;
            ThreadLocalRandom random = ThreadLocalRandom.current();
            pressLeft = random.nextInt(3);
            lead = 0.05 + random.nextDouble() * 0.25;
            press(event, in);
        }

        private static void press(InputEvent event, PlayerInput in) {
            event.setDirectional(in.forward(), in.backward(), in.left(), in.right(), in.sneak(), in.sprint(), true);
        }

        private static Vec3d moveDirection(PlayerInput in, float yaw) {
            int forward = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0);
            int side = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
            if (forward == 0 && side == 0) return null;
            double rad = Math.toRadians(yaw);
            double sin = Math.sin(rad), cos = Math.cos(rad);
            return new Vec3d(-sin * forward + cos * side, 0.0, cos * forward + sin * side).normalize();
        }

        private static boolean stepAhead(ClientPlayerEntity player, Vec3d dir, double reach) {
            Box box = player.getBoundingBox();
            Box ahead = box.offset(dir.x * reach, 0.0, dir.z * reach);
            Box path = box.stretch(dir.x * reach, 0.0, dir.z * reach);
            Box band = new Box(path.minX, box.minY + 0.6, path.minZ, path.maxX, box.minY + 1.3, path.maxZ);
            double top = Double.NEGATIVE_INFINITY;
            for (VoxelShape shape : player.getEntityWorld().getBlockCollisions(player, band)) {
                if (!shape.isEmpty()) top = Math.max(top, shape.getMax(Direction.Axis.Y));
            }
            double height = top - box.minY;
            if (height <= 0.6 || height > 1.25) return false;
            return player.getEntityWorld().isSpaceEmpty(player, ahead.offset(0.0, height + 1.0E-3, 0.0))
                    && player.getEntityWorld().isSpaceEmpty(player,
                    new Box(box.minX, box.maxY, box.minZ, box.maxX, box.maxY + height, box.maxZ));
        }
    }

    static final class Legit extends Mode {
        Legit(ModeGroup group) {
            super(group, "Legit");
        }

        @EventHandler
        public void onAllowAutoJump(LbAllowAutoJumpEvent event) {
            event.setAllowed(true);
        }
    }

    static final class Instant extends Mode {
        private static final double[] JUMP_ORDER = {
                0.0,
                0.41999998688698,
                0.7531999805212,
                1.00133597911215,
                1.166109260938214,
                1.24918707874468,
                1.25220334025373,
                1.17675927506424,
                1.024424088213685
        };

        private final SliderSettings height = setting(new SliderSettings("Height", "How many blocks you can step up at once.")
                .range(0.6f, 5.0f).setValue(1.0f));
        private final BooleanSetting trim = setting(new BooleanSetting("Trim", "Caps the faked jump packets at the real step height.")
                .setValue(false));
        private final SliderSettings minSimulateJumpOrder = setting(new SliderSettings("Min Simulate Jump Order",
                "First faked jump packet to send (0 sends none).").range(0, JUMP_ORDER.length - 1).setValue(0));
        private final SliderSettings maxSimulateJumpOrder = setting(new SliderSettings("Max Simulate Jump Order",
                "Last faked jump packet to send (0 sends none).").range(0, JUMP_ORDER.length - 1).setValue(2));
        private final SliderSettings minWait = setting(new SliderSettings("Min Wait", "Shortest pause between steps, in ticks.")
                .range(0, 60).setValue(0));
        private final SliderSettings maxWait = setting(new SliderSettings("Max Wait", "Longest pause between steps, in ticks.")
                .range(0, 60).setValue(0));
        private final SelectSetting packetType = setting(new SelectSetting("Packet Type", "Which movement packet the faked jump uses.")
                .value("Full", "PositionAndOnGround").selected("Full"));

        private int ticksWait = 0;

        Instant(ModeGroup group) {
            super(group, "Instant");
        }

        @EventHandler
        public void onTick(LbGameTickEvent event) {
            if (ticksWait > 0) {
                ticksWait--;
            }
        }

        @EventHandler
        public void onStep(LbPlayerStepEvent event) {
            if (ticksWait > 0) {
                return;
            }

            event.setHeight(height.getValue());
        }

        @EventHandler
        public void onStepSuccess(LbPlayerStepSuccessEvent event) {
            double stepHeight = event.getAdjustedVec().y;

            if (stepHeight <= 0.5) {
                return;
            }

            int from = Math.min(minSimulateJumpOrder.getInt(), maxSimulateJumpOrder.getInt());
            int to = Math.max(minSimulateJumpOrder.getInt(), maxSimulateJumpOrder.getInt());

            if (from == 0 && to == 0) {
                return;
            }

            ClientPlayerEntity player = mc.player;
            player.incrementStat(Stats.JUMP);

            double trimHeight = player.getY() + stepHeight;
            LbNet.MovePacketType type = packetType.isSelected("PositionAndOnGround")
                    ? LbNet.MovePacketType.POSITION_AND_ON_GROUND : LbNet.MovePacketType.FULL;

            for (int i = from; i <= to && i < JUMP_ORDER.length; i++) {
                double additionalY = JUMP_ORDER[i];
                if (additionalY == 0.0) continue;

                double destinationY = player.getY() + additionalY;
                if (trim.isValue()) destinationY = Math.min(destinationY, trimHeight);

                LbNet.send(type.generate(player.getX(), destinationY, player.getZ(), player.getYaw(), player.getPitch(),
                        player.isOnGround()));
            }

            int waitFrom = Math.min(minWait.getInt(), maxWait.getInt());
            int waitTo = Math.max(minWait.getInt(), maxWait.getInt());
            ticksWait = ThreadLocalRandom.current().nextInt(waitFrom, waitTo + 1);
        }
    }

    static final class Vulcan286 extends Mode {
        private int stepCounter = 0;
        private boolean stepping = false;

        Vulcan286(ModeGroup group) {
            super(group, "Vulcan286");
        }

        @EventHandler
        public void onMovementInput(LbMovementInputEvent event) {
            if (!canStep(1.0) || stepping) {
                return;
            }

            event.setJump(true);
            stepCounter++;
            stepping = true;

            LbSequence.start(this, s -> {
                s.waitTicks(2);
                if (stepCounter % 2 == 0) {
                    setVelocityY(0.24680001947880004);
                    strafe(0.2);
                }
                s.waitTicks(1);
                if (stepCounter % 2 == 0) {
                    setVelocityY(0.0);
                }
                s.waitTicks(1);
                setVelocityY(-0.17);
                stepping = false;
            });
        }

        @Override
        public void disable() {
            stepping = false;
            stepCounter = 0;
        }
    }

    static final class BlocksMC extends Mode {
        private final SliderSettings baseTimer = setting(new SliderSettings("Base Timer", "Game speed while stepping up.")
                .range(0.1f, 5.0f).setValue(3.0f));
        private final SliderSettings recoveryTimer = setting(new SliderSettings("Recovery Timer", "Game speed right after a step.")
                .range(0.1f, 5.0f).setValue(0.6f));

        private boolean stepping = false;

        BlocksMC(ModeGroup group) {
            super(group, "BlocksMC");
        }

        private boolean blocked() {
            return LbModules.isOn("Speed");
        }

        @EventHandler
        public void onMovementInput(LbMovementInputEvent event) {
            if (blocked() || !canStep(1.0) || stepping) {
                return;
            }

            event.setJump(true);
            stepping = true;
            LbTimer.request(baseTimer.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, module, 3);
            setVelocityY(0.42);

            LbSequence.start(this, s -> {
                s.waitTicks(1);
                setVelocityY(0.33);
                s.waitTicks(1);
                setVelocityY(0.25);
                s.waitTicks(2);
                strafe(0.281);
                ClientPlayerEntity player = mc.player;
                if (player != null) {
                    setVelocityY(player.getVelocity().y - player.getY() % 1.0);
                }
                LbTimer.request(recoveryTimer.getValue(), LbPriority.IMPORTANT_FOR_USAGE_1, module, 2);
                stepping = false;
            });
        }

        @EventHandler
        public void onBlinkPacket(LbBlinkPacketEvent event) {
            if (blocked()) return;
            if (event.isOutgoing() && stepping) {
                event.setAction(LbBlink.Action.QUEUE);
            }
        }

        @Override
        public void disable() {
            stepping = false;
        }
    }

    static final class Hypixel extends Mode {
        private final BooleanSetting alternateBypass = setting(new BooleanSetting("Alternate Bypass",
                "On 1.5 block steps, fakes landing instead of jumping again.").setValue(false));
        private final BooleanSetting spoof = setting(new BooleanSetting("Spoof",
                "Tells the server you are on the ground 8 ticks into the air.").setValue(false));

        private boolean stepping = false;

        Hypixel(ModeGroup group) {
            super(group, "Hypixel");
        }

        private double stepHeight() {
            if (canStep(1.0)) return 1.0;
            if (canStep(1.25)) return 1.25;
            return 1.5;
        }

        @EventHandler
        public void onMovementInput(LbMovementInputEvent event) {
            if (!canStep(1.5) || stepping) {
                return;
            }

            double currentStepHeight = stepHeight();
            event.setJump(true);
            stepping = true;
            setVelocityY(0.42);

            LbSequence.start(this, s -> {
                s.waitTicks(1);
                if (currentStepHeight > 1.0) {
                    setVelocityY(mc.player.getVelocity().y + 0.061);
                }
                s.waitTicks(2);
                if (currentStepHeight == 1.0) {
                    setVelocityY(mc.player.getVelocity().y - 0.14);
                } else {
                    setVelocityY(mc.player.getVelocity().y - 0.095);
                    if (currentStepHeight > 1.25) {
                        s.waitTicks(5);
                        if (alternateBypass.isValue()) {
                            mc.player.setOnGround(true);
                        } else {
                            setVelocityY(0.42);
                        }
                    }
                }
                stepping = false;
                strafe(0.1838601407459074);
            });
        }

        @EventHandler
        public void onNetworkMovementTick(LbNetworkMovementTickEvent event) {
            if (event.getState() != LbEventState.PRE) return;
            if (spoof.isValue() && LbMove.airTicks() == 8) {
                event.setGround(true);
            }
        }

        @Override
        public void disable() {
            stepping = false;
        }
    }
}
