package amberware.modules.impl.combat.pvpbot;

import amberware.Initialization;
import amberware.events.api.EventHandler;
import amberware.events.impl.CameraEvent;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.InputEvent;
import amberware.events.impl.MouseRotationEvent;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbChat;
import amberware.lb.event.LbGameTickEvent;
import amberware.mixin.KeyBindingClickAccessor;
import amberware.mixin.MinecraftClientClickAccessor;
import amberware.modules.impl.combat.aura.Angle;
import amberware.modules.module.ModuleRepository;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BindSetting;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.screens.hud.HudKit;
import amberware.util.repository.friend.FriendUtils;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

public class MaceBot extends ModuleStructure {
    private static MaceBot instance;

    private enum Stage { GROUND, WIND_SELECT, WIND_AIM, AIRBORNE, ELYTRA_EQUIP, TAKEOFF, CLIMB, DIVE, DROP }

    private enum Look { TARGET, DOWN, ABOVE_TARGET }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below")
            .value("General", "Mace", "Survival", "Debug").selected("General");

    private final BindSetting playKey = new BindSetting("Play Key", "Hold this key (or a side mouse button) to let the bot fight. Not your attack/use button")
            .visible(() -> page.isSelected("General"));
    private final SliderSettings engageRange = new SliderSettings("Engage Range", "How far away it goes after enemies")
            .range(4.0f, 40.0f).setValue(16.0f).visible(() -> page.isSelected("General"));
    private final BooleanSetting safeMode = new BooleanSetting("Safe Mode",
            "Pauses modules anti-cheats catch (and PvPBot) while the bot plays, then turns them back on")
            .setValue(true).visible(() -> page.isSelected("General"));
    private final BooleanSetting freeView = new BooleanSetting("Free View",
            "While you hold the Play Key the camera goes to third person and your mouse looks around freely")
            .setValue(true).visible(() -> page.isSelected("General"));
    private final BooleanSetting knockbackSafety = new BooleanSetting("Knockback Safety",
            "Takes every hit's full knockback (no keys for a moment) so Matrix doesn't kick for vel.expect")
            .setValue(true).visible(() -> page.isSelected("General"));
    private final SliderSettings aimSpeed = new SliderSettings("Aim Speed", "How fast it moves your mouse")
            .range(1.0f, 10.0f).setValue(6.5f).visible(() -> page.isSelected("General"));
    private final SliderSettings humanize = new SliderSettings("Humanize", "Reaction time, imperfect tracking, overshoots. 0 = robot")
            .range(0.0f, 1.0f).setValue(0.6f).visible(() -> page.isSelected("General"));

    private final SelectSetting launch = new SelectSetting("Launch",
            "How it gets height: wind charges at your feet when they're close, elytra and rockets from further away, or both")
            .value("Both", "Wind charges", "Elytra").selected("Both").visible(() -> page.isSelected("Mace"));
    private final SliderSettings elytraHeight = new SliderSettings("Elytra Height", "How high above them it climbs before diving (more = more damage)")
            .range(8.0f, 40.0f).setValue(20.0f).visible(() -> page.isSelected("Mace") && !launch.isSelected("Wind charges"));
    private final SliderSettings minFall = new SliderSettings("Min Fall", "Only smashes after falling at least this far (smash starts at 1.5)")
            .range(1.6f, 8.0f).setValue(2.0f).visible(() -> page.isSelected("Mace"));
    private final BooleanSetting groundHits = new BooleanSetting("Ground Hits", "Normal mace hits when it can't launch (no items or on cooldown)")
            .setValue(true).visible(() -> page.isSelected("Mace"));

    private final SelectSetting offhandTotem = new SelectSetting("Offhand Totem", "Puts a hotbar totem in your offhand with the swap-hands key")
            .value("Always", "When Low", "Off").selected("Always").visible(() -> page.isSelected("Survival"));
    private final BooleanSetting eatGapples = new BooleanSetting("Eat Gapples", "Eats golden apples from the hotbar when you are low")
            .setValue(true).visible(() -> page.isSelected("Survival"));
    private final SliderSettings eatHealth = new SliderSettings("Eat Health", "Health (with absorption) at which it eats")
            .range(2.0f, 20.0f).setValue(11.0f).visible(() -> page.isSelected("Survival") && eatGapples.isValue());
    private final SliderSettings eatDistance = new SliderSettings("Eat Distance", "Only eats while they're at least this far away")
            .range(3.0f, 14.0f).setValue(7.0f).visible(() -> page.isSelected("Survival") && eatGapples.isValue());

