package amberware.modules.impl.combat;

import amberware.events.api.EventHandler;
import amberware.events.api.types.Priority;
import amberware.events.impl.InputEvent;
import amberware.lb.DirectionalInput;
import amberware.lb.LbModule;
import amberware.lb.LbModules;
import amberware.lb.LbNet;
import amberware.lb.LbSequence;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.lb.event.LbMovementInputEvent;
import amberware.lb.event.LbSprintEvent;
import amberware.mixin.lb.knockback.LbLocalPlayerAccessor;
import amberware.modules.impl.combat.velocity.VelocityUtil;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.input.SimInput;
import net.minecraft.block.Blocks;
import net.minecraft.block.CobwebBlock;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec2f;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public class SuperKnockback extends LbModule {
    private static SuperKnockback instance;

    public final ModeGroup modes = new ModeGroup(this, "Mode", "How your sprint is reset on a hit. Safe = with your W key only (the others get caught by Grim).", "Safe");
    public final Safe safe = new Safe(modes, this);
    public final PacketMode packet = new PacketMode(modes, this);
    public final SprintTap sprintTap = new SprintTap(modes, this);
    public final WTap wTap = new WTap(modes, this);

    public final SliderSettings hurtTime = new SliderSettings("Hurt Time", "Only work while the target's hurt time is at most this.").range(0, 10).setValue(10);
    public final SliderSettings chance = new SliderSettings("Chance", "Chance (%) to work on a hit.").range(0f, 100f).setValue(100f);
    private final MultiSelectSetting conditions = new MultiSelectSetting("Conditions", "Extra conditions that must all be true.")
            .value("Only Facing", "Only On Ground", "Not In Water").selected("Not In Water");

    public static class OnlyOnMove extends ToggleGroup {
        final BooleanSetting onlyForward = setting(new BooleanSetting("Only Forward", "Only work while walking forward without strafing.").setValue(true));

        OnlyOnMove(SuperKnockback module) {
            super(module, "Only On Move", "Only work while you press movement keys.", true);
        }
    }

    private final OnlyOnMove onlyOnMove;

    public SuperKnockback() {
        super("SuperKnockback", "Increases knockback dealt to other entities.", ModuleCategory.COMBAT);
        instance = this;
        settings(hurtTime, chance, conditions);
        onlyOnMove = new OnlyOnMove(this);
    }

    public static SuperKnockback getInstance() {
        return instance;
    }

    public static class Safe extends Mode {
        private final SuperKnockback superKnockback;
        private int releaseIn = -1, releaseTicks, repressTicks;

        Safe(ModeGroup group, SuperKnockback module) {
            super(group, "Safe");
            this.superKnockback = module;
        }

        @EventHandler
        public void onAttack(LbAttackEntityEvent event) {
            if (SimInput.botPlaying() || releaseIn >= 0 || !superKnockback.shouldOperate(event.getEntity())) return;
            if (mc.player.getAttackCooldownProgress(0.5f) <= 0.9f || !superKnockback.shouldStopSprinting(event)) return;
            ThreadLocalRandom random = ThreadLocalRandom.current();
            releaseIn = random.nextFloat() < 0.7f ? 0 : 1;
            releaseTicks = random.nextFloat() < 0.65f ? 1 : 2;
        }

        @EventHandler
        public void onInput(InputEvent event) {
            if (mc.player == null) return;
            if (SimInput.botPlaying()) {
                disable();
                return;
            }
            PlayerInput input = event.getInput();
            if (releaseIn > 0) {
                releaseIn--;
                return;
            }
            if (releaseIn == 0) {
                event.setDirectional(false, input.backward(), input.left(), input.right(), input.sneak(), false, input.jump());
                if (--releaseTicks <= 0) {
                    releaseIn = -1;
                    repressTicks = 2;
                }
                return;
            }
            if (repressTicks > 0) {
                repressTicks--;
                if (input.forward() && !input.backward() && !input.sneak() && mc.player.hurtTime <= 6) {
                    event.setSprinting(true);
                }
            }
        }

        @Override
        public void disable() {
            releaseIn = -1;
            releaseTicks = 0;
            repressTicks = 0;
        }
    }

    public static class PacketMode extends Mode {
        private final SuperKnockback superKnockback;

        PacketMode(ModeGroup group, SuperKnockback module) {
            super(group, "Packet");
            this.superKnockback = module;
        }

        @EventHandler
        public void onAttack(LbAttackEntityEvent event) {
            Entity enemy = event.getEntity();
            ClientPlayerEntity player = mc.player;

            if (!superKnockback.shouldOperate(enemy)) {
                return;
            }

            if (enemy instanceof LivingEntity living
                    && living.hurtTime <= Math.round(superKnockback.hurtTime.getValue()) && VelocityUtil.chance(superKnockback.chance.getValue())
                    && !wouldDoCriticalHit(false)) {
                if (player.isSprinting()) {
                    sendStopSprinting(player);
                }

                sendStartSprinting(player);
                sendStopSprinting(player);
                sendStartSprinting(player);

                player.setSprinting(true);
                ((LbLocalPlayerAccessor) player).amberware$setLastSprinting(true);
            }
        }
    }

    public static class SprintTap extends Mode {
        private final SuperKnockback superKnockback;
        private final SliderSettings minReSprintTicks = setting(new SliderSettings("Min ReSprint", "Fewest ticks before sprinting again.").range(0, 10).setValue(0));
        private final SliderSettings maxReSprintTicks = setting(new SliderSettings("Max ReSprint", "Most ticks before sprinting again.").range(0, 10).setValue(1));

        private volatile boolean cancelSprint;

        SprintTap(ModeGroup group, SuperKnockback module) {
            super(group, "SprintTap");
            this.superKnockback = module;
        }

        @EventHandler
        public void onAttack(LbAttackEntityEvent event) {
            if (!superKnockback.shouldOperate(event.getEntity()) || !superKnockback.shouldStopSprinting(event) || cancelSprint) {
                return;
            }

            cancelSprint = true;
            LbSequence.start(this, s -> {
                tickUntil(s, () -> {
                    ClientPlayerEntity player = mc.player;
                    return player == null || (!player.isSprinting() && !lastSprinting(player));
                });
                s.waitTicks(VelocityUtil.randomInt(minReSprintTicks, maxReSprintTicks));
                cancelSprint = false;
            });
        }

        @EventHandler(Priority.HIGH)
        public void onSprint(LbSprintEvent event) {
            if (cancelSprint && (event.getSource() == LbSprintEvent.Source.MOVEMENT_TICK
                    || event.getSource() == LbSprintEvent.Source.INPUT)) {
                event.setSprint(false);
            }
        }

        @Override
        public void disable() {
            cancelSprint = false;
        }
    }

    public static class WTap extends Mode {
        private final SuperKnockback superKnockback;
        private final SliderSettings minTicksUntilMovementBlock = setting(new SliderSettings("Min Until Movement Block", "Fewest ticks after the hit before letting go of forward.").range(0, 10).setValue(0));
        private final SliderSettings maxTicksUntilMovementBlock = setting(new SliderSettings("Max Until Movement Block", "Most ticks after the hit before letting go of forward.").range(0, 10).setValue(1));
        private final SliderSettings minTicksUntilAllowedMovement = setting(new SliderSettings("Min Until Allowed Movement", "Fewest ticks before walking again.").range(0, 10).setValue(0));
        private final SliderSettings maxTicksUntilAllowedMovement = setting(new SliderSettings("Max Until Allowed Movement", "Most ticks before walking again.").range(0, 10).setValue(1));

        private volatile boolean inSequence;
        private volatile boolean cancelMovement;

        WTap(ModeGroup group, SuperKnockback module) {
            super(group, "WTap");
            this.superKnockback = module;
        }

        @EventHandler
        public void onAttack(LbAttackEntityEvent event) {
            if (!superKnockback.shouldOperate(event.getEntity()) || !superKnockback.shouldStopSprinting(event) || inSequence) {
                return;
            }

            inSequence = true;
            LbSequence.start(this, s -> {
                s.waitTicks(VelocityUtil.randomInt(minTicksUntilMovementBlock, maxTicksUntilMovementBlock));
                cancelMovement = true;
                tickUntil(s, () -> {
                    ClientPlayerEntity player = mc.player;
                    return player == null || !player.input.hasForwardMovement();
                });
                s.waitTicks(VelocityUtil.randomInt(minTicksUntilAllowedMovement, maxTicksUntilAllowedMovement));
                cancelMovement = false;
                inSequence = false;
            });
        }

        @EventHandler
        public void onMovementInput(LbMovementInputEvent event) {
            if (inSequence && cancelMovement) {
                event.setDirectionalInput(DirectionalInput.NONE);
            }
        }

        @Override
        public void disable() {
            cancelMovement = false;
            inSequence = false;
        }
    }

    private static void tickUntil(LbSequence s, BooleanSupplier condition) {
        do {
            s.waitTicks(1);
        } while (!condition.getAsBoolean());
    }

    private static boolean lastSprinting(ClientPlayerEntity player) {
        return ((LbLocalPlayerAccessor) player).amberware$getLastSprinting();
    }

    private static void sendStartSprinting(ClientPlayerEntity player) {
        LbNet.send(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_SPRINTING));
    }

    private static void sendStopSprinting(ClientPlayerEntity player) {
        LbNet.send(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
    }

    boolean shouldStopSprinting(LbAttackEntityEvent event) {
        Entity enemy = event.getEntity();
        ClientPlayerEntity player = mc.player;

        if (!player.isSprinting() || !lastSprinting(player)) {
            return false;
        }

        return enemy instanceof LivingEntity living && living.hurtTime <= Math.round(hurtTime.getValue())
                && VelocityUtil.chance(chance.getValue()) && !wouldDoCriticalHit(false);
    }

    boolean shouldOperate(Entity target) {
        ClientPlayerEntity player = mc.player;
        if (onlyOnMove.enabled()) {
            Vec2f movement = player.input.getMovementInput();
            boolean isMovingSideways = movement.x != 0f;
            boolean isMoving = movement.y != 0f || isMovingSideways;

            if (!isMoving || (onlyOnMove.onlyForward.isValue() && isMovingSideways)) {
                return false;
            }
        }

        if (conditions.isSelected("Only Facing")
                && target.getRotationVector().dotProduct(player.getEntityPos().subtract(target.getEntityPos())) < 0.0) {
            return false;
        }
        if (conditions.isSelected("Only On Ground") && !player.isOnGround()) {
            return false;
        }
        return !conditions.isSelected("Not In Water")
                || !(player.isTouchingWater() || player.getBlockStateAtPos().isOf(Blocks.BUBBLE_COLUMN));
    }

    private static boolean allowsCriticalHit(boolean ignoreOnGround) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        boolean inCobweb = false;
        for (BlockPos pos : BlockPos.iterate(player.getBoundingBox())) {
            if (mc.world.getBlockState(pos).getBlock() instanceof CobwebBlock) {
                inCobweb = true;
                break;
            }
        }

        boolean blocked = LbModules.isOn("Fly")
                || player.isInFluid() || player.hasVehicle()
                || inCobweb
                || player.hasStatusEffect(StatusEffects.LEVITATION) || player.hasStatusEffect(StatusEffects.BLINDNESS)
                || player.hasStatusEffect(StatusEffects.SLOW_FALLING)
                || player.isClimbing() || player.hasNoGravity() || player.isRiding()
                || player.getAbilities().flying
                || (player.isOnGround() && !ignoreOnGround);
        return !blocked;
    }

    static boolean wouldDoCriticalHit(boolean ignoreSprint) {
        ClientPlayerEntity player = net.minecraft.client.MinecraftClient.getInstance().player;
        boolean canDoCriticalHit = allowsCriticalHit(false) && player.getAttackCooldownProgress(0.5f) > 0.9f
                && (!player.isSprinting() || ignoreSprint);
        return canDoCriticalHit && player.fallDistance > 0.0;
    }
}
