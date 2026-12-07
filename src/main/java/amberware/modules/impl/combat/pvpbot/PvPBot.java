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
import amberware.modules.impl.combat.aura.Angle;
import amberware.mixin.MinecraftClientClickAccessor;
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
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class PvPBot extends ModuleStructure {
    private static PvPBot instance;

    static final Set<String> RISKY = Set.of(
            "Hitbox", "Reach", "Criticals", "KeepSprint", "SuperKnockback", "Velocity", "TickBase", "Backtrack",
            "Speed", "Fly", "Sprint", "Strafe", "NoSlow", "InventoryMove", "Step", "Spider", "LongJump", "HighJump",
            "NoWeb", "SafeWalk", "NoPush", "TargetStrafe", "Aura", "TriggerBot", "AimAssist", "AutoCrystal",
            "AutoAnchor", "AutoTotem", "JumpReset", "WTap", "MaceTarget", "Scaffold", "FakeLag");

    static final Item[] WEAPONS = {
            Items.NETHERITE_SWORD, Items.DIAMOND_SWORD, Items.IRON_SWORD, Items.STONE_SWORD, Items.GOLDEN_SWORD, Items.WOODEN_SWORD,
            Items.NETHERITE_AXE, Items.DIAMOND_AXE, Items.IRON_AXE, Items.STONE_AXE, Items.GOLDEN_AXE, Items.WOODEN_AXE
    };
    private static final Item[] AXES = {
            Items.NETHERITE_AXE, Items.DIAMOND_AXE, Items.IRON_AXE, Items.STONE_AXE, Items.GOLDEN_AXE, Items.WOODEN_AXE
    };

    enum Mode { IDLE, FIGHT, BLOCK, AXE, CRYSTAL, TOTEM, HEAL, WEB, UTILITY, RANGED, RETREAT }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown below")
            .value("General", "Fight", "Tactics", "Movement", "Crystals", "Survival", "Debug").selected("General");

    private final BindSetting playKey = new BindSetting("Play Key", "Hold this key (or a side mouse button) to let the bot fight. Not your attack/use button")
            .visible(() -> page.isSelected("General"));
    private final SliderSettings engageRange = new SliderSettings("Engage Range", "How far away it goes after enemies")
            .range(4.0f, 32.0f).setValue(12.0f).visible(() -> page.isSelected("General"));
    private final BooleanSetting safeMode = new BooleanSetting("Safe Mode",
            "Pauses modules Grim can catch (Hitbox, Criticals, Velocity, KeepSprint, AutoTotem...) while the bot plays, then turns them back on")
            .setValue(true).visible(() -> page.isSelected("General"));
    private final BooleanSetting freeView = new BooleanSetting("Free View",
            "While you hold the Play Key the camera goes to third person and your mouse looks around freely; the bot still aims on its own")
            .setValue(true).visible(() -> page.isSelected("General"));
    private final BooleanSetting knockbackSafety = new BooleanSetting("Knockback Safety",
            "Takes every hit's full knockback (no keys for a moment) so Matrix doesn't kick for vel.expect. Off on servers "
                    + "without Matrix: it keeps W into hits like a normal player (less knockback, crit jumps right away)")
            .setValue(true).visible(() -> page.isSelected("General"));
    final SliderSettings aimSpeed = new SliderSettings("Aim Speed", "How fast it moves your mouse")
            .range(1.0f, 10.0f).setValue(6.0f).visible(() -> page.isSelected("General"));
    final SliderSettings humanize = new SliderSettings("Humanize",
            "Reaction time, imperfect tracking, overshoots, varied click timing. Keep it high on Matrix/Vulcan. 0 = robot")
            .range(0.0f, 1.0f).setValue(0.7f).visible(() -> page.isSelected("General"));

    final SliderSettings hitCooldown = new SliderSettings("Hit Cooldown", "How charged your attack must be before it hits (crits and sprint knockback need over 0.9)")
            .range(0.91f, 1.0f).setValue(0.91f).visible(() -> page.isSelected("Fight"));
    private final SelectSetting comboStyle = new SelectSetting("Fight Style",
            "Smart = measures how far your sprint hits really push this opponent: knockback combos if they fly back, "
                    + "jump crits (1.5x damage) if they soak it up and just trade. Or force one of them")
            .value("Smart", "Knockback only", "Crits only").selected("Smart").visible(() -> page.isSelected("Fight"));
    private final SelectSetting displacement = new SelectSetting("KB Displacement",
            "Flicks away just before a hit so they fly where you looked: Smart = only into lava, drops and walls, "
                    + "Always = every hit angled, Off")
            .value("Smart", "Always", "Off").selected("Smart").visible(() -> page.isSelected("Fight"));
    private final SliderSettings displaceAngle = new SliderSettings("Displace Angle",
            "How far it flicks away (degrees). Big angles can get flagged by strict anti-cheats (Matrix)")
            .range(10.0f, 60.0f).setValue(35.0f).visible(() -> page.isSelected("Fight") && !displacement.isSelected("Off"));
    private final BooleanSetting axeShields = new BooleanSetting("Axe Shields", "Swaps to an axe to disable their shield when they block")
            .setValue(true).visible(() -> page.isSelected("Fight"));
    private final BooleanSetting useShield = new BooleanSetting("Use Shield", "Blocks with your offhand shield while your attack recharges")
            .setValue(true).visible(() -> page.isSelected("Fight"));
    private final BooleanSetting humanClicks = new BooleanSetting("Human Clicks",
            "Clicks like a person, not a triggerbot: a varying reaction after the crosshair lands on them, clicks at air "
                    + "while they're out of reach, and now and then a swing that misses")
            .setValue(true).visible(() -> page.isSelected("Fight"));
    private final SliderSettings missChance = new SliderSettings("Miss Chance",
            "Percent of hits that come a moment too early and miss (each one costs that hit)")
            .range(0.0f, 25.0f).setValue(6.0f).visible(() -> page.isSelected("Fight") && humanClicks.isValue());
    private final SliderSettings airClicks = new SliderSettings("Air Clicks",
            "How much it clicks at air while they're out of reach. A click restarts your charge, so it only does it "
                    + "when that delays your next hit by at most a tick or two (0 = never)")
            .range(0.0f, 1.0f).setValue(0.5f).visible(() -> page.isSelected("Fight") && humanClicks.isValue());
    private final BooleanSetting mlsac = new BooleanSetting("MLSAC Mode",
            "For servers with the MLSAC AI anticheat: aims, clicks and moves closer to a recorded real player (lower aim, "
                    + "more tracking, hand tremor, uneven rhythm, closer hits, early hits, hops). Weaker, and its Pro model "
                    + "still scores it high, so leave it off elsewhere")
            .setValue(false).visible(() -> page.isSelected("Fight"));

    final SelectSetting cobwebs = new SelectSetting("Cobwebs",
            "Smart = webs them (stuck, they can't move, jump, crit or wind-charge away while you crit them), breaks their "
                    + "combos, holds off a second enemy, and gets you out of webs with a sword, shears or water. "
                    + "Escape only = just gets you out")
            .value("Smart", "Escape only", "Off").selected("Smart").visible(() -> page.isSelected("Tactics"));
    final BooleanSetting lavaBuckets = new BooleanSetting("Lava",
            "Pours lava under them from a few blocks away and takes it back before it spreads (not in the nether)")
            .setValue(true).visible(() -> page.isSelected("Tactics"));
    final BooleanSetting waterBuckets = new BooleanSetting("Water Bucket",
            "Puts out fire, gets you out of lava and webs, water MLGs big falls, and takes the water back after")
            .setValue(true).visible(() -> page.isSelected("Tactics"));
    final BooleanSetting rangedWeapons = new BooleanSetting("Bow & Crossbow",
            "Shoots them while they're far, up high, running or stuck in a web, leading their movement and the arrow's "
                    + "drop. Keeps a crossbow loaded for an opening shot")
            .setValue(true).visible(() -> page.isSelected("Tactics"));
    final BooleanSetting blockArrows = new BooleanSetting("Block Arrows",
            "Raises your offhand shield towards someone drawing a bow at you from range")
            .setValue(true).visible(() -> page.isSelected("Tactics"));
    final BooleanSetting maceDefense = new BooleanSetting("Mace Defense",
            "Sees mace players coming down at you: shield up towards them in time (a mace can't break it), otherwise "
                    + "steps out from under them and hits them first")
            .setValue(true).visible(() -> page.isSelected("Tactics"));
    final BooleanSetting escapePearls = new BooleanSetting("Escape Pearls",
            "Pearls out of a fight it can't win (outnumbered and low) to safe ground away from everyone")
            .setValue(true).visible(() -> page.isSelected("Tactics"));
    final BooleanSetting potions = new BooleanSetting("Potions",
            "Throws healing splash potions at your feet when low, drinks strength and speed before a fight, and fire "
                    + "resistance when burning without water")
            .setValue(true).visible(() -> page.isSelected("Tactics"));
    final BooleanSetting teamfights = new BooleanSetting("Teamfights",
            "Against several enemies: picks the best target (low, stuck, the one hitting you), keeps them in front of "
                    + "you instead of on two sides, webs the second one walking in, backs off when outnumbered and low")
            .setValue(true).visible(() -> page.isSelected("Tactics"));
    final SliderSettings outnumberedHealth = new SliderSettings("Outnumbered Retreat",
            "Health (with absorption) at which it backs off or pearls out from two or more enemies")
            .range(0.0f, 20.0f).setValue(10.0f).visible(() -> page.isSelected("Tactics") && teamfights.isValue());

    private final BooleanSetting wTap = new BooleanSetting("W-Tap", "Lets go of W for one tick after a hit to reset sprint")
            .setValue(true).visible(() -> page.isSelected("Movement"));
    private final SliderSettings wTapTicks = new SliderSettings("W-Tap Ticks", "How long W is released")
            .range(1, 3).setValue(1).visible(() -> page.isSelected("Movement") && wTap.isValue());
    private final BooleanSetting sTap = new BooleanSetting("S-Tap", "1.8 style: steps back briefly after a hit when they are very close")
            .setValue(false).visible(() -> page.isSelected("Movement"));
    private final BooleanSetting spacing = new BooleanSetting("Spacing",
            "Lets go of W when you're right inside them and your attack isn't charged, so you don't run through them")
            .setValue(true).visible(() -> page.isSelected("Movement"));
    private final SelectSetting strafe = new SelectSetting("Strafe", "Circle = keeps going around them, ADAD = switches sides quickly")
            .value("Off", "Circle", "ADAD").selected("ADAD").visible(() -> page.isSelected("Movement"));
    private final BooleanSetting jumpReset = new BooleanSetting("Jump Reset (kick risk)",
            "Sometimes jumps right when you get hit to take less knockback. Matrix flags this as Velocity, keep it off there")
            .setValue(false).visible(() -> page.isSelected("Movement"));
    private final SliderSettings jumpResetChance = new SliderSettings("Jump Reset Chance", "How often it tries a jump reset when hit")
            .range(0.0f, 1.0f).setValue(0.4f).visible(() -> page.isSelected("Movement") && jumpReset.isValue());
    private final BooleanSetting humanMovement = new BooleanSetting("Human Movement",
            "Moves and looks like a person (tuned to a recorded real player): the head follows them loosely and "
                    + "sloppily with quick real flicks instead of locking on, strafes less and in longer stretches, "
                    + "doesn't keep perfect spacing, uneven W-taps and crit jumps, hops now and then")
            .setValue(true).visible(() -> page.isSelected("Movement"));
    private final BooleanSetting avoidEdges = new BooleanSetting("Avoid Edges", "Won't walk off drops or into lava, fire or cobwebs")
            .setValue(true).visible(() -> page.isSelected("Movement"));

    private final BooleanSetting crystals = new BooleanSetting("Crystals", "Places and hits crystals when they stand near obsidian")
            .setValue(true).visible(() -> page.isSelected("Crystals"));
    private final SliderSettings minCrystalDamage = new SliderSettings("Min Crystal Damage", "Least damage a crystal must do to them")
            .range(1.0f, 20.0f).setValue(6.0f).visible(() -> page.isSelected("Crystals") && crystals.isValue());
    private final SliderSettings maxSelfDamage = new SliderSettings("Max Self Damage", "Most damage a crystal may do to you")
            .range(0.0f, 20.0f).setValue(7.0f).visible(() -> page.isSelected("Crystals") && crystals.isValue());

    private final SelectSetting offhandTotem = new SelectSetting("Offhand Totem",
            "Puts a hotbar totem in your offhand with the swap-hands key. Always, only when low, or never")
            .value("Always", "When Low", "Off").selected("Always").visible(() -> page.isSelected("Survival"));
    private final SliderSettings totemHealth = new SliderSettings("Totem Health", "Health (with absorption) at which When Low grabs a totem")
            .range(2.0f, 20.0f).setValue(12.0f).visible(() -> page.isSelected("Survival") && offhandTotem.isSelected("When Low"));
    private final BooleanSetting eatGapples = new BooleanSetting("Eat Gapples", "Eats golden apples from the hotbar when you are low")
            .setValue(true).visible(() -> page.isSelected("Survival"));
    final SliderSettings eatHealth = new SliderSettings("Eat Health", "Health (with absorption) at which it eats")
            .range(2.0f, 20.0f).setValue(11.0f).visible(() -> page.isSelected("Survival") && eatGapples.isValue());
    private final SliderSettings eatDistance = new SliderSettings("Eat Distance",
            "Only eats while they're at least this far away; with them close, fighting back is safer (unless you're about to die)")
            .range(3.0f, 14.0f).setValue(7.0f).visible(() -> page.isSelected("Survival") && eatGapples.isValue());
    private final SliderSettings retreatHealth = new SliderSettings("Retreat Health",
            "Below this health it eats even with them right next to you (otherwise it fights back first)")
            .range(0.0f, 20.0f).setValue(7.0f).visible(() -> page.isSelected("Survival"));

    private final BooleanSetting overlay = new BooleanSetting("Debug Overlay", "Shows what the bot is doing and thinking")
            .setValue(true).visible(() -> page.isSelected("Debug"));
    private final BooleanSetting watchdog = new BooleanSetting("Packet Watchdog",
            "Warns in chat when anything sends packets in an order Grim kicks for (works even while the bot isn't playing)")
            .setValue(true).visible(() -> page.isSelected("Debug"));

    final BotAim aim = new BotAim();
    private final CrystalPlanner planner = new CrystalPlanner();
    final TargetTracker tracker = new TargetTracker();
    final Enemies enemies = new Enemies();
    final Tactics tactics = new Tactics(this, enemies);
    private final HumanKeys keys = new HumanKeys();
    private final List<ModuleStructure> paused = new ArrayList<>();

    private boolean playing, warnedNoKey, holdingUse, holdingAttack;
    Mode mode = Mode.IDLE;
    PlayerEntity target;
    private Vec3d fixedAim;
    private Entity aimEntity;
    private BlockPos placeBase;
    private boolean wantJump, dropSprint;
    private int wTapLeft, sTapLeft, placeWait, groundReadyTicks, sprintWaitTicks, strafeTicks;
    private boolean strafeLeft = true, strafePause, favorLeft;
    int tick;
    private int critUntil, lastHitTick = -100;
    private Vec3d hitTargetPos, hitDirection;
    private int hitConfirmedTick = -1;
    private int onTargetTicks, dwellNeeded = 1;
    private float hitThreshold = 0.93f;
    private int readyTicks, reactionTicks = 1, lastAirClickTick = -100, critJumpAt = 7, airClickGap = 8;
    private float hitReach = 3.0f;
    private int lateTicks, chargedTicks;
    private boolean backOffThisHit = true, skipCritJump;
    private boolean missPlanned;
    private Object dwellKey;
    private int lastHurtTime, jumpResetAt = -1, knockbackUntil = -1;
    private int dispPhase, dispStartTick;
    private float dispYaw;
    int ourCombo, theirCombo;
    private int lastTargetHurt, dodgeUntil;
    private Vec3d confirmPos;
    private final double[] kbSamples = new double[4];
    private int kbCount, kbHead, kbSampleAt = -1, critsSinceSample;
    private Vec3d kbSamplePos, kbSampleDir;
    private boolean lastClickSprint;
    private PlayerEntity sampledTarget;
    private int tradeCount, lastLandedTick = -100;
    private int theirCrits;
    private final FightRecorder recorder = new FightRecorder("fight");
    private final FightRecorder legitRecorder = new FightRecorder("legit");
    private PlayerEntity legitTarget;
    private int legitTick, legitLastClick;
    private String holdReason = "";
    private String lastAction = "-";
    private long lastActionTime;
    private boolean keyW, keyA, keyS, keyD, keyJump, keySprint;
    private boolean wantW;
    private double myGroundY = Double.NaN, theirGroundY = Double.NaN;
    private Entity groundTarget;
    private Perspective savedPerspective;
    private Angle viewAngle;
    private int headWaitUntil, headBlockedUntil, headLookTicks, tacticStrafeTicks, weaveTicks;
    private boolean tacticStrafeLeft, weaveLeft;

    public PvPBot() {
        super("PvPBot", "Fights for you while you hold its Play Key, using only your keys and mouse", ModuleCategory.COMBAT);
        instance = this;
        settings(page, playKey, engageRange, safeMode, freeView, knockbackSafety, aimSpeed, humanize,
                hitCooldown, comboStyle, displacement, displaceAngle, axeShields, useShield, humanClicks, missChance, airClicks, mlsac,
                cobwebs, lavaBuckets, waterBuckets, rangedWeapons, blockArrows, maceDefense, escapePearls, potions,
                teamfights, outnumberedHealth,
                wTap, spacing, strafe, jumpReset, jumpResetChance, humanMovement, avoidEdges,
                crystals, minCrystalDamage, maxSelfDamage,
                offhandTotem, totemHealth, eatGapples, eatHealth, eatDistance, retreatHealth,
                overlay, watchdog);
    }

    public static PvPBot getInstance() {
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
        PacketGuard.setEnabled(false);
    }

    private void reset() {
        playing = false;
        mode = Mode.IDLE;
        target = null;
        fixedAim = null;
        aimEntity = null;
        placeBase = null;
        wantJump = dropSprint = false;
        wTapLeft = sTapLeft = placeWait = groundReadyTicks = sprintWaitTicks = 0;
        critUntil = 0;
        hitTargetPos = null;
        hitConfirmedTick = -1;
        onTargetTicks = 0;
        dispPhase = 0;
        ourCombo = theirCombo = 0;
        dodgeUntil = 0;
        tradeCount = 0;
        theirCrits = 0;
        lastLandedTick = -100;
        dwellKey = null;
        hitThreshold = hitCooldown.getValue();
        dwellNeeded = 0;
        readyTicks = 0;
        reactionTicks = 1;
        missPlanned = false;
        aim.reset();
        keys.reset();
        myGroundY = theirGroundY = Double.NaN;
        groundTarget = null;
        tracker.update(null);
        tactics.reset();
        enemies.reset();
        holdAttack(false);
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
        } else if (!event.isSend() && !playing && event.getPacket() instanceof GameMessageS2CPacket message) {
            String text = message.content().getString();
            if (FightRecorder.isAlert(text)) legitRecorder.note(text);
        }
    }

    public void queueClicks() {
        decide();
        holdAttack(playing && tactics.attackHeld);
        if (playing) {
            recorder.tick(target, target == null ? 0 : distanceToTarget(), mc.player.getAttackCooldownProgress(0.5f),
                    target != null && crosshairEntity() == target, mode.name(), keyW, keyA, keyS, keyD, keyJump, keySprint,
                    holdReason.isEmpty() ? tactics.state.replace(',', ';') : holdReason, critMode());
        } else {
            recordLegit();
        }
    }

    private void recordLegit() {
        if (mc.player == null || mc.world == null) return;
        legitTick++;
        int clicks = pending(mc.options.attackKey);
        Entity looked = crosshairEntity();
        if (clicks > 0 && looked instanceof PlayerEntity player && valid(player)) legitTarget = player;
        if (clicks > 0) legitLastClick = legitTick;
        if (legitTarget != null && (!valid(legitTarget) || mc.player.distanceTo(legitTarget) > 16
                || legitTick - legitLastClick > 100)) {
            legitTarget = null;
        }
        if (legitTarget == null && !legitRecorder.active()) return;
        if (clicks > 0 && legitTarget != null) legitRecorder.click(looked == legitTarget ? "hit" : "air click", false);
        legitRecorder.tick(legitTarget,
                legitTarget == null ? 0 : CrystalPlanner.boxDistance(mc.player.getEyePos(), legitTarget.getBoundingBox()),
                mc.player.getAttackCooldownProgress(0.5f), legitTarget != null && looked == legitTarget, "LEGIT",
                mc.options.forwardKey.isPressed(), mc.options.leftKey.isPressed(), mc.options.backKey.isPressed(),
                mc.options.rightKey.isPressed(), mc.options.jumpKey.isPressed(), mc.options.sprintKey.isPressed(), "", false);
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
        aim.setHumanModel(mlsac.isValue());
        aim.setNatural(humanMovement.isValue() && !mlsac.isValue());
        aim.setTickCap(humanMovement.isValue() ? 85f : 70f, humanMovement.isValue() ? 35f : 50f);
        enemies.update(64.0, this::valid);
        tactics.beginTick();
        target = pickTarget();
        tracker.update(target);
        tactics.targetKnown(target);
        fixedAim = null;
        aimEntity = null;
        wantJump = false;
        dropSprint = false;

        if (mc.player.isUsingItem()) {
            holdReason = "using-item";
            continueUsing();
            return;
        }
        holdUse(false);

        if (pending(mc.options.attackKey) > 0 || pending(mc.options.useKey) > 0 || pending(mc.options.swapHandsKey) > 0) {
            holdReason = "your-click-pending";
            return;
        }
        for (KeyBinding key : mc.options.hotbarKeys) {
            if (pending(key) > 0) {
                holdReason = "hotbar-pending";
                return;
            }
        }

        if (totemStep()) return;
        if (tactics.maceDefense()) return;
        if (tactics.survival()) return;
        if (healStep()) return;
        if (target == null) {
            mode = Mode.IDLE;
            tactics.idle();
            return;
        }
        if (tactics.offense()) return;
        if (axeStep()) return;
        if (crystals.isValue() && crystalStep()) return;
        swordStep();
    }

    private void continueUsing() {
        ItemStack using = mc.player.getActiveItem();
        boolean shield = using.isOf(Items.SHIELD);
        if (tactics.mustStopUsing(shield, desperate() && using.get(DataComponentTypes.CONSUMABLE) != null)) {
            holdReason = "interrupted";
            if (using.isOf(Items.BOW)) tactics.cancelDraw();
            else holdUse(false);
            return;
        }
        if (shield) {
            boolean keep = tactics.keepShield() || shouldBlock();
            mode = keep ? Mode.BLOCK : Mode.FIGHT;
            holdUse(keep);
            return;
        }
        if (using.isOf(Items.BOW)) {
            tactics.bowTick();
        } else if (using.isOf(Items.CROSSBOW)) {
            tactics.crossbowTick();
        } else if (using.get(DataComponentTypes.CONSUMABLE) != null) {
            boolean threatened = target != null && distanceToTarget() < 3.2 && !desperate()
                    && mc.player.getItemUseTimeLeft() > 8;
            if (threatened) {
                mode = Mode.FIGHT;
                holdUse(false);
                act("stopped eating");
                return;
            }
            mode = Mode.HEAL;
            holdUse(true);
        } else {
            holdUse(false);
        }
    }

    private boolean canPlay() {
        if (!isState() || mc.player == null || mc.world == null || mc.interactionManager == null) return false;
        if (mc.currentScreen != null || mc.getOverlay() != null || !mc.player.isAlive()) return false;
        int key = playKey.getKey();
        if (key == GLFW.GLFW_KEY_UNKNOWN || key == -1) {
            if (!warnedNoKey) {
                warnedNoKey = true;
                LbChat.chat("PvPBot: set a Play Key in its settings, then hold it to let the bot fight.");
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
        ModuleRepository repository = repository();
        if (repository != null) {
            for (ModuleStructure module : repository.modules()) {
                if (module == this || !module.isState() || !RISKY.contains(module.getName())) continue;
                if (safeMode.isValue()) {
                    module.setState(false);
                    paused.add(module);
                }
                risky.add(module.getName());
            }
        }
        if (!risky.isEmpty()) {
            LbChat.chat(safeMode.isValue()
                    ? "PvPBot Safe Mode paused: " + String.join(", ", risky)
                    : "§ePvPBot: these are on and can get you kicked: " + String.join(", ", risky));
        }
    }

    private void stopPlaying() {
        recorder.stop();
        String lava = tactics.leftoverLava();
        if (lava != null) LbChat.chat("\u00a7ePvPBot: your lava is still out at " + lava + ", it spreads");
        if (savedPerspective != null) {
            mc.options.setPerspective(savedPerspective);
            savedPerspective = null;
        }
        viewAngle = null;
        holdUse(false);
        holdAttack(false);
        KeyBinding.updatePressedStates();
        for (ModuleStructure module : paused) if (!module.isState()) module.setState(true);
        paused.clear();
        reset();
    }

    private static ModuleRepository repository() {
        Initialization init = Initialization.getInstance();
        return init == null || init.getManager() == null ? null : init.getManager().getModuleRepository();
    }

    private PlayerEntity pickTarget() {
        if (tactics.maceIncoming()) return tactics.threat.player();
        double range = engageRange.getValue();
        List<PlayerEntity> all = enemies.all();
        if (!teamfights.isValue() || all.size() < 2) {
            if (target != null && valid(target) && mc.player.distanceTo(target) <= range + 2.0) return target;
            PlayerEntity best = null;
            double bestDistance = range;
            for (PlayerEntity player : all) {
                double distance = mc.player.distanceTo(player);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = player;
                }
            }
            return best;
        }
        PlayerEntity best = null;
        double bestScore = Double.MAX_VALUE, currentScore = Double.MAX_VALUE;
        for (PlayerEntity player : all) {
            if (mc.player.distanceTo(player) > range + (player == target ? 2.0 : 0.0)) continue;
            double score = targetScore(player);
            if (player == target) currentScore = score;
            if (score < bestScore) {
                bestScore = score;
                best = player;
            }
        }
        if (currentScore < Double.MAX_VALUE && bestScore > currentScore - 1.5) return target;
        return best;
    }

    private double targetScore(PlayerEntity player) {
        double distance = CrystalPlanner.boxDistance(mc.player.getEyePos(), player.getBoundingBox());
        double score = distance;
        float health = player.getHealth() + player.getAbsorptionAmount();
        score -= MathHelper.clamp(20f - health, 0f, 20f) * 0.2;
        if (tactics.webbed(player)) score -= 1.5;
        if (distance < 4.5 && enemies.tracker(player).swungWithin(15)) score -= 1.0;
        if (player.isUsingItem() && player.getActiveItem().get(DataComponentTypes.CONSUMABLE) != null) score -= 1.0;
        if (player.isBlocking() && slotOf(AXES) < 0) score += 1.0;
        if (!mc.player.canSee(player)) score += 3.0;
        score += 0.4 * enemies.around(player, 4.0);
        return score;
    }

    boolean valid(PlayerEntity player) {
        return player != mc.player && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && !player.isCreative() && !FriendUtils.isFriend(player) && !player.isTeammate(mc.player);
    }

    private boolean totemStep() {
        if (offhandTotem.isSelected("Off") || mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return false;
        if (offhandTotem.isSelected("When Low") && health() > totemHealth.getValue()) return false;
        int slot = hotbarSlot(Items.TOTEM_OF_UNDYING);
        if (slot < 0) return false;
        mode = Mode.TOTEM;
        if (mc.player.getInventory().getSelectedSlot() != slot) {
            click(mc.options.hotbarKeys[slot], "select totem");
        } else {
            click(mc.options.swapHandsKey, "totem to offhand");
        }
        return true;
    }

    private boolean healStep() {
        if (health() > eatHealth.getValue() || tick < headWaitUntil) return false;
        if (tactics.splashHeal()) return true;
        if (!eatGapples.isValue()) return false;
        int slot = gappleSlot();
        if (slot < 0) return false;
        if (!desperate()) {
            if (target != null && targetHealth() <= 4f) return false;
            if (!tactics.roomToEat(eatDistance.getValue())) {
                if (!tactics.pinnedNearby(eatDistance.getValue())) return false;
                mode = Mode.HEAL;
                act("backing off to eat");
                return true;
            }
        }
        mode = Mode.HEAL;
        if (mc.player.getInventory().getSelectedSlot() != slot) {
            click(mc.options.hotbarKeys[slot], "select gapple");
            return true;
        }
        if (mc.player.getInventory().getStack(slot).get(DataComponentTypes.CONSUMABLE) == null) {
            if (mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                if (++headLookTicks > 12) {
                    headBlockedUntil = tick + 100;
                    headLookTicks = 0;
                    return false;
                }
                tactics.lookUp();
                return true;
            }
            headLookTicks = 0;
            click(mc.options.useKey, "golden head");
            headWaitUntil = tick + 40;
            return true;
        }
        if (!tactics.readyToUse()) return true;
        holdUse(true);
        act("eating");
        return true;
    }

    int gappleSlot() {
        int best = -1, bestRank = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            boolean head = Tactics.isGoldenHead(stack)
                    && (stack.get(DataComponentTypes.CONSUMABLE) != null || tick >= headBlockedUntil);
            int rank = stack.isOf(Items.ENCHANTED_GOLDEN_APPLE) ? 3 : head ? 2 : stack.isOf(Items.GOLDEN_APPLE) ? 1 : 0;
            if (rank > bestRank && !mc.player.getItemCooldownManager().isCoolingDown(stack)) {
                best = slot;
                bestRank = rank;
            }
        }
        return best;
    }

    private boolean axeStep() {
        if (!axeShields.isValue() || !target.isBlocking() || distanceToTarget() > 3.3) return false;
        int axe = slotOf(AXES);
        if (axe < 0) return false;
        mode = Mode.AXE;
        if (!mc.player.getMainHandStack().isIn(ItemTags.AXES)) {
            click(mc.options.hotbarKeys[axe], "axe for their shield");
            return true;
        }
        if (crosshairEntity() == target && attackAllowed()) {
            click(mc.options.attackKey, "shield break");
            afterHit(distanceToTarget());
        }
        return true;
    }

    private boolean shouldBlock() {
        if (!useShield.isValue() || !mc.player.getOffHandStack().isOf(Items.SHIELD) || target == null
                || mc.player.getItemCooldownManager().isCoolingDown(mc.player.getOffHandStack())) return false;
        float perTick = 1f / Math.max(1f, mc.player.getAttackCooldownProgressPerTick());
        return mc.player.getAttackCooldownProgress(0.5f) < hitCooldown.getValue() - perTick * 2f
                && distanceToTarget() < 3.6 && !target.isBlocking();
    }

    private boolean crystalStep() {
        Vec3d predicted = tracker.predict(pingTicks() + 2.0);
        EndCrystalEntity crystal = planner.bestCrystal(target, predicted, minCrystalDamage.getValue(), maxSelfDamage.getValue());
        if (crystal != null) {
            mode = Mode.CRYSTAL;
            aimEntity = crystal;
            fixedAim = crystal.getBoundingBox().getCenter();
            placeWait = 0;
            if (dwell(crystal, crosshairEntity() == crystal) && attackAllowed()) click(mc.options.attackKey, "break crystal");
            return true;
        }

        int crystalSlot = hotbarSlot(Items.END_CRYSTAL);
        boolean inHand = mc.player.getMainHandStack().isOf(Items.END_CRYSTAL) || mc.player.getOffHandStack().isOf(Items.END_CRYSTAL);
        if (!inHand && crystalSlot < 0) return false;

        if (placeWait > 0 && placeBase != null) {
            placeWait--;
            mode = Mode.CRYSTAL;
            fixedAim = new Vec3d(placeBase.getX() + 0.5, placeBase.getY() + 1.0, placeBase.getZ() + 0.5);
            return true;
        }

        CrystalPlanner.Plan plan = planner.bestPlace(target, predicted, minCrystalDamage.getValue(), maxSelfDamage.getValue());
        if (plan == null) return false;
        mode = Mode.CRYSTAL;
        fixedAim = plan.aimPoint();
        placeBase = plan.base();
        if (!inHand) {
            click(mc.options.hotbarKeys[crystalSlot], "select crystals");
            return true;
        }
        boolean onFace = mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(plan.base()) && hit.getSide() == Direction.UP;
        if (dwell(plan.base(), onFace) && !mc.interactionManager.isBreakingBlock() && !mc.options.attackKey.isPressed()) {
            click(mc.options.useKey, String.format("place crystal (%.0f dmg)", plan.targetDamage()));
            placeWait = 6;
        }
        return true;
    }

    private void swordStep() {
        mode = Mode.FIGHT;
        if (!holdsWeapon()) {
            int slot = slotOf(WEAPONS);
            if (slot >= 0) {
                click(mc.options.hotbarKeys[slot], "select sword");
                return;
            }
        }

        double distance = distanceToTarget();
        float cooldown = mc.player.getAttackCooldownProgress(0.5f);
        int ticksToReady = ticksToReady(cooldown);
        boolean onGround = mc.player.isOnGround();
        boolean falling = !onGround && mc.player.getVelocity().y < -0.04 && mc.player.fallDistance > 0;
        updateComboState();
        boolean crit = critMode() && !mc.player.isTouchingWater() && !mc.player.isClimbing()
                && !mc.player.isInLava() && !blockedAbove();

        if (shouldBlock() && tactics.safeToUse()) {
            mode = Mode.BLOCK;
            holdUse(true);
            act("shield up");
            return;
        }

        if (crit && !skipCritJump && onGround && distance <= 3.8 && ticksToReady >= 4 && ticksToReady <= critJumpAt) {
            wantJump = true;
        }

        if (dispPhase == 0 && !crit && !displacement.isSelected("Off") && ticksToReady >= 2 && ticksToReady <= 6
                && distance >= 1.5 && distance <= 3.6 && targetHealth() > 4f) {
            Float yaw = displacementYaw();
            if (yaw != null) {
                dispPhase = 1;
                dispYaw = yaw;
                dispStartTick = tick;
            }
        }
        if (dispPhase != 0 && tick - dispStartTick > 14) dispPhase = 0;
        if (dispPhase == 1) {
            holdReason = "displacing";
            return;
        }

        boolean race = distance <= 3.1 && (mlsac.isValue()
                ? !tracker.swungWithin(10) && tick - lastHitTick > 30
                : !inCombo() || theirCombo > 0);
        boolean onIt = crosshairEntity() == target;
        boolean dwelled;
        if (humanClicks.isValue()) {
            boolean closeEnough = !mlsac.isValue() || distance <= hitReach || race
                    || tracker.closingSpeed(mc.player.getEntityPos()) < -0.04;
            readyTicks = onIt ? readyTicks + 1 : 0;
            int wait = dispPhase == 2 ? 0 : race ? (reactionTicks >= 2 ? 1 : 0) : reactionTicks;
            chargedTicks = onIt && closeEnough && cooldown >= hitThreshold ? chargedTicks + 1 : 0;
            int late = dispPhase == 2 || race ? 0 : lateTicks;
            dwelled = readyTicks > wait && closeEnough && chargedTicks > late;
            if (cooldown >= hitThreshold && !onIt && plannedMiss(distance)) return;
            if (airClickStep(cooldown, distance)) return;
        } else {
            dwelled = dwell(target, onIt) || ((race || dispPhase == 2) && onIt);
        }
        if (cooldown < hitThreshold || !onIt || !dwelled || !attackAllowed()) {
            if (cooldown >= hitThreshold) {
                if (!onIt) holdReason = "not-on-target";
                else if (mlsac.isValue() && distance > hitReach && readyTicks == 0) holdReason = String.format("closer(%.1f)", hitReach);
                else if (!dwelled) holdReason = humanClicks.isValue() ? "reaction(" + readyTicks + "/" + reactionTicks + ")"
                        : "dwell(" + onTargetTicks + "/" + dwellNeeded + ")";
                else if (((MinecraftClientClickAccessor) mc).amberware$getAttackCooldown() > 0)
                    holdReason = "vanilla-attack-cd(" + ((MinecraftClientClickAccessor) mc).amberware$getAttackCooldown() + ")";
                else holdReason = "use-held";
            }
            groundReadyTicks = 0;
            sprintWaitTicks = 0;
            return;
        }

        if (crit) {
            double vy = mc.player.getVelocity().y;
            boolean aboutToFall = !onGround && !falling && vy < 0.12;
            boolean safeToWait = tracker.swungWithin(6);
            if (safeToWait && falling && mc.player.isSprinting() && groundReadyTicks < 1) {
                groundReadyTicks++;
                dropSprint = true;
                holdReason = "crit-drop-sprint";
                return;
            }
            if (safeToWait && aboutToFall && groundReadyTicks < 2) {
                groundReadyTicks++;
                holdReason = "crit-wait-fall";
                return;
            }
        } else if (!mc.player.isSprinting() && targetHealth() > 4f) {
            boolean sprintComing = keyW || wantW || tick < knockbackUntil + 2;
            if (sprintComing && !race && ++sprintWaitTicks < (tick < knockbackUntil + 2 ? 6 : 2)) {
                holdReason = "sprint-wait";
                return;
            }
        }

        boolean critHit = falling && !mc.player.isSprinting();
        boolean displaced = dispPhase == 2;
        dispPhase = 0;
        click(mc.options.attackKey, critHit ? "crit" : (mc.player.isSprinting() ? "sprint hit" : "hit"));
        if (displaced) act("displaced hit");
        groundReadyTicks = 0;
        sprintWaitTicks = 0;
        afterHit(distance);
    }

    private void updateComboState() {
        if (hitTargetPos == null) return;
        if (hitConfirmedTick < 0) {
            if (target.hurtTime > 0 && tick > lastHitTick) {
                hitConfirmedTick = tick;
                confirmPos = target.getEntityPos();
            } else if (tick - lastHitTick > 15) {
                hitTargetPos = null;
            }
            return;
        }
        if (tick - hitConfirmedTick < 6) return;
        if (pushedSince(confirmPos, hitDirection) < 0.25) critUntil = Math.max(critUntil, tick + 30);
        hitTargetPos = null;
        hitConfirmedTick = -1;
    }

    private boolean wallBehind(PlayerEntity player, Vec3d direction) {
        if (direction == null) return false;
        Vec3d pos = player.getEntityPos();
        for (double step = 0.4; step <= 1.0; step += 0.3) {
            BlockPos body = BlockPos.ofFloored(pos.x + direction.x * step, pos.y + 0.5, pos.z + direction.z * step);
            if (!mc.world.getBlockState(body).getCollisionShape(mc.world, body).isEmpty()) return true;
        }
        return false;
    }

    private double pushedSince(Vec3d from, Vec3d direction) {
        if (from == null) return 0;
        Vec3d moved = target.getEntityPos().subtract(from);
        if (direction == null) return Math.hypot(moved.x, moved.z);
        return moved.x * direction.x + moved.z * direction.z;
    }

    private boolean inCombo() {
        return ourCombo >= 1 && theirCombo == 0 && tick - lastLandedTick <= 25 && combosPossible();
    }

    private boolean combosPossible() {
        if (kbCount < 2) return true;
        double sum = 0;
        for (int i = 0; i < kbCount; i++) sum += kbSamples[i];
        return sum / kbCount >= 0.55;
    }

    boolean critMode() {
        if (comboStyle.isSelected("Crits only")) return true;
        if (target != null && !Double.isNaN(tactics.targetWebTop)) return true;
        if (comboStyle.isSelected("Knockback only")) return false;
        if (ourCombo >= 2 && theirCombo == 0) return false;
        return tick < critUntil || tanksKnockback();
    }

    private boolean tanksKnockback() {
        if (kbCount < 2) return false;
        double sum = 0;
        for (int i = 0; i < kbCount; i++) sum += kbSamples[i];
        if (sum / kbCount >= 0.5) return false;
        return critsSinceSample < 5;
    }

    void afterHit(double distance) {
        lastHitTick = tick;
        hitTargetPos = target.getEntityPos();
        hitConfirmedTick = -1;
        Vec3d away = target.getEntityPos().subtract(mc.player.getEntityPos());
        double length = Math.hypot(away.x, away.z);
        hitDirection = length < 1.0E-3 ? null : new Vec3d(away.x / length, 0, away.z / length);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float h = humanize.getValue();
        hitThreshold = Math.min(1f, hitCooldown.getValue() + random.nextFloat() * 0.02f * h);
        dwellNeeded = random.nextFloat() < 0.35f * h ? 1 : 0;
        onTargetTicks = 0;
        reactionTicks = rollReaction(random, h, mlsac.isValue());
        float lateRoll = random.nextFloat();
        lateTicks = !humanClicks.isValue() ? 0
                : Math.round((lateRoll < 0.4f ? 0 : lateRoll < 0.7f ? 1 : lateRoll < 0.87f ? 2 : lateRoll < 0.97f ? 3 : 4)
                * Math.min(1f, h / 0.5f));
        chargedTicks = 0;
        backOffThisHit = !humanMovement.isValue() || random.nextFloat() < 0.55f;
        skipCritJump = humanMovement.isValue() && random.nextFloat() < 0.25f;
        critJumpAt = mlsac.isValue() || humanMovement.isValue() ? 5 + random.nextInt(3) : 7;
        hitReach = mlsac.isValue() ? 2.35f + random.nextFloat() * 0.3f + random.nextFloat() * 0.3f : 3.0f;
        if (mlsac.isValue() && ourCombo == 0 && !critMode() && random.nextFloat() < 0.1f * h) {
            hitThreshold = 0.74f + random.nextFloat() * 0.14f;
        }
        missPlanned = humanClicks.isValue() && random.nextFloat() * 100f < missChance.getValue();
        if (wTap.isValue()) wTapLeft = humanMovement.isValue() ? (random.nextFloat() < 0.2f ? 0 : 1 + random.nextInt(2)) : 1;
    }

    private Float displacementYaw() {
        Vec3d from = mc.player.getEntityPos();
        Vec3d to = target.getEntityPos();
        float straight = (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
        float max = displaceAngle.getValue();
        Float best = null;
        int bestScore = 0;
        for (float offset = -max; offset <= max + 0.01f; offset += max / 4f) {
            float yaw = straight + offset;
            int score = pushScore(to, yaw) * 10 - (int) Math.abs(offset / 10f);
            if (score > bestScore) {
                bestScore = score;
                best = yaw;
            }
        }
        if (best != null && bestScore >= 40) return best;
        if (displacement.isSelected("Always")) {
            return straight + (ThreadLocalRandom.current().nextBoolean() ? max : -max);
        }
        return null;
    }

    private int pushScore(Vec3d pos, float yaw) {
        double dx = -MathHelper.sin(yaw * MathHelper.RADIANS_PER_DEGREE);
        double dz = MathHelper.cos(yaw * MathHelper.RADIANS_PER_DEGREE);
        for (int step = 1; step <= 4; step++) {
            Vec3d at = pos.add(dx * step * 0.9, 0, dz * step * 0.9);
            BlockPos feet = BlockPos.ofFloored(at.x, at.y + 0.1, at.z);
            BlockPos body = feet.up();
            boolean wallHere = !mc.world.getBlockState(feet).getCollisionShape(mc.world, feet).isEmpty()
                    || !mc.world.getBlockState(body).getCollisionShape(mc.world, body).isEmpty();
            if (wallHere) return step <= 2 ? 5 : 0;
            if (dangerous(mc.world.getBlockState(feet)) || dangerous(mc.world.getBlockState(feet.down()))) return 10;
            boolean ground = false;
            for (int down = 1; down <= 4; down++) {
                BlockPos below = feet.down(down);
                BlockState state = mc.world.getBlockState(below);
                if (state.isOf(Blocks.LAVA) || state.isOf(Blocks.FIRE) || state.isOf(Blocks.MAGMA_BLOCK)) return 10;
                if (!state.getCollisionShape(mc.world, below).isEmpty()) {
                    ground = true;
                    break;
                }
            }
            if (!ground) return 10;
        }
        return 0;
    }

    private static int rollReaction(ThreadLocalRandom random, float humanize, boolean wide) {
        float roll = random.nextFloat();
        int ticks = wide ? (roll < 0.12f ? 0 : roll < 0.45f ? 1 : roll < 0.72f ? 2 : roll < 0.87f ? 3 : roll < 0.95f ? 4 : 5)
                : (roll < 0.35f ? 0 : roll < 0.7f ? 1 : roll < 0.9f ? 2 : 3);
        return Math.round(ticks * Math.min(1f, humanize / 0.7f));
    }

    private boolean plannedMiss(double distance) {
        if (!missPlanned || distance > 3.0 || !attackAllowed()) return false;
        if (mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.MISS) return false;
        Vec3d eyes = mc.player.getEyePos();
        Box box = target.getBoundingBox();
        float[] to = BotAim.rotationTo(eyes, box.getCenter());
        float off = (float) Math.hypot(MathHelper.wrapDegrees(to[0] - mc.player.getYaw()), to[1] - mc.player.getPitch());
        if (off > BotAim.angularSize(eyes, box) * 0.5f + 4f) return false;
        missPlanned = false;
        airClick("miss");
        return true;
    }

    private boolean airClickStep(float cooldown, double distance) {
        if (airClicks.getValue() <= 0f || mode != Mode.FIGHT || distance <= 3.2 || !attackAllowed()) return false;
        if (tick - lastAirClickTick < airClickGap) return false;
        if (mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.MISS) return false;
        float cycle = mc.player.getAttackCooldownProgressPerTick();
        float toChargeNow = Math.max(0f, hitThreshold - cooldown) * cycle;
        float toChargeAfter = Math.max(hitThreshold * cycle, 10f);
        Vec3d toThem = target.getEntityPos().subtract(mc.player.getEntityPos());
        double flat = Math.hypot(toThem.x, toThem.z);
        double ours = flat < 1.0E-4 ? 0 : (mc.player.getVelocity().x * toThem.x + mc.player.getVelocity().z * toThem.z) / flat;
        double closing = Math.max(0.15, ours + Math.max(0.25, tracker.closingSpeed(mc.player.getEntityPos())));
        double eta = (distance - 3.0) / closing;
        double cost = toChargeAfter - Math.max(toChargeNow, eta);
        if (cost > 4f * airClicks.getValue()) return false;
        if (ThreadLocalRandom.current().nextFloat() > Math.min(0.6f, 0.7f * airClicks.getValue())) return false;
        airClickGap = 7 + ThreadLocalRandom.current().nextInt(9);
        airClick("air click");
        return true;
    }

    private void airClick(String label) {
        recorder.click(label, false);
        lastAirClickTick = tick;
        KeyBindingClickAccessor accessor = (KeyBindingClickAccessor) mc.options.attackKey;
        accessor.amberware$setTimesPressed(accessor.amberware$getTimesPressed() + 1);
        act(label);
    }

    private boolean dwell(Object thing, boolean onIt) {
        if (thing != dwellKey) {
            dwellKey = thing;
            onTargetTicks = 0;
        }
        if (!onIt) {
            onTargetTicks = 0;
            return false;
        }
        return ++onTargetTicks > dwellNeeded;
    }

    boolean attackAllowed() {
        return ((MinecraftClientClickAccessor) mc).amberware$getAttackCooldown() <= 0 && !mc.options.useKey.isPressed();
    }

    int ticksToReady(float cooldown) {
        float perTick = 1f / Math.max(1f, mc.player.getAttackCooldownProgressPerTick());
        return (int) Math.ceil(Math.max(0f, hitCooldown.getValue() - cooldown) / perTick);
    }

    @EventHandler
    public void onInput(InputEvent event) {
        if (!playing || mc.player == null) return;
        if (target == null && mode != Mode.HEAL && tactics.move == Tactics.Move.NONE) return;
        if (tactics.move != Tactics.Move.NONE && (target == null || mc.player.isInLava())) {
            tacticMove(event);
            return;
        }

        boolean forward = false, back = false, left = false, right = false, jump = false;
        double distance = target != null ? distanceToTarget() : 10.0;
        float cooldown = mc.player.getAttackCooldownProgress(0.5f);
        boolean retreat = mode == Mode.HEAL;

        if (retreat) {
            back = distance < 8.0;
        } else if (mode == Mode.CRYSTAL) {
            if (distance > 4.4) forward = true;
            else if (distance < 2.8) back = true;
        } else {
            int ticksToReady = ticksToReady(cooldown);
            if (critMode()) {
                boolean airborneForCrit = !mc.player.isOnGround() && ticksToReady <= 3;
                forward = airborneForCrit ? distance > 3.0 : distance > 2.7 || ticksToReady <= 1;
            } else if (inCombo() && spacing.isValue()) {
                double theirClosing = tracker.closingSpeed(mc.player.getEntityPos());
                double run = mc.player.isSprinting() ? 0.28 : 0.22;
                double withW = distance - (run + theirClosing) * ticksToReady;
                double withoutW = distance - Math.max(0.0, theirClosing) * ticksToReady;
                if (ticksToReady <= 1) {
                    forward = distance > 1.2;
                } else if (withW >= 2.85) {
                    forward = true;
                } else if (withoutW < 2.4 && distance < 3.4 && backOffThisHit) {
                    back = true;
                }
            } else if (!target.isOnGround() && target.hurtTime > 0 && distance < 3.4 && ticksToReady > 2
                    && tracker.closingSpeed(mc.player.getEntityPos()) > -0.05) {
                back = true;
            } else {
                forward = true;
                if (spacing.isValue() && distance < 2.2 && ticksToReady > 1) {
                    forward = false;
                    if (distance < 1.4) back = true;
                }
            }
        }

        boolean newHit = mc.player.hurtTime > lastHurtTime;
        lastHurtTime = mc.player.hurtTime;
        if (target != null) {
            if (target != sampledTarget) {
                sampledTarget = target;
                theirCrits = 0;
                favorLeft = ThreadLocalRandom.current().nextBoolean();
                kbCount = kbHead = critsSinceSample = 0;
                kbSampleAt = -1;
            }
            if (kbSampleAt >= 0 && tick - kbSampleAt >= 6) {
                kbSamples[kbHead] = pushedSince(kbSamplePos, kbSampleDir);
                kbHead = (kbHead + 1) % kbSamples.length;
                kbCount = Math.min(kbCount + 1, kbSamples.length);
                kbSampleAt = -1;
            }
            if (target.hurtTime > lastTargetHurt) {
                if (lastClickSprint && Double.isNaN(tactics.targetWebTop)) {
                    kbSampleAt = tick;
                    kbSamplePos = target.getEntityPos();
                    kbSampleDir = hitDirection;
                }
                ourCombo++;
                theirCombo = 0;
                lastLandedTick = tick;
                if (ourCombo >= 3) tradeCount = 0;
            }
            lastTargetHurt = target.hurtTime;
        }
        if (newHit) {
            if (!knockbackSafety.isValue()) knockbackUntil = -1;
            if (target != null && !target.isOnGround() && tracker.velocity().y < -0.05 && ++theirCrits >= 2) {
                critUntil = Math.max(critUntil, tick + 60);
            }
            if (tick - lastLandedTick <= 14) {
                if (++tradeCount >= 3) critUntil = Math.max(critUntil, tick + 40);
            }
            theirCombo++;
            ourCombo = 0;
            if (knockbackSafety.isValue()) knockbackUntil = tick + 4 + ThreadLocalRandom.current().nextInt(3);
            planJumpReset();
            if (theirCombo >= 2) {
                dodgeUntil = tick + 20 + ThreadLocalRandom.current().nextInt(10);
                strafeLeft = ThreadLocalRandom.current().nextBoolean();
            }
        }
        if (tick < knockbackUntil) {
            boolean jumpNow = jumpReset.isValue() && jumpResetDue(mc.player.isOnGround());
            press(event, false, false, false, false, new boolean[4], tactics.moveSneak, false, jumpNow, true);
            return;
        }
        if (tactics.move != Tactics.Move.NONE) {
            tacticMove(event);
            return;
        }

        if (!retreat) {
            if (sTapLeft > 0) {
                sTapLeft--;
                forward = false;
                back = true;
            } else if (wTapLeft > 0) {
                wTapLeft--;
                forward = false;
            }
        }
        if (dropSprint) forward = false;

        boolean finishing = target != null && mode == Mode.FIGHT && distance > 2.4
                && (targetHealth() <= 6f || tracker.closingSpeed(mc.player.getEntityPos()) < -0.08);
        if (finishing) {
            forward = true;
            back = false;
        }
        boolean chasing = mode == Mode.FIGHT && (finishing || !critMode() && distance > 3.2) && forward;
        boolean dodging = tick < dodgeUntil && distance <= 3.4 && !finishing;
        if (!strafe.isSelected("Off") && distance < 4.0 && (!chasing || dodging)) {
            if (dodging && !mc.player.horizontalCollision) {
                strafeTicks = Math.max(strafeTicks, 2);
                strafePause = false;
            }
            if (--strafeTicks <= 0 || mc.player.horizontalCollision) {
                ThreadLocalRandom random = ThreadLocalRandom.current();
                boolean adad = strafe.isSelected("ADAD");
                if (humanMovement.isValue() && !dodging) {
                    strafePause = !strafePause && random.nextFloat() < 0.65f;
                    if (!strafePause && random.nextFloat() < 0.7f) strafeLeft = !strafeLeft;
                    strafeTicks = adad ? random.nextInt(12, 30) : random.nextInt(30, 80);
                } else if (adad && !dodging) {
                    if (!strafePause && !mc.player.horizontalCollision && random.nextFloat() < 0.2f) {
                        strafePause = true;
                        strafeTicks = random.nextInt(3, 9);
                    } else {
                        strafePause = false;
                        if (mc.player.horizontalCollision || random.nextFloat() < 0.8f) strafeLeft = !strafeLeft;
                        int length = random.nextInt(6, 15) + random.nextInt(0, 6);
                        strafeTicks = strafeLeft == favorLeft ? Math.round(length * 1.4f) : length;
                    }
                } else {
                    strafePause = false;
                    strafeLeft = !strafeLeft;
                    strafeTicks = adad ? random.nextInt(4, 12) : random.nextInt(40, 90);
                }
            }
            left = strafeLeft && !strafePause;
            right = !strafeLeft && !strafePause;
        }

        if (target != null && mode == Mode.FIGHT && distance > 6.0 && tactics.archerOnYou()) {
            if (--weaveTicks <= 0) {
                weaveLeft = !weaveLeft;
                weaveTicks = 6 + ThreadLocalRandom.current().nextInt(8);
            }
            left = weaveLeft;
            right = !weaveLeft;
        }

        if (teamfights.isValue() && target != null && mode == Mode.FIGHT && !finishing) {
            PlayerEntity flanker = enemies.flanker(target);
            if (flanker != null) {
                Vec3d me = mc.player.getEntityPos();
                Vec3d toTarget = Enemies.flat(target.getEntityPos().subtract(me));
                Vec3d toFlanker = Enemies.flat(flanker.getEntityPos().subtract(me));
                boolean flankerLeft = toFlanker.dotProduct(new Vec3d(toTarget.z, 0, -toTarget.x)) > 0;
                left = !flankerLeft;
                right = flankerLeft;
                double angle = Math.toDegrees(Math.acos(MathHelper.clamp(toTarget.dotProduct(toFlanker), -1.0, 1.0)));
                if (angle > 75 && mc.player.distanceTo(flanker) < 4.5) {
                    forward = false;
                    back = true;
                }
            }
        }

        boolean onGround = mc.player.isOnGround();
        if (wantJump && !retreat) jump = true;
        if ((mlsac.isValue() || humanMovement.isValue()) && mode == Mode.FIGHT && onGround && !critMode()
                && ticksToReady(cooldown) >= 7 && tick >= knockbackUntil + 3 && distance < 4.5
                && ThreadLocalRandom.current().nextFloat() < (mlsac.isValue() ? 0.05f : 0.035f) * humanize.getValue()) {
            jump = true;
        }
        boolean late = !inCombo() || distance - (0.28 + tracker.closingSpeed(mc.player.getEntityPos()))
                * ticksToReady(cooldown) > 3.3;
        double theirClosing = tracker.closingSpeed(mc.player.getEntityPos());
        boolean landsOutside = distance - 3.6 - Math.max(0.0, theirClosing) * 11 > 3.4;
        if (chasing && late && distance > 3.4 && (landsOutside || theirClosing < -0.1) && onGround
                && mc.player.isSprinting() && !mc.player.horizontalCollision && theirClosing < 0.05) jump = true;
        if ((forward || left || right || back) && mc.player.horizontalCollision && onGround) jump = true;
        if (forward && target != null && target.getY() > mc.player.getY() + 0.6 && distance < 3.0 && onGround) jump = true;
        if (jumpReset.isValue() && !retreat && jumpResetDue(onGround)) jump = true;

        boolean[] mustUp = new boolean[4];
        {
            float yaw = mc.player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            double sin = MathHelper.sin(yaw), cos = MathHelper.cos(yaw);
            mustUp[HumanKeys.W] = (forward || keyW) && !passable(-sin, cos);
            mustUp[HumanKeys.S] = (back || keyS) && !passable(sin, -cos);
            mustUp[HumanKeys.A] = (left || keyA) && !passable(cos, sin);
            mustUp[HumanKeys.D] = (right || keyD) && !passable(-cos, -sin);
            if (mustUp[HumanKeys.W]) forward = false;
            if (mustUp[HumanKeys.S]) back = false;
            if (mustUp[HumanKeys.A] && left) {
                left = false;
                strafeTicks = 0;
            }
            if (mustUp[HumanKeys.D] && right) {
                right = false;
                strafeTicks = 0;
            }
            if (dropSprint) mustUp[HumanKeys.W] = true;
        }

        if (dispPhase == 1 && ticksToReady(cooldown) <= 1) {
            float off = Math.abs(MathHelper.wrapDegrees(mc.player.getYaw() - dispYaw));
            if (off < Math.max(6f, displaceAngle.getValue() * 0.3f)) {
                dispPhase = 2;
                aim.fastFlick();
            }
        }

        press(event, forward, back, left, right, mustUp, false, !retreat && mode != Mode.HEAL && mode != Mode.BLOCK,
                jump, false);
    }

    private void press(InputEvent event, boolean forward, boolean back, boolean left, boolean right, boolean[] mustUp,
                       boolean sneak, boolean sprint, boolean jump, boolean urgent) {
        boolean fluid = mc.player.isTouchingWater() || mc.player.isInLava() || mc.player.isClimbing() || tactics.inWeb();
        keys.update(new boolean[]{forward, left, back, right}, mustUp, jump, urgent, mc.player.isOnGround(), fluid);
        wantW = forward;
        keyW = keys.down(HumanKeys.W);
        keyA = keys.down(HumanKeys.A);
        keyS = keys.down(HumanKeys.S);
        keyD = keys.down(HumanKeys.D);
        keyJump = keys.jump();
        keySprint = sprint && keyW;
        event.setDirectional(keyW, keyS, keyA, keyD, sneak, keySprint, keyJump);
    }

    private void tacticMove(InputEvent event) {
        boolean forward = false, back = false, left = false, right = false, sprint = false;
        boolean jump = tactics.moveJump;
        boolean onGround = mc.player.isOnGround();
        switch (tactics.move) {
            case TOWARD, AWAY -> {
                Vec3d to = tactics.movePoint.subtract(mc.player.getEntityPos());
                if (tactics.move == Tactics.Move.AWAY) to = to.negate();
                if (to.horizontalLengthSquared() > 0.04) {
                    float angle = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - mc.player.getYaw());
                    forward = Math.abs(angle) < 67.5f;
                    back = Math.abs(angle) > 112.5f;
                    left = angle < -22.5f && angle > -157.5f;
                    right = angle > 22.5f && angle < 157.5f;
                    sprint = tactics.moveSprint && forward;
                }
            }
            case STRAFE -> {
                if (--tacticStrafeTicks <= 0 || mc.player.horizontalCollision) {
                    tacticStrafeLeft = !tacticStrafeLeft;
                    tacticStrafeTicks = 8 + ThreadLocalRandom.current().nextInt(10);
                }
                left = tacticStrafeLeft;
                right = !tacticStrafeLeft;
            }
            default -> {
            }
        }
        boolean[] mustUp = new boolean[4];
        if (!mc.player.isInLava()) {
            float yaw = mc.player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            double sin = MathHelper.sin(yaw), cos = MathHelper.cos(yaw);
            mustUp[HumanKeys.W] = (forward || keyW) && !safe(-sin, cos);
            mustUp[HumanKeys.S] = (back || keyS) && !safe(sin, -cos);
            mustUp[HumanKeys.A] = (left || keyA) && !safe(cos, sin);
            mustUp[HumanKeys.D] = (right || keyD) && !safe(-cos, -sin);
            forward &= !mustUp[HumanKeys.W];
            back &= !mustUp[HumanKeys.S];
            left &= !mustUp[HumanKeys.A];
            right &= !mustUp[HumanKeys.D];
        }
        if ((forward || back || left || right) && mc.player.horizontalCollision && onGround) jump = true;
        boolean sneak = tactics.moveSneak;
        sprint &= forward && !sneak;
        if (tactics.moveSprintJump && sprint && onGround && mc.player.isSprinting()) jump = true;
        boolean urgent = mc.player.isInLava() || tactics.move == Tactics.Move.STAND;
        press(event, forward, back, left, right, mustUp, sneak, sprint, jump, urgent);
    }

    private boolean passable(double dx, double dz) {
        return avoidEdges.isValue() ? safe(dx, dz) : !hazard(dx, dz);
    }

    private boolean hazard(double dx, double dz) {
        Vec3d pos = mc.player.getEntityPos().add(dx * 0.8, 0, dz * 0.8);
        BlockPos feet = BlockPos.ofFloored(pos.x, pos.y + 0.01, pos.z);
        BlockState at = mc.world.getBlockState(feet);
        return at.isOf(Blocks.COBWEB) || mc.world.getBlockState(feet.up()).isOf(Blocks.COBWEB) || at.isOf(Blocks.LAVA)
                || at.isOf(Blocks.FIRE) || at.isOf(Blocks.SOUL_FIRE);
    }

    private void planJumpReset() {
        jumpResetAt = -1;
        if (!jumpReset.isValue()) return;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (random.nextFloat() >= jumpResetChance.getValue()) return;
        float roll = random.nextFloat();
        jumpResetAt = tick + (roll < 0.5f ? 0 : roll < 0.85f ? 1 : 2);
    }

    private boolean jumpResetDue(boolean onGround) {
        if (jumpResetAt >= 0 && tick >= jumpResetAt) {
            jumpResetAt = -1;
            return onGround;
        }
        return false;
    }

    private boolean safe(double dx, double dz) {
        Vec3d pos = mc.player.getEntityPos().add(dx * 0.8, 0, dz * 0.8);
        BlockPos feet = BlockPos.ofFloored(pos.x, pos.y + 0.01, pos.z);
        if (dangerous(mc.world.getBlockState(feet)) || dangerous(mc.world.getBlockState(feet.down()))
                || mc.world.getBlockState(feet.up()).isOf(Blocks.COBWEB)) return false;
        if (!mc.player.isOnGround()) return true;
        for (int i = 1; i <= 4; i++) {
            BlockPos below = feet.down(i);
            BlockState state = mc.world.getBlockState(below);
            if (dangerous(state)) return false;
            if (!state.getCollisionShape(mc.world, below).isEmpty()) return true;
        }
        return false;
    }

    static boolean dangerous(BlockState state) {
        return state.isOf(Blocks.LAVA) || state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE) || state.isOf(Blocks.MAGMA_BLOCK)
                || state.isOf(Blocks.CAMPFIRE) || state.isOf(Blocks.SOUL_CAMPFIRE) || state.isOf(Blocks.SWEET_BERRY_BUSH) || state.isOf(Blocks.COBWEB);
    }

    @EventHandler
    public void onMouseRotation(MouseRotationEvent event) {
        if (playing && viewAngle != null) {
            viewAngle.setYaw(viewAngle.getYaw() + event.getCursorDeltaX() * 0.15f);
            viewAngle.setPitch(MathHelper.clamp(viewAngle.getPitch() + event.getCursorDeltaY() * 0.15f, -90f, 90f));
            event.setCursorDeltaX(0f);
            event.setCursorDeltaY(0f);
        }
        if (!playing || mc.player == null || (target == null && fixedAim == null && tactics.aimPoint == null)) {
            aim.reset();
            return;
        }
        if (tactics.aimPoint != null) {
            aim.setCalmPitch(false);
            aim.apply(event, mc.player.getEyePos(), tactics.aimPoint, tactics.aimRef, tactics.aimKey, aimSpeed.getValue(),
                    humanize.getValue(), tactics.aimOnIt, tactics.aimSize, tactics.aimPrecision);
            return;
        }
        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        Vec3d eyes = mc.player.getCameraPosVec(tickDelta);

        if (fixedAim != null) {
            aim.setCalmPitch(false);
            Vec3d point;
            boolean onIt;
            float size;
            eyes = mc.player.getEyePos();
            if (aimEntity != null) {
                Box crystalBox = aimEntity.getBoundingBox();
                point = crystalBox.getCenter();
                onIt = crosshairEntity() == aimEntity;
                size = BotAim.angularSize(eyes, crystalBox);
            } else {
                point = fixedAim;
                onIt = placeBase != null && mc.crosshairTarget instanceof BlockHitResult hit
                        && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(placeBase) && hit.getSide() == Direction.UP;
                size = placeBase == null ? 4f : BotAim.angularSize(eyes, new Box(placeBase)) * 0.6f;
            }
            aim.apply(event, eyes, point, point, aimEntity != null ? aimEntity : placeBase,
                    aimSpeed.getValue(), humanize.getValue(), onIt, size, 1f);
            return;
        }

        Box drawn = lerpedBox(target, tickDelta);
        if (dispPhase == 1) {
            aim.setCalmPitch(false);
            Vec3d away = mc.player.getEyePos().add(Vec3d.fromPolar(mc.player.getPitch(), dispYaw).multiply(3.0));
            aim.apply(event, mc.player.getEyePos(), away, drawn.getCenter(), target, aimSpeed.getValue() * 1.4f,
                    humanize.getValue() * 0.5f, false, 4f, 1f);
            return;
        }
        Box box = target.getBoundingBox();
        eyes = mc.player.getEyePos();
        Vec3d look = Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw());
        double[] band = BotAim.swordBand(box, tactics.targetWebTop);
        double height = mlsac.isValue() ? 0.45 : 0.3;
        double nearTop = mlsac.isValue() || humanMovement.isValue() ? box.getCenter().y + 0.15 : Double.POSITIVE_INFINITY;
        if (mc.player.isOnGround()) myGroundY = mc.player.getY();
        if (target != groundTarget) {
            groundTarget = target;
            theirGroundY = target.getY();
        }
        if (target.isOnGround()) theirGroundY = target.getY();
        double boxDistance = CrystalPlanner.boxDistance(eyes, box);
        boolean aboutToHit = ticksToReady(mc.player.getAttackCooldownProgress(0.5f)) <= 1 && boxDistance <= 3.1
                && (mc.player.isOnGround() || mc.player.getVelocity().y < 0 && critMode());
        double eyeLift = aboutToHit ? 0 : lift(mc.player.getY(), myGroundY);
        double boxLift = aboutToHit ? 0 : lift(target.getY(), theirGroundY);
        Vec3d point = BotAim.swordPoint(eyes, look, box, band, height, nearTop, boxDistance, true, eyeLift, boxLift);
        boolean settled = BotAim.swordSettled(eyes, look, box, band, eyeLift, boxLift);
        if (!Double.isNaN(tactics.targetWebTop)) settled = crosshairEntity() == target;
        aim.setCalmPitch(true);
        aim.apply(event, eyes, point, drawn.getCenter(), target, aimSpeed.getValue(), humanize.getValue(), settled,
                BotAim.angularSize(eyes, box), aimPrecision());
    }

    private static double lift(double y, double groundY) {
        double lift = y - groundY;
        return Double.isNaN(lift) || lift < 0 || lift > 2.0 ? 0 : lift;
    }

    @EventHandler
    public void onCamera(CameraEvent event) {
        if (playing && viewAngle != null) {
            event.setAngle(viewAngle);
            event.cancel();
        }
    }

    private float aimPrecision() {
        if (dispPhase != 0) return 1f;
        double distance = distanceToTarget();
        int ticksToReady = ticksToReady(mc.player.getAttackCooldownProgress(0.5f));
        if (ticksToReady <= 4 && distance <= 4.5) return 1f;
        if (distance > 5.0) return 0.45f;
        return ticksToReady <= 7 ? 0.35f : 0.1f;
    }

    @EventHandler
    public void onDraw(DrawEvent event) {
        if (!overlay.isValue() || mc.player == null || HudKit.hud() == null) return;
        float a = 1f;
        float x = 8f, y = 64f, w = 158f;
        List<String> lines = new ArrayList<>();
        lines.add("Mode  " + (playing ? mode.name() : "waiting for Play Key"));
        if (target != null) {
            lines.add(String.format("Target  %s  %.1fm", target.getName().getString(), distanceToTarget()));
        } else {
            lines.add("Target  -");
        }
        lines.add(String.format("Attack  %d%%   HP %.1f   Ping %d", Math.round(mc.player.getAttackCooldownProgress(0f) * 100), health(), ping()));
        lines.add("Keys  " + (keyW ? "W " : "· ") + (keyA ? "A " : "· ") + (keyS ? "S " : "· ") + (keyD ? "D " : "· ")
                + (keyJump ? "Jump " : "") + (keySprint ? "Sprint" : ""));
        long age = (System.currentTimeMillis() - lastActionTime) / 100;
        lines.add("Last  " + lastAction + (lastActionTime == 0 ? "" : String.format("  %.1fs", age / 10f)));
        lines.add(String.format("Combo  you %d  them %d   %s", ourCombo, theirCombo,
                inCombo() ? "comboing" : critMode() ? "crits" : "knockback"));
        if (playing && !tactics.state.isEmpty()) lines.add("Tactic  " + tactics.state);
        int around = enemies.near(10.0);
        if (playing && around > 1) lines.add("Enemies  " + around + " near");
        if (recorder.lastSaved() != null) lines.add("Log  " + recorder.lastSaved());
        List<String> warnings = new ArrayList<>(PacketGuard.recent());

        float h = HudKit.HEADER + (lines.size() + warnings.size()) * HudKit.ROW + 4f;
        HudKit.panel(x, y, w, h, a);
        HudKit.header(x, y, w, "PvPBot", playing ? "playing" : "ready", a);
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

    boolean desperate() {
        return health() <= 4f && !mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
    }

    float targetHealth() {
        return target == null ? 20f : target.getHealth() + target.getAbsorptionAmount();
    }

    float health() {
        return mc.player.getHealth() + mc.player.getAbsorptionAmount();
    }

    private int ping() {
        PlayerListEntry entry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry == null ? 0 : entry.getLatency();
    }

    double pingTicks() {
        return ping() / 50.0;
    }

    double distanceToTarget() {
        return CrystalPlanner.boxDistance(mc.player.getEyePos(), target.getBoundingBox());
    }

    private boolean blockedAbove() {
        Box above = mc.player.getBoundingBox().offset(0, 0.6, 0);
        return !mc.world.isSpaceEmpty(mc.player, above);
    }

    Entity crosshairEntity() {
        return mc.crosshairTarget instanceof EntityHitResult hit ? hit.getEntity() : null;
    }

    boolean holdsWeapon() {
        ItemStack stack = mc.player.getMainHandStack();
        return stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES) || stack.isOf(Items.MACE);
    }

    int slotOf(Item[] items) {
        for (Item item : items) {
            int slot = hotbarSlot(item);
            if (slot >= 0) return slot;
        }
        return -1;
    }

    int hotbarSlot(Item item) {
        for (int slot = 0; slot < 9; slot++) if (mc.player.getInventory().getStack(slot).isOf(item)) return slot;
        return -1;
    }

    private static Box lerpedBox(Entity entity, float tickDelta) {
        Vec3d lerped = entity.getLerpedPos(tickDelta);
        Vec3d pos = entity.getEntityPos();
        return entity.getBoundingBox().offset(lerped.x - pos.x, lerped.y - pos.y, lerped.z - pos.z);
    }

    void holdUse(boolean hold) {
        if (hold == holdingUse) return;
        holdingUse = hold;
        mc.options.useKey.setPressed(hold);
    }

    void holdAttack(boolean hold) {
        if (hold == holdingAttack) return;
        holdingAttack = hold;
        mc.options.attackKey.setPressed(hold);
    }

    void act(String action) {
        lastAction = action;
        lastActionTime = System.currentTimeMillis();
    }

    private static int pending(KeyBinding key) {
        return ((KeyBindingClickAccessor) key).amberware$getTimesPressed();
    }

    void click(KeyBinding key, String action) {
        if (key == mc.options.attackKey) {
            recorder.click(action, action.equals("crit"));
            lastClickSprint = action.equals("sprint hit");
            if (action.equals("crit")) critsSinceSample++;
            else if (lastClickSprint) critsSinceSample = 0;
        }
        KeyBindingClickAccessor accessor = (KeyBindingClickAccessor) key;
        accessor.amberware$setTimesPressed(accessor.amberware$getTimesPressed() + 1);
        act(action);
    }
}