    private final BooleanSetting overlay = new BooleanSetting("Debug Overlay", "Shows what the bot is doing and thinking")
            .setValue(true).visible(() -> page.isSelected("Debug"));
    private final BooleanSetting watchdog = new BooleanSetting("Packet Watchdog", "Warns in chat when anything sends packets in an order Grim kicks for")
            .setValue(true).visible(() -> page.isSelected("Debug"));

    private final BotAim aim = new BotAim();
    private final TargetTracker tracker = new TargetTracker();
    private final FightRecorder recorder = new FightRecorder("mace");
    private final List<ModuleStructure> paused = new ArrayList<>();

    private boolean playing, warnedNoKey, holdingUse;
    private PlayerEntity target;
    private Stage stage = Stage.GROUND;
    private Look look = Look.TARGET;
    private int tick, stageTick, lastRocketTick = -100, takeoffStep, lastHurtTime, knockbackUntil = -1;
    private int lastAttackTick = -100, nextLaunchTick, lookDownUntil = -1, groundSinceTick, jumpTick = -100;
    private int strafeTicks, strafeDir;
    private boolean jumpNow, chaseJumps, jumpLaunch, waitingForOpening;
    private double airPeakY;
    private float throwPitch = 82f;
    private String lastAction = "-", holdReason = "";
    private long lastActionTime;
    private boolean keyW, keyA, keyS, keyD, keyJump, keySprint;
    private Perspective savedPerspective;
    private Angle viewAngle;

    public MaceBot() {
        super("MaceBot", "Mace fighting for you while you hold its Play Key: wind charge and elytra smashes, only keys and mouse", ModuleCategory.COMBAT);
        instance = this;
        aim.setTickCap(45f, 55f);
        settings(page, playKey, engageRange, safeMode, freeView, knockbackSafety, aimSpeed, humanize,
                launch, elytraHeight, minFall, groundHits,
                offhandTotem, eatGapples, eatHealth, eatDistance,
                overlay, watchdog);
    }

    public static MaceBot getInstance() {
        return instance;
    }

    public static boolean isPlaying() {
        return instance != null && instance.isState() && instance.playing;
    }

    @Override
    public void activate() {
        warnedNoKey = false;
        reset();
    }

    @Override
    public void deactivate() {
        if (playing) stopPlaying();
        reset();
    }

    private void reset() {
        playing = false;
        target = null;
        setStage(Stage.GROUND);
        look = Look.TARGET;
        jumpNow = false;
        lastAttackTick = -100;
        lookDownUntil = -1;
        waitingForOpening = false;
        strafeTicks = 0;
        groundSinceTick = tick;
        aim.reset();
        tracker.update(null);
    }

    private void setStage(Stage next) {
        if (stage != next) {
            stage = next;
            stageTick = tick;
        }
    }

    @EventHandler
    public void onGameTick(LbGameTickEvent event) {
        PacketGuard.setEnabled(watchdog.isValue());
        PacketGuard.newTick();
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() && playing && event.getPacket() instanceof GameMessageS2CPacket message) {
            String text = message.content().getString();
            if (FightRecorder.isAlert(text)) recorder.note(text);
        }
    }

    public void queueClicks() {
        decide();
        if (playing) {
            recorder.tick(target, target == null ? 0 : distanceToTarget(), mc.player.getAttackCooldownProgress(0.5f),
                    target != null && crosshairEntity() == target, stage.name(), keyW, keyA, keyS, keyD, keyJump, keySprint,
                    holdReason, false);
        }
    }

    private void decide() {
        holdReason = "";
        boolean wasPlaying = playing;
        playing = canPlay();
        if (!playing) {
            if (wasPlaying) stopPlaying();
            return;
        }
        if (!wasPlaying) startPlaying();
        tick++;
        jumpNow = false;
        look = tick < lookDownUntil ? Look.DOWN : Look.TARGET;
        trackFall();

        target = pickTarget();
        tracker.update(target);

        if (mc.player.isUsingItem()) {
            boolean eating = mc.player.getActiveItem().get(DataComponentTypes.FOOD) != null;
            boolean threatened = target != null && distanceToTarget() < 3.2 && mc.player.getItemUseTimeLeft() > 8 && !desperate();
            holdUse(eating && !threatened);
            holdReason = "using-item";
            return;
        }
        holdUse(false);
        if (pending(mc.options.attackKey) > 0 || pending(mc.options.useKey) > 0 || pending(mc.options.swapHandsKey) > 0) return;
        for (KeyBinding key : mc.options.hotbarKeys) if (pending(key) > 0) return;

        if (!mc.player.isGliding() && totemStep()) return;
        if (mc.player.isOnGround() && healStep()) return;
        if (target == null) {
            setStage(Stage.GROUND);
            return;
        }

        boolean launching = (stage == Stage.WIND_SELECT || stage == Stage.WIND_AIM) && feetAboveGround() < 2.4;
        if (mc.player.isGliding()) {
            glideStep();
        } else if (!mc.player.isOnGround() && !launching) {
            airStep();
        } else {
            groundStep();
        }
    }

    private void trackFall() {
        double y = mc.player.getY();
        if (mc.player.isOnGround()) {
            airPeakY = y;
        } else if (mc.player.isGliding()) {
            airPeakY = mc.player.getVelocity().y > -0.5 ? y + 1.0 : Math.max(airPeakY, y);
        } else {
            airPeakY = Math.max(airPeakY, y);
        }
    }

    private double fallen() {
        return Math.min(airPeakY - mc.player.getY(), mc.player.fallDistance);
    }

    private void groundStep() {
        if (stage == Stage.AIRBORNE || stage == Stage.DROP || stage == Stage.DIVE || stage == Stage.CLIMB) {
            setStage(Stage.GROUND);
            groundSinceTick = tick;
            nextLaunchTick = tick + 1 + Math.round(ThreadLocalRandom.current().nextInt(0, 4) * humanize.getValue());
        }
        boolean elytraOn = mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
        double hd = horizontalDistance();
        double dy = mc.player.getY() - target.getY();

        int wind = slot(s -> s.isOf(Items.WIND_CHARGE));
        boolean windCharged = !launch.isSelected("Elytra") && windCharged(wind);
        boolean opening = mc.player.hurtTime >= 2 || tracker.swungWithin(5) || target.isUsingItem()
                || distanceToTarget() > 2.8 || tick - groundSinceTick > 10;
        double launchRange = mc.player.isSprinting() ? 4.5 : 3.5;
        boolean windReady = windCharged && tick >= nextLaunchTick && tick >= knockbackUntil && opening
                && hd <= launchRange && Math.abs(dy) < 2.5;
        waitingForOpening = windCharged && !opening && hd <= launchRange + 1.0;
        int rockets = slot(s -> s.isOf(Items.FIREWORK_ROCKET));
        int elytra = slot(s -> s.isOf(Items.ELYTRA));
        boolean elytraReady = !launch.isSelected("Wind charges") && rockets >= 0 && (elytraOn || elytra >= 0)
                && tick >= nextLaunchTick && (hd > 6.0 || wind < 0 || launch.isSelected("Elytra"));

        if (stage == Stage.TAKEOFF || stage == Stage.ELYTRA_EQUIP) {
            elytraTakeoff(elytraOn, elytra);
            return;
        }
        if (stage == Stage.WIND_SELECT || stage == Stage.WIND_AIM) {
            windLaunch(wind);
            return;
        }
        if (elytraOn && !elytraReady && swapChestplateBack()) return;

        if (windReady) {
            setStage(Stage.WIND_SELECT);
            windLaunch(wind);
        } else if (elytraReady) {
            setStage(Stage.ELYTRA_EQUIP);
            elytraTakeoff(elytraOn, elytra);
        } else if (groundHits.isValue()) {
            groundHit();
        }
    }

    private void windLaunch(int wind) {
        if (tick - stageTick > 25 || wind < 0) {
            setStage(mc.player.isOnGround() ? Stage.GROUND : Stage.AIRBORNE);
            return;
        }
        look = Look.DOWN;
        if (stage == Stage.WIND_SELECT) {
            throwPitch = 84f + ThreadLocalRandom.current().nextFloat() * 5f;
            aim.quickFlick(0.12f, 0.18f);
            setStage(Stage.WIND_AIM);
            jumpLaunch = false;
            if (mc.player.getInventory().getSelectedSlot() != wind) {
                click(mc.options.hotbarKeys[wind], "select wind charge");
            }
        }
        if (mc.player.isOnGround() && (!jumpLaunch || tick - jumpTick > 2)) {
            jumpLaunch = true;
            jumpNow = true;
            jumpTick = tick;
        }
        if (mc.player.getInventory().getSelectedSlot() != wind) {
            holdReason = "switching";
            return;
        }
        if (mc.player.getPitch() < throwPitch - 7f) {
            holdReason = "looking-down";
            return;
        }
        if (jumpLaunch && mc.player.getVelocity().y > 0.12 && tick - jumpTick < 7) {
            holdReason = "top-of-jump";
            return;
        }
        if (feetAboveGround() > 2.3) {
            holdReason = "too-high-for-burst";
            return;
        }
        click(mc.options.useKey, "wind charge");
        setStage(Stage.AIRBORNE);
        airPeakY = mc.player.getY();
        lookDownUntil = tick + 1 + ThreadLocalRandom.current().nextInt(2);
    }

    private boolean windCharged(int wind) {
        return wind >= 0 && !mc.player.getItemCooldownManager().isCoolingDown(mc.player.getInventory().getStack(wind));
    }

    private void elytraTakeoff(boolean elytraOn, int elytra) {
        if (tick - stageTick > 40) {
            setStage(Stage.GROUND);
            return;
        }
        if (!elytraOn) {
            if (elytra < 0) {
                setStage(Stage.GROUND);
                return;
            }
            if (mc.player.getInventory().getSelectedSlot() != elytra) {
                click(mc.options.hotbarKeys[elytra], "select elytra");
            } else {
                click(mc.options.useKey, "put on elytra");
            }
            return;
        }
        setStage(Stage.TAKEOFF);
        takeoffStep = 0;
        jumpNow = true;
    }

    private void groundHit() {
        if (!holdsMace()) {
            int mace = slot(s -> s.isOf(Items.MACE));
            if (mace >= 0) click(mc.options.hotbarKeys[mace], "select mace");
            return;
        }
        if (tick - lastAttackTick >= 10 && mc.player.getAttackCooldownProgress(0.5f) >= 0.92f
                && crosshairEntity() == target && attackAllowed()) {
            attack("mace hit");
        }
    }

    private void airStep() {
        if (stage == Stage.TAKEOFF) {
            takeoffStep++;
            return;
        }
        if (stage != Stage.DROP) setStage(Stage.AIRBORNE);
        int wind = slot(s -> s.isOf(Items.WIND_CHARGE));
        if (tick - lastAttackTick <= 8 && !launch.isSelected("Elytra") && windCharged(wind) && feetAboveGround() <= 2.2
                && horizontalDistance() <= 3.5) {
            setStage(Stage.WIND_SELECT);
            windLaunch(wind);
            return;
        }
        if (!holdsMace()) {
            int mace = slot(s -> s.isOf(Items.MACE));
            if (mace >= 0) {
                click(mc.options.hotbarKeys[mace], "select mace");
                return;
            }
        }
        double vy = mc.player.getVelocity().y;
        double fall = fallen();
        if (vy >= 0 || fall < minFall.getValue()) {
            holdReason = vy >= 0 ? "rising" : String.format("fall %.1f", fall);
            return;
        }
        if (tick - lastAttackTick < 10) {
            holdReason = "just-hit";
            return;
        }
        if (crosshairEntity() != target || !attackAllowed()) {
            holdReason = "not-on-target";
            return;
        }
        float cooldown = mc.player.getAttackCooldownProgress(0.5f);
        boolean landingSoon = groundBelow() < 1.2;
        if (cooldown < 0.9f && !(landingSoon && cooldown >= 0.5f)) {
            holdReason = "charging";
            return;
        }
        attack(String.format("smash (fell %.1f)", fall));
        airPeakY = mc.player.getY();
    }

    private void glideStep() {
        double hd = horizontalDistance();
        double dy = mc.player.getY() - target.getY();
        boolean climbing = stage != Stage.DIVE && stage != Stage.DROP && dy < elytraHeight.getValue();
        if (climbing) {
            setStage(Stage.CLIMB);
            look = Look.ABOVE_TARGET;
            int rockets = slot(s -> s.isOf(Items.FIREWORK_ROCKET));
            if (rockets < 0) {
                setStage(Stage.DIVE);
                return;
            }
            if (mc.player.getInventory().getSelectedSlot() != rockets) {
                click(mc.options.hotbarKeys[rockets], "select rockets");
            } else if (tick - lastRocketTick >= 20 + ThreadLocalRandom.current().nextInt(6)) {
                click(mc.options.useKey, "rocket");
                lastRocketTick = tick;
            }
            return;
        }
        setStage(Stage.DIVE);
        look = Look.TARGET;
        if (hd <= 3.5 && dy > 2.0) {
            if (swapChestplateBack()) setStage(Stage.DROP);
        }
    }

    private boolean swapChestplateBack() {
        int chest = slot(MaceBot::isChestplate);
        if (chest < 0) return false;
        if (mc.player.getInventory().getSelectedSlot() != chest) {
            click(mc.options.hotbarKeys[chest], "select chestplate");
            return true;
        }
        click(mc.options.useKey, "chestplate back on");
        return true;
    }

    private static boolean isChestplate(ItemStack stack) {
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        return equippable != null && equippable.slot() == EquipmentSlot.CHEST && !stack.isOf(Items.ELYTRA);
    }

    private boolean totemStep() {
        if (offhandTotem.isSelected("Off") || mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return false;
        if (offhandTotem.isSelected("When Low") && health() > 12f) return false;
        int slot = slot(s -> s.isOf(Items.TOTEM_OF_UNDYING));
        if (slot < 0) return false;
        if (mc.player.getInventory().getSelectedSlot() != slot) click(mc.options.hotbarKeys[slot], "select totem");
        else click(mc.options.swapHandsKey, "totem to offhand");
        return true;
    }

    private boolean healStep() {
        if (!eatGapples.isValue() || health() > eatHealth.getValue()) return false;
        int slot = slot(s -> (s.isOf(Items.ENCHANTED_GOLDEN_APPLE) || s.isOf(Items.GOLDEN_APPLE))
                && !mc.player.getItemCooldownManager().isCoolingDown(s));
        if (slot < 0) return false;
        if (target != null && !desperate()) {
            if (target.getHealth() + target.getAbsorptionAmount() <= 4f) return false;
            if (distanceToTarget() < eatDistance.getValue()) return false;
        }
        if (mc.player.getInventory().getSelectedSlot() != slot) {
            click(mc.options.hotbarKeys[slot], "select gapple");
        } else {
            holdUse(true);
            act("eating");
        }
        return true;
    }

    private boolean desperate() {
        return health() <= 4f && !mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
    }

    @EventHandler
    public void onInput(InputEvent event) {
        if (!playing || mc.player == null || target == null) return;

        boolean onGround = mc.player.isOnGround();
        boolean newHit = mc.player.hurtTime > lastHurtTime;
        lastHurtTime = mc.player.hurtTime;
        if (newHit && knockbackSafety.isValue() && onGround) knockbackUntil = tick + 4;
        if (tick < knockbackUntil && !jumpNow) {
            event.setDirectional(false, false, false, false, false, false, false);
            keyW = keyA = keyS = keyD = keySprint = keyJump = false;
            return;
        }

        ThreadLocalRandom random = ThreadLocalRandom.current();
        float yaw = mc.player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        double sin = MathHelper.sin(yaw), cos = MathHelper.cos(yaw);
        double dx = target.getX() - mc.player.getX(), dz = target.getZ() - mc.player.getZ();
        double ahead = -dx * sin + dz * cos;
        double hd = Math.hypot(dx, dz);
        Vec3d them = tracker.predict(Math.min(ticksUntilDown(), 12));
        Vec3d drift = mc.player.getVelocity();
        double tx = them.x - (mc.player.getX() + drift.x * 3), tz = them.z - (mc.player.getZ() + drift.z * 3);
        double airAhead = -tx * sin + tz * cos, airSide = tx * cos + tz * sin;

        boolean forward = false, back = false, left = false, right = false, jump = jumpNow;
        switch (stage) {
            case GROUND, WIND_SELECT, ELYTRA_EQUIP -> {
                if (waitingForOpening) {
                    forward = ahead > 3.1;
                    back = ahead < 2.2;
                } else {
                    forward = ahead > (launch.isSelected("Elytra") ? 1.2 : 1.6);
                }
                if (--strafeTicks <= 0) {
                    boolean close = hd < 5.0;
                    strafeDir = close ? (strafeDir == 0 ? (random.nextBoolean() ? 1 : -1) : -strafeDir) : random.nextInt(3) - 1;
                    strafeTicks = close ? random.nextInt(6, 16) : random.nextInt(6, 18);
                    chaseJumps = random.nextFloat() < 0.6f;
                }
                if (hd < 12.0) {
                    left = strafeDir > 0;
                    right = strafeDir < 0;
                }
                if (forward && onGround && chaseJumps && hd > 6.0 && mc.player.isSprinting() && random.nextFloat() < 0.25f) {
                    jump = true;
                }
            }
            case WIND_AIM, AIRBORNE, DROP -> {
                if (onGround) {
                    forward = ahead > (stage == Stage.WIND_AIM ? 2.0 : 1.0);
                } else {
                    forward = airAhead > 0.3;
                    back = airAhead < -0.3;
                    left = airSide > 0.3;
                    right = airSide < -0.3;
                }
            }
            case TAKEOFF -> {
                forward = true;
                jump = jumpNow || (!onGround && takeoffStep >= 2);
            }
            case CLIMB, DIVE -> {
            }
        }
        if (onGround) {
            if (forward && !safe(-sin, cos)) forward = false;
            if (back && !safe(sin, -cos)) back = false;
            if (left && !safe(cos, sin)) {
                left = false;
                strafeTicks = 0;
            }
            if (right && !safe(-cos, -sin)) {
                right = false;
                strafeTicks = 0;
            }
            if ((forward || left || right) && mc.player.horizontalCollision) jump = true;
        }

        keyW = forward;
        keyS = back;
        keyA = left;
        keyD = right;
        keyJump = jump;
        keySprint = forward && onGround;
        event.setDirectional(forward, back, left, right, false, keySprint, jump);
    }

    private boolean safe(double dirX, double dirZ) {
        Vec3d pos = mc.player.getEntityPos().add(dirX * 0.8, 0, dirZ * 0.8);
        BlockPos feet = BlockPos.ofFloored(pos.x, pos.y + 0.01, pos.z);
        for (int i = 0; i <= 4; i++) {
            BlockPos below = feet.down(i);
            BlockState state = mc.world.getBlockState(below);
            if (state.isOf(Blocks.LAVA) || state.isOf(Blocks.FIRE) || state.isOf(Blocks.MAGMA_BLOCK)) return false;
            if (i > 0 && !state.getCollisionShape(mc.world, below).isEmpty()) return true;
        }
        return false;
    }

    @EventHandler
    public void onMouseRotation(MouseRotationEvent event) {
        if (playing && viewAngle != null) {
            viewAngle.setYaw(viewAngle.getYaw() + event.getCursorDeltaX() * 0.15f);
            viewAngle.setPitch(MathHelper.clamp(viewAngle.getPitch() + event.getCursorDeltaY() * 0.15f, -90f, 90f));
            event.setCursorDeltaX(0f);
            event.setCursorDeltaY(0f);
        }
        if (!playing || mc.player == null || target == null) {
            aim.reset();
            return;
        }
        Vec3d eyes = mc.player.getEyePos();
        Box box = target.getBoundingBox();
        Vec3d center = box.getCenter();
        switch (look) {
            case DOWN -> {
                Vec3d feet = mc.player.getEntityPos();
                Vec3d toward = new Vec3d(center.x - feet.x, 0, center.z - feet.z);
                Vec3d flat = toward.lengthSquared() < 1.44 ? Vec3d.fromPolar(0f, mc.player.getYaw()) : toward.normalize();
                double eyeHeight = mc.player.getEyeY() - mc.player.getY();
                Vec3d point = feet.add(flat.multiply(eyeHeight / Math.tan(Math.toRadians(throwPitch))));
                aim.apply(event, eyes, point, point, "down", aimSpeed.getValue() * 0.9f, humanize.getValue(), false, 6f, 1f);
            }
            case ABOVE_TARGET -> {
                Vec3d point = new Vec3d(center.x, target.getY() + elytraHeight.getValue() + 8.0, center.z);
                aim.apply(event, eyes, point, point, "climb", aimSpeed.getValue(), humanize.getValue(), false, 10f, 0.8f);
            }
            default -> {
                Vec3d point = !mc.player.isOnGround() || distanceToTarget() < 1.2 ? nearestToLook(eyes, box)
                        : new Vec3d(center.x, box.minY + (box.maxY - box.minY) * 0.6, center.z);
                Vec3d lookVec = Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw());
                Box core = box.contract(0.15, 0.4, 0.15);
                boolean settled = core.raycast(eyes, eyes.add(lookVec.multiply(16.0))).isPresent();
                aim.apply(event, eyes, point, center, target, aimSpeed.getValue(), humanize.getValue(), settled,
                        BotAim.angularSize(eyes, box), aimPrecision());
            }
        }
    }

    private float aimPrecision() {
        if (mc.player.isGliding()) return 1f;
        if (!mc.player.isOnGround()) {
            if (mc.player.getVelocity().y >= 0) return 0.2f;
            return fallen() >= minFall.getValue() - 1.0 ? 1f : 0.45f;
        }
        if (distanceToTarget() > 6.0) return 0.45f;
        return mc.player.getAttackCooldownProgress(0.5f) < 0.7f ? 0.3f : 1f;
    }

    private Vec3d nearestToLook(Vec3d eyes, Box box) {
        Vec3d along = eyes.add(Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw()).multiply(eyes.distanceTo(box.getCenter())));
        Box core = box.contract(0.12, 0.25, 0.12);
        return new Vec3d(MathHelper.clamp(along.x, core.minX, core.maxX), MathHelper.clamp(along.y, core.minY, core.maxY),
                MathHelper.clamp(along.z, core.minZ, core.maxZ));
    }

    @EventHandler
    public void onCamera(CameraEvent event) {
        if (playing && viewAngle != null) {
            event.setAngle(viewAngle);
            event.cancel();
        }
    }

    private boolean canPlay() {
        if (!isState() || mc.player == null || mc.world == null || mc.interactionManager == null) return false;
        if (mc.currentScreen != null || mc.getOverlay() != null || !mc.player.isAlive()) return false;
        int key = playKey.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN || key == -1) {
            if (!warnedNoKey) {
                warnedNoKey = true;
                LbChat.chat("MaceBot: set a Play Key in its settings, then hold it to let the bot fight.");
            }
            return false;
        }
        long handle = mc.getWindow().getHandle();
        if (playKey.getType() == 0) return GLFW.glfwGetMouseButton(handle, key) == GLFW.GLFW_PRESS;
        if (key >= 1000) return GLFW.glfwGetMouseButton(handle, key - 1000) == GLFW.GLFW_PRESS;
        return GLFW.glfwGetKey(handle, key) == GLFW.GLFW_PRESS;
    }

    private void startPlaying() {
        if (freeView.isValue()) {
            savedPerspective = mc.options.getPerspective();
            if (savedPerspective.isFirstPerson()) mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            viewAngle = new Angle(mc.player.getYaw(), mc.player.getPitch());
        }
        paused.clear();
        List<String> risky = new ArrayList<>();
        Initialization init = Initialization.getInstance();
        ModuleRepository repository = init == null || init.getManager() == null ? null : init.getManager().getModuleRepository();
        if (repository != null) {
            for (ModuleStructure module : repository.modules()) {
                if (module == this || !module.isState()) continue;
                if (!PvPBot.RISKY.contains(module.getName()) && !module.getName().equals("PvPBot")) continue;
                if (safeMode.isValue()) {
                    module.setState(false);
                    paused.add(module);
                }
                risky.add(module.getName());
            }
        }
        if (!risky.isEmpty()) {
            LbChat.chat(safeMode.isValue()
                    ? "MaceBot Safe Mode paused: " + String.join(", ", risky)
                    : "§eMaceBot: these are on and can get you kicked: " + String.join(", ", risky));
        }
    }

    private void stopPlaying() {
        recorder.stop();
        if (savedPerspective != null) {
            mc.options.setPerspective(savedPerspective);
            savedPerspective = null;
        }
        viewAngle = null;
        holdUse(false);
        KeyBinding.updatePressedStates();
        for (ModuleStructure module : paused) if (!module.isState()) module.setState(true);
        paused.clear();
        reset();
    }

    private PlayerEntity pickTarget() {
        double range = engageRange.getValue();
        if (target != null && valid(target) && mc.player.distanceTo(target) <= range + 2.0) return target;
        PlayerEntity best = null;
        double bestDistance = range;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (!valid(player)) continue;
            double distance = mc.player.distanceTo(player);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = player;
            }
        }
        return best;
    }

    private boolean valid(PlayerEntity player) {
        return player != mc.player && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && !player.isCreative() && !FriendUtils.isFriend(player);
    }

    @EventHandler
    public void onDraw(DrawEvent event) {
        if (!overlay.isValue() || mc.player == null || HudKit.hud() == null) return;
        float a = 1f, x = 8f, y = 64f, w = 158f;
        List<String> lines = new ArrayList<>();
        lines.add("Stage  " + (playing ? stage.name() : "waiting for Play Key"));
        if (target != null) {
            lines.add(String.format("Target  %s  %.1fm  %.1f above", target.getName().getString(), distanceToTarget(),
                    mc.player.getY() - target.getY()));
        } else {
            lines.add("Target  -");
        }
        lines.add(String.format("Fall  %.1f   Attack %d%%   HP %.1f", Math.max(0.0, fallen()),
                Math.round(mc.player.getAttackCooldownProgress(0f) * 100), health()));
        long age = (System.currentTimeMillis() - lastActionTime) / 100;
        lines.add("Last  " + lastAction + (lastActionTime == 0 ? "" : String.format("  %.1fs", age / 10f)));
        if (!holdReason.isEmpty()) lines.add("Waiting  " + holdReason);
        if (recorder.lastSaved() != null) lines.add("Log  " + recorder.lastSaved());
        List<String> warnings = new ArrayList<>(PacketGuard.recent());
        float h = HudKit.HEADER + (lines.size() + warnings.size()) * HudKit.ROW + 4f;
        HudKit.panel(x, y, w, h, a);
        HudKit.header(x, y, w, "MaceBot", playing ? "playing" : "ready", a);
        float row = 0f;
        for (String line : lines) {
            float cy = HudKit.rowY(y, row) + HudKit.ROW / 2f;
            HudKit.draw(HudKit.ellipsize(line, HudKit.SMALL, w - HudKit.PAD * 2f), x + HudKit.PAD, HudKit.ty(cy, HudKit.SMALL), HudKit.SMALL, HudKit.text(a));
            row += HudKit.ROW;
        }
        for (String warning : warnings) {
            float cy = HudKit.rowY(y, row) + HudKit.ROW / 2f;
            HudKit.draw(HudKit.ellipsize("! " + warning, HudKit.SMALL, w - HudKit.PAD * 2f), x + HudKit.PAD, HudKit.ty(cy, HudKit.SMALL), HudKit.SMALL, 0xFFFF6B6B);
            row += HudKit.ROW;
        }
    }

    private float health() {
        return mc.player.getHealth() + mc.player.getAbsorptionAmount();
    }

    private double distanceToTarget() {
        return CrystalPlanner.boxDistance(mc.player.getEyePos(), target.getBoundingBox());
    }

    private double horizontalDistance() {
        return Math.hypot(target.getX() - mc.player.getX(), target.getZ() - mc.player.getZ());
    }

    private int ticksUntilDown() {
        double y = mc.player.getY(), vy = mc.player.getVelocity().y, top = target.getBoundingBox().maxY;
        for (int i = 1; i <= 40; i++) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            if (y <= top) return i;
        }
        return 40;
    }

    private double feetAboveGround() {
        BlockPos pos = mc.player.getBlockPos();
        for (int i = 0; i <= 4; i++) {
            BlockPos below = pos.down(i);
            if (!mc.world.getBlockState(below).getCollisionShape(mc.world, below).isEmpty()) {
                return mc.player.getY() - (below.getY() + 1);
            }
        }
        return 99;
    }

    private double groundBelow() {
        double feet = mc.player.getY();
        double headGap = feet - target.getBoundingBox().maxY;
        BlockPos pos = mc.player.getBlockPos();
        for (int i = 0; i <= 6; i++) {
            BlockPos below = pos.down(i);
            if (!mc.world.getBlockState(below).getCollisionShape(mc.world, below).isEmpty()) {
                return Math.min(headGap < 0 ? 99 : headGap, feet - (below.getY() + 1));
            }
        }
        return headGap < 0 ? 99 : headGap;
    }

    private net.minecraft.entity.Entity crosshairEntity() {
        return mc.crosshairTarget instanceof EntityHitResult hit ? hit.getEntity() : null;
    }

    private boolean holdsMace() {
        return mc.player.getMainHandStack().isOf(Items.MACE);
    }

    private boolean attackAllowed() {
        return ((MinecraftClientClickAccessor) mc).amberware$getAttackCooldown() <= 0 && !mc.options.useKey.isPressed();
    }

    private int slot(Predicate<ItemStack> test) {
        for (int i = 0; i < 9; i++) if (test.test(mc.player.getInventory().getStack(i))) return i;
        return -1;
    }

    private void holdUse(boolean hold) {
        if (hold == holdingUse) return;
        holdingUse = hold;
        mc.options.useKey.setPressed(hold);
    }

    private void act(String action) {
        lastAction = action;
        lastActionTime = System.currentTimeMillis();
    }

    private static int pending(KeyBinding key) {
        return ((KeyBindingClickAccessor) key).amberware$getTimesPressed();
    }

    private void attack(String label) {
        click(mc.options.attackKey, label);
        lastAttackTick = tick;
    }

    private void click(KeyBinding key, String action) {
        if (key == mc.options.attackKey) recorder.click(action, false);
        KeyBindingClickAccessor accessor = (KeyBindingClickAccessor) key;
        accessor.amberware$setTimesPressed(accessor.amberware$getTimesPressed() + 1);
        act(action);
    }
}
