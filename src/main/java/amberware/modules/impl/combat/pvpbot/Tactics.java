package amberware.modules.impl.combat.pvpbot;

import amberware.mixin.MinecraftClientClickAccessor;
import net.minecraft.block.AbstractCandleBlock;
import net.minecraft.block.AbstractCauldronBlock;
import net.minecraft.block.AbstractRedstoneGateBlock;
import net.minecraft.block.AnvilBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CakeBlock;
import net.minecraft.block.CandleCakeBlock;
import net.minecraft.block.CartographyTableBlock;
import net.minecraft.block.ComposterBlock;
import net.minecraft.block.CraftingTableBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.DragonEggBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.FlowerPotBlock;
import net.minecraft.block.FluidFillable;
import net.minecraft.block.GrindstoneBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.LoomBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.RedstoneWireBlock;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.SmithingTableBlock;
import net.minecraft.block.StonecutterBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.attribute.EnvironmentAttributes;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

final class Tactics {
    enum Move { NONE, STAND, TOWARD, AWAY, STRAFE }

    private static final Object WEB = new Object(), BREAK = new Object(), WATER = new Object(), LAVA = new Object(),
            PICKUP = new Object(), BOW = new Object(), PEARL = new Object(), POTION = new Object(), RUN = new Object(),
            UP = new Object();
    private static final int SHIELD_NONE = 0, SHIELD_MACE = 1, SHIELD_ARROWS = 2;

    private record Placed(BlockPos pos, boolean lava, int tick, int pickupAt) {
    }

    private record WebSpot(Vec3d point, float size) {
    }

    private record Lead(Vec3d look, float yaw, float pitch, float size) {
    }

    private record Landing(double y, BlockPos ground, boolean soft) {
    }

    private final PvPBot bot;
    private final Enemies enemies;
    private final MinecraftClient mc = MinecraftClient.getInstance();

    Vec3d aimPoint, aimRef;
    Object aimKey;
    boolean aimOnIt;
    float aimSize = 4f, aimPrecision = 1f;
    Move move = Move.NONE;
    Vec3d movePoint;
    boolean moveSprint, moveJump, moveSprintJump, moveSneak;
    boolean attackHeld;
    String state = "";
    Enemies.MaceThreat threat;
    double targetWebTop = Double.NaN;

    private Object lastKey;
    private List<BlockPos> myWebs = List.of();
    private int waterPouredTick = -100, webWaterTick = -100, mlgTick = -100;
    private final List<Placed> placed = new ArrayList<>();

    private PlayerEntity webVictim;
    private String webWhy = "";
    private int webStart = -100, nextWebTick, webAimTicks;
    private int lavaStart = -100, nextLavaTick, lavaAimTicks;
    private int rangedBlockedUntil, aimedTicks, extraDraw, drawStartTick = -100, lostSightTicks;
    private int shieldFor = SHIELD_NONE, shieldStart, shieldHoldUntil, nextArrowShield;
    private PlayerEntity shieldFrom;
    private boolean retreating, fightingBack, crossbowAiming;
    private int sneakTicks, pickupTicks, pourTicks, pourBlockedUntil, extinguishTicks, extinguishBlockedUntil;
    private int drawWaitTicks, pathWebStart, pathWebMiss, pathWebBlockedUntil;
    private boolean pathWebMining;
    private BlockPos pathWeb;
    private Placed pickupFor;
    private final List<BlockPos> lostLava = new ArrayList<>();
    private PlayerEntity farTarget;
    private float[] pearlRotation;
    private int pearlPlanTick = -100, nextPearlTick, potionWaitUntil;

    Tactics(PvPBot bot, Enemies enemies) {
        this.bot = bot;
        this.enemies = enemies;
    }

    boolean inWeb() {
        return !myWebs.isEmpty();
    }

    void reset() {
        aimPoint = aimRef = null;
        aimKey = lastKey = null;
        move = Move.NONE;
        attackHeld = false;
        state = "";
        threat = null;
        targetWebTop = Double.NaN;
        webVictim = null;
        webStart = lavaStart = drawStartTick = -100;
        shieldFor = SHIELD_NONE;
        shieldFrom = null;
        retreating = fightingBack = crossbowAiming = pathWebMining = false;
        pearlRotation = null;
        pathWeb = null;
        pickupFor = null;
        farTarget = null;
        aimedTicks = pickupTicks = pourTicks = extinguishTicks = drawWaitTicks = pathWebMiss = 0;
    }

    void beginTick() {
        lastKey = aimPoint == null ? null : aimKey;
        aimPoint = aimRef = null;
        aimKey = null;
        aimOnIt = false;
        aimSize = 4f;
        aimPrecision = 1f;
        move = Move.NONE;
        movePoint = null;
        moveSprint = moveJump = moveSprintJump = moveSneak = false;
        attackHeld = false;
        state = "";
        sneakTicks = mc.player.isSneaking() ? sneakTicks + 1 : 0;
        threat = bot.maceDefense.isValue() ? enemies.maceThreat() : null;
        myWebs = websIn(mc.player.getBoundingBox());
        placed.removeIf(p -> !stillThere(p) || bot.tick - p.tick() > 600);
    }

    void targetKnown(PlayerEntity target) {
        targetWebTop = target == null ? Double.NaN : webTop(target.getBoundingBox());
    }

    String leftoverLava() {
        for (Placed p : placed) {
            if (p.lava()) return p.pos().toShortString();
        }
        lostLava.removeIf(pos -> !mc.world.getFluidState(pos).isIn(FluidTags.LAVA));
        return lostLava.isEmpty() ? null : lostLava.get(0).toShortString();
    }

    boolean survival() {
        return lavaEscape() || webEscape() || mlg() || extinguish() || pickUp(true);
    }

    boolean mustStopUsing(boolean shield, boolean desperateEating) {
        if (mlgDamage() >= 0) return true;
        boolean inLava = mc.player.isInLava();
        if (shield) return threat == null && (inLava || lavaPickupDue());
        return maceIncoming() || inLava || lavaPickupDue() && !desperateEating;
    }

    boolean maceIncoming() {
        return threat != null && threat.eta() <= 14 + bot.pingTicks();
    }

    private boolean lavaPickupDue() {
        for (Placed p : placed) {
            if (p.lava() && bot.tick >= p.pickupAt()) return true;
        }
        return false;
    }

    private boolean lavaEscape() {
        if (!mc.player.isInLava()) return false;
        bot.mode = PvPBot.Mode.UTILITY;
        state = "getting out of lava";
        leaveLava();
        int water = bot.waterBuckets.isValue() ? waterSlot() : -1;
        BlockPos feet = mc.player.getBlockPos();
        if (water < 0 || !waterWorks(feet) || bot.tick - waterPouredTick < 4) return true;
        if (!inHand(water, "water")) return true;
        look(below(0.12), WATER, false, 8f, true);
        BlockHitResult hit = bucketRay(false);
        BlockPos cell = pourCell(hit);
        if (cell != null && touches(mc.player.getBoundingBox(), cell) && clickReady(hit, true)) {
            bot.click(mc.options.useKey, "water (lava)");
            remember(cell, false, 8);
            waterPouredTick = bot.tick;
        }
        return true;
    }

    private void leaveLava() {
        Vec3d exit = lavaExit();
        if (exit == null) return;
        move = Move.TOWARD;
        movePoint = exit;
        moveSprint = true;
        moveJump = true;
    }

    private Vec3d lavaExit() {
        BlockPos feet = mc.player.getBlockPos();
        Vec3d me = mc.player.getEntityPos();
        Vec3d best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos cell = feet.add(dx, dy, dz);
                    if (!standable(cell)) continue;
                    Vec3d spot = Vec3d.ofBottomCenter(cell);
                    double distance = spot.squaredDistanceTo(me);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = spot;
                    }
                }
            }
        }
        return best;
    }

    private boolean standable(BlockPos cell) {
        BlockState feet = state(cell), head = state(cell.up()), ground = state(cell.down());
        if (!feet.getCollisionShape(mc.world, cell).isEmpty() || !head.getCollisionShape(mc.world, cell.up()).isEmpty()) return false;
        if (PvPBot.dangerous(feet) || PvPBot.dangerous(head) || PvPBot.dangerous(ground)) return false;
        return !ground.getCollisionShape(mc.world, cell.down()).isEmpty();
    }

    private boolean webEscape() {
        if (myWebs.isEmpty() || bot.cobwebs.isSelected("Off")) {
            pourTicks = 0;
            return false;
        }
        BlockPos eyeCell = BlockPos.ofFloored(mc.player.getEyePos());
        boolean blind = myWebs.contains(eyeCell);
        if (bot.tick - webWaterTick < 10) {
            bot.mode = PvPBot.Mode.WEB;
            state = "water coming through the web";
            move = Move.STAND;
            return blind || !hitReady();
        }
        if (!blind && hitReady()) return false;
        int tool = webTool();
        int water = bot.waterBuckets.isValue() && bot.tick >= pourBlockedUntil ? waterSlot() : -1;
        boolean pour = water >= 0 && waterWorks(mc.player.getBlockPos()) && (tool < 0 || !mc.player.isOnGround());
        if (!pour && tool < 0) return false;
        bot.mode = PvPBot.Mode.WEB;
        move = Move.STAND;
        if (pour) return pourOnWebs(water);
        state = "breaking the web";
        if (!inHand(tool, "web breaker")) return true;
        BlockPos web = blind ? eyeCell : webToBreak();
        BlockHitResult hit = crosshairBlock();
        boolean onWeb = hit != null && myWebs.contains(hit.getBlockPos());
        look(Vec3d.ofCenter(web), BREAK, onWeb, BotAim.angularSize(mc.player.getEyePos(), new Box(web)), true);
        if (onWeb) attackHeld = true;
        return true;
    }

    private boolean pourOnWebs(int water) {
        state = "water on the web";
        if (!inHand(water, "water")) return true;
        if (++pourTicks > 12) {
            pourBlockedUntil = bot.tick + 80;
            pourTicks = 0;
            return true;
        }
        look(below(0.2), WATER, false, 8f, true);
        BlockHitResult hit = bucketRay(false);
        BlockPos cell = pourCell(hit);
        if (cell != null && mc.player.getPitch() > 45f && canTakeWater(cell)
                && new Box(cell).intersects(mc.player.getBoundingBox().expand(1.0)) && clickReady(hit, true)) {
            bot.click(mc.options.useKey, "water (web)");
            remember(cell, false, 12);
            waterPouredTick = webWaterTick = bot.tick;
            pourTicks = 0;
        }
        return true;
    }

    private BlockPos webToBreak() {
        BlockHitResult hit = crosshairBlock();
        if (hit != null && myWebs.contains(hit.getBlockPos())) return hit.getBlockPos();
        Vec3d eye = mc.player.getEyePos(), look = mc.player.getRotationVector();
        BlockPos best = myWebs.get(0);
        double bestAngle = Double.MAX_VALUE;
        for (BlockPos web : myWebs) {
            double angle = Math.acos(MathHelper.clamp(Vec3d.ofCenter(web).subtract(eye).normalize().dotProduct(look), -1.0, 1.0));
            if (angle < bestAngle) {
                bestAngle = angle;
                best = web;
            }
        }
        return best;
    }

    private int webTool() {
        ItemStack held = mc.player.getMainHandStack();
        if (held.isOf(Items.SHEARS) || held.isIn(ItemTags.SWORDS)) return mc.player.getInventory().getSelectedSlot();
        int shears = bot.hotbarSlot(Items.SHEARS);
        if (shears >= 0) return shears;
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getStack(slot).isIn(ItemTags.SWORDS)) return slot;
        }
        return -1;
    }

    private double mlgDamage() {
        if (mc.player.isOnGround() || mc.player.isTouchingWater() || mc.player.isClimbing() || mc.player.isGliding()
                || mc.player.getAbilities().flying || mc.player.hasVehicle() || !myWebs.isEmpty()) return -1;
        if (mc.player.getVelocity().y > -0.25 || bot.tick - mlgTick < 12) return -1;
        Landing land = landing();
        if (land == null || land.soft()) return -1;
        double damage = Math.ceil(mc.player.fallDistance + (mc.player.getY() - land.y()) - mc.player.getSafeFallDistance());
        if (damage < 1 || damage < 4 && damage < bot.health() - 1f) return -1;
        return mlgWater(land) >= 0 || mlgWeb() >= 0 ? damage : -1;
    }

    private int mlgWater(Landing land) {
        return bot.waterBuckets.isValue() && waterWorks(land.ground().up()) ? waterSlot() : -1;
    }

    private int mlgWeb() {
        return bot.cobwebs.isSelected("Off") ? -1 : bot.hotbarSlot(Items.COBWEB);
    }

    private boolean mlg() {
        double damage = mlgDamage();
        if (damage < 0) return false;
        Landing land = landing();
        int water = mlgWater(land), web = mlgWeb();
        bot.mode = PvPBot.Mode.UTILITY;
        state = String.format(Locale.ROOT, "MLG (%.0f fall damage)", damage);
        move = Move.STAND;
        BlockState ground = state(land.ground());
        if (interactive(ground) || water >= 0 && ground.getBlock() instanceof FluidFillable) moveSneak = true;
        if (!inHand(water >= 0 ? water : web, water >= 0 ? "water" : "cobweb")) return true;
        Vec3d v = mc.player.getVelocity();
        double ticks = Math.min(8.0, (mc.player.getY() - land.y()) / Math.max(0.3, -v.y));
        look(new Vec3d(mc.player.getX() + v.x * ticks * 0.6, land.y(), mc.player.getZ() + v.z * ticks * 0.6)
                .add(forward().multiply(0.1)), WATER, false, 8f, true);
        if (water >= 0) {
            BlockHitResult hit = bucketRay(false);
            BlockPos cell = pourCell(hit);
            if (cell != null && hit.getSide() == Direction.UP && canTakeWater(cell) && clickReady(hit, true)) {
                bot.click(mc.options.useKey, "water MLG");
                remember(cell, false, 6);
                waterPouredTick = mlgTick = bot.tick;
            }
        } else {
            BlockHitResult hit = crosshairBlock();
            if (hit != null && hit.getSide() == Direction.UP && canHoldWeb(placeCell(hit), false) && clickReady(hit, false)) {
                bot.click(mc.options.useKey, "cobweb MLG");
                mlgTick = bot.tick;
            }
        }
        return true;
    }

    private Landing landing() {
        Box box = mc.player.getBoundingBox();
        double best = Double.NEGATIVE_INFINITY;
        BlockPos groundPos = null;
        boolean soft = false;
        for (double ox : new double[]{-0.28, 0.28}) {
            for (double oz : new double[]{-0.28, 0.28}) {
                Vec3d from = new Vec3d(mc.player.getX() + ox, box.minY, mc.player.getZ() + oz);
                BlockHitResult hit = mc.world.raycast(new RaycastContext(from, from.add(0, -48, 0),
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, mc.player));
                if (hit.getType() == HitResult.Type.MISS || hit.getPos().y <= best) continue;
                best = hit.getPos().y;
                groundPos = hit.getBlockPos();
                BlockState ground = state(groundPos);
                soft = mc.world.getFluidState(groundPos).isIn(FluidTags.WATER) || ground.isOf(Blocks.SLIME_BLOCK)
                        || ground.isOf(Blocks.HAY_BLOCK) || ground.isOf(Blocks.POWDER_SNOW) || ground.isOf(Blocks.HONEY_BLOCK);
            }
        }
        if (groundPos == null) return null;
        Vec3d from = new Vec3d(mc.player.getX(), box.minY, mc.player.getZ());
        BlockHitResult catcher = mc.world.raycast(new RaycastContext(from, new Vec3d(from.x, best, from.z),
                RaycastContext.ShapeType.FALLDAMAGE_RESETTING, RaycastContext.FluidHandling.WATER, mc.player));
        if (catcher.getType() != HitResult.Type.MISS) soft = true;
        return new Landing(best, groundPos, soft);
    }

    private boolean extinguish() {
        boolean burning = mc.player.isOnFire() && !mc.player.hasStatusEffect(StatusEffects.FIRE_RESISTANCE)
                && !mc.player.isTouchingWater() && !mc.player.isInLava() && mc.player.isOnGround();
        if (!burning || bot.tick < extinguishBlockedUntil) {
            extinguishTicks = 0;
            return false;
        }
        double nearest = enemies.nearestDistance();
        if (bot.health() > 8f && nearest < (extinguishTicks > 0 ? 2.5 : 5.5)) {
            extinguishTicks = 0;
            return false;
        }
        BlockPos feet = mc.player.getBlockPos();
        int water = bot.waterBuckets.isValue() ? waterSlot() : -1;
        if (water >= 0 && waterWorks(feet) && bot.tick - waterPouredTick >= 6) {
            if (++extinguishTicks > 16) {
                extinguishBlockedUntil = bot.tick + 100;
                extinguishTicks = 0;
                return false;
            }
            bot.mode = PvPBot.Mode.UTILITY;
            state = "putting the fire out";
            if (!inHand(water, "water")) return true;
            look(below(0.12), WATER, false, 8f, true);
            BlockHitResult hit = bucketRay(false);
            BlockPos cell = pourCell(hit);
            if (cell != null && touches(mc.player.getBoundingBox(), cell) && canTakeWater(cell) && clickReady(hit, true)) {
                bot.click(mc.options.useKey, "water (fire)");
                remember(cell, false, 3 + ThreadLocalRandom.current().nextInt(4));
                waterPouredTick = bot.tick;
                extinguishTicks = 0;
            }
            return true;
        }
        if (!bot.potions.isValue() || nearest < 6.0) return false;
        int potion = potionSlot(Items.POTION, StatusEffects.FIRE_RESISTANCE);
        if (potion < 0) return false;
        bot.mode = PvPBot.Mode.HEAL;
        state = "fire resistance";
        if (!inHand(potion, "potion")) return true;
        if (readyToUse()) {
            bot.holdUse(true);
            bot.act("drinking fire resistance");
        }
        return true;
    }

    private boolean pickUp(boolean urgentOnly) {
        Placed due = null;
        for (Placed p : placed) {
            if (bot.tick >= p.pickupAt() && (due == null || p.lava() && !due.lava())) due = p;
        }
        if (due == null) {
            pickupTicks = 0;
            return false;
        }
        if (!due.lava()) {
            if (urgentOnly) return false;
            boolean stillNeeded = !myWebs.isEmpty() || mc.player.isInLava() || !mc.player.isOnGround() && !mc.player.isTouchingWater()
                    || mc.player.isOnFire() && !mc.player.hasStatusEffect(StatusEffects.FIRE_RESISTANCE);
            boolean room = enemies.nearestDistance() >= (pickupTicks > 0 ? 2.2 : 4.0) || mc.player.isTouchingWater();
            if (stillNeeded || !room) {
                pickupTicks = 0;
                return false;
            }
        }
        if (due != pickupFor) {
            pickupFor = due;
            pickupTicks = 0;
        }
        Vec3d eye = mc.player.getEyePos();
        Vec3d center = Vec3d.ofCenter(due.pos()).add(0, -0.2, 0);
        double reach = mc.player.getBlockInteractionRange();
        int bucket = bot.hotbarSlot(Items.BUCKET);
        if (eye.distanceTo(center) > reach + 2.5 || bucket < 0 || ++pickupTicks > 20) {
            if (due.lava()) lostLava.add(due.pos());
            placed.remove(due);
            pickupTicks = 0;
            return false;
        }
        bot.mode = PvPBot.Mode.UTILITY;
        state = due.lava() ? "taking the lava back" : "taking the water back";
        if (eye.distanceTo(center) > reach - 0.3) {
            move = Move.TOWARD;
            movePoint = Vec3d.ofBottomCenter(due.pos());
        } else {
            move = Move.STAND;
        }
        if (!inHand(bucket, "bucket")) return true;
        BlockHitResult hit = bucketRay(true);
        boolean onIt = hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(due.pos());
        look(center, PICKUP, onIt, BotAim.angularSize(eye, new Box(due.pos())), due.lava());
        if (onIt && clickReady(hit, false)) {
            bot.click(mc.options.useKey, due.lava() ? "lava back" : "water back");
            placed.remove(due);
            pickupTicks = 0;
        }
        return true;
    }

    private void remember(BlockPos pos, boolean lava, int after) {
        placed.add(new Placed(pos.toImmutable(), lava, bot.tick, bot.tick + after));
    }

    private boolean stillThere(Placed p) {
        FluidState fluid = mc.world.getFluidState(p.pos());
        return fluid.isStill() && fluid.isIn(p.lava() ? FluidTags.LAVA : FluidTags.WATER);
    }

    boolean maceDefense() {
        if (threat == null || mlgDamage() >= 0) return false;
        PlayerEntity attacker = threat.player();
        int eta = threat.eta();
        boolean stunSlam = attacker.getMainHandStack().isIn(ItemTags.AXES);
        if (!stunSlam && shieldReady() && eta <= 10 + bot.pingTicks()) {
            int hand = handForShield();
            if (hand >= 0) {
                bot.mode = PvPBot.Mode.BLOCK;
                state = "shield up, mace in " + eta;
                if (mc.player.isInLava()) leaveLava();
                if (hand == 0) return true;
                faceShield(attacker);
                if (!safeToUse()) return true;
                shieldFor = SHIELD_MACE;
                shieldFrom = attacker;
                shieldStart = bot.tick;
                shieldHoldUntil = bot.tick + 3;
                bot.holdUse(true);
                bot.act("shield vs mace");
                return true;
            }
        }
        if (!maceIncoming() || !myWebs.isEmpty() || mc.player.isInLava()) return false;
        bot.mode = PvPBot.Mode.FIGHT;
        state = "mace coming in " + eta;
        if (!bot.holdsWeapon()) {
            int weapon = bot.slotOf(PvPBot.WEAPONS);
            if (weapon >= 0) {
                bot.click(mc.options.hotbarKeys[weapon], "select sword");
                return true;
            }
        }
        Box box = attacker.getBoundingBox();
        boolean onIt = bot.crosshairEntity() == attacker;
        look(new Vec3d(box.getCenter().x, box.minY + 0.35, box.getCenter().z), attacker, onIt,
                BotAim.angularSize(mc.player.getEyePos(), box), true);
        aimRef = box.getCenter();
        move = Move.AWAY;
        movePoint = new Vec3d(attacker.getX(), mc.player.getY(), attacker.getZ());
        if (onIt && bot.attackAllowed() && mc.player.getAttackCooldownProgress(0.5f) >= 0.9f) {
            bot.click(mc.options.attackKey, "counter hit");
            if (attacker == bot.target) bot.afterHit(bot.distanceToTarget());
        }
        return true;
    }

    private boolean arrowShield() {
        if (!bot.blockArrows.isValue() || !shieldReady() || bot.tick < nextArrowShield || enemies.nearestDistance() < 4.5) return false;
        PlayerEntity archer = archer();
        if (archer == null) return false;
        int hand = handForShield();
        if (hand < 0) return false;
        bot.mode = PvPBot.Mode.BLOCK;
        state = "shield vs " + archer.getName().getString() + "'s bow";
        if (hand == 0) return true;
        faceShield(archer);
        if (!safeToUse()) return true;
        shieldFor = SHIELD_ARROWS;
        shieldFrom = archer;
        shieldStart = bot.tick;
        shieldHoldUntil = bot.tick + 6;
        bot.holdUse(true);
        bot.act("shield vs arrows");
        return true;
    }

    boolean keepShield() {
        if (threat != null && shieldFor != SHIELD_MACE && threat.eta() <= 10 + bot.pingTicks()
                && !threat.player().getMainHandStack().isIn(ItemTags.AXES)) {
            shieldFor = SHIELD_MACE;
            shieldFrom = threat.player();
            shieldStart = bot.tick;
            shieldHoldUntil = bot.tick + 3;
        }
        if (shieldFor == SHIELD_NONE) return false;
        if (shieldFor == SHIELD_MACE && threat != null) {
            shieldFrom = threat.player();
            shieldHoldUntil = bot.tick + 3;
        }
        if (shieldFor == SHIELD_ARROWS) {
            PlayerEntity archer = archer();
            if (archer != null) {
                shieldFrom = archer;
                shieldHoldUntil = bot.tick + 6;
            }
            if (enemies.nearestDistance() < 3.6) shieldHoldUntil = bot.tick - 1;
        }
        if (bot.tick > shieldHoldUntil || bot.tick - shieldStart > 80 || shieldFrom == null || !shieldFrom.isAlive()
                || !mc.player.getActiveItem().isOf(Items.SHIELD)) {
            if (shieldFor == SHIELD_ARROWS) nextArrowShield = bot.tick + 30;
            shieldFor = SHIELD_NONE;
            shieldFrom = null;
            return false;
        }
        bot.mode = PvPBot.Mode.BLOCK;
        state = shieldFor == SHIELD_MACE ? "shield vs mace" : "shield vs arrows";
        faceShield(shieldFrom);
        if (mc.player.isInLava()) leaveLava();
        return true;
    }

    private PlayerEntity archer() {
        for (PlayerEntity p : enemies.all()) {
            double distance = mc.player.distanceTo(p);
            if (distance < 6.0 || distance > 60.0) continue;
            boolean drawing = p.isUsingItem() && p.getActiveItem().isOf(Items.BOW) && p.getItemUseTime() >= 6;
            boolean loaded = loadedCrossbow(p.getMainHandStack()) || loadedCrossbow(p.getOffHandStack());
            if (!drawing && !loaded) continue;
            if (!facing(p, 12f) || !p.canSee(mc.player)) continue;
            return p;
        }
        return null;
    }

    private boolean shieldReady() {
        ItemStack offhand = mc.player.getOffHandStack();
        return offhand.isOf(Items.SHIELD) && !mc.player.getItemCooldownManager().isCoolingDown(offhand);
    }

    private int handForShield() {
        ItemStack held = mc.player.getMainHandStack();
        if (held.isEmpty() || held.isIn(ItemTags.SWORDS) || held.isIn(ItemTags.AXES) || held.isOf(Items.MACE)) return 1;
        int slot = bot.slotOf(PvPBot.WEAPONS);
        for (int i = 0; slot < 0 && i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isEmpty()) slot = i;
        }
        if (slot < 0) return -1;
        bot.click(mc.options.hotbarKeys[slot], "free hand for the shield");
        return 0;
    }

    private void faceShield(PlayerEntity from) {
        look(from.getBoundingBox().getCenter(), from, false, BotAim.angularSize(mc.player.getEyePos(), from.getBoundingBox()), true);
        aimPrecision = 0.6f;
    }

    boolean splashHeal() {
        if (!bot.potions.isValue() || bot.tick < potionWaitUntil) return false;
        int slot = potionSlot(Items.SPLASH_POTION, StatusEffects.INSTANT_HEALTH);
        if (slot < 0) slot = potionSlot(Items.SPLASH_POTION, StatusEffects.REGENERATION);
        if (slot < 0) return false;
        if (enemies.nearestDistance() < 4.5 && !bot.desperate()) return false;
        bot.mode = PvPBot.Mode.HEAL;
        state = "healing potion";
        if (!inHand(slot, "potion")) return true;
        look(below(0.12), POTION, false, 10f, true);
        if (mc.player.getPitch() >= 70f && readyToUse()) {
            bot.click(mc.options.useKey, "splash heal");
            potionWaitUntil = bot.tick + 12;
        }
        return true;
    }

    boolean roomToEat(double distance) {
        Vec3d eye = mc.player.getEyePos();
        for (PlayerEntity p : enemies.all()) {
            double d = CrystalPlanner.boxDistance(eye, p.getBoundingBox());
            if (d >= distance || d >= 3.6 && webbed(p)) continue;
            return false;
        }
        return true;
    }

    boolean pinnedNearby(double distance) {
        Vec3d eye = mc.player.getEyePos();
        boolean any = false;
        for (PlayerEntity p : enemies.all()) {
            if (CrystalPlanner.boxDistance(eye, p.getBoundingBox()) >= distance) continue;
            if (!webbed(p)) return false;
            any = true;
        }
        return any;
    }

    void lookUp() {
        Vec3d eye = mc.player.getEyePos();
        look(eye.add(Vec3d.fromPolar(-35f, mc.player.getYaw()).multiply(10)), UP, false, 10f, false);
    }

    private boolean healingInHotbar() {
        return bot.gappleSlot() >= 0 || potionSlot(Items.SPLASH_POTION, StatusEffects.INSTANT_HEALTH) >= 0;
    }

    static boolean isGoldenHead(ItemStack stack) {
        if (stack.isEmpty()) return false;
        String name = stack.getName().getString().replaceAll("§.", "").toLowerCase(Locale.ROOT);
        return name.contains("golden head") || name.contains("goldenhead") || name.contains("golden_head");
    }

    boolean offense() {
        return retreat() || arrowShield() || pickUp(false) || lavaStep() || webStep() || clearPathWeb()
                || crossbowShot() || bowStep() || buffs();
    }

    boolean idle() {
        return pickUp(false) || farShot() || loadCrossbow();
    }

    private boolean farShot() {
        farTarget = null;
        if (!bot.rangedWeapons.isValue()) return false;
        for (PlayerEntity p : enemies.all()) {
            if (mc.player.distanceTo(p) > 45.0) break;
            if (mc.player.canSee(p)) {
                farTarget = p;
                break;
            }
        }
        return farTarget != null && (crossbowShot() || bowStep());
    }

    private PlayerEntity shotTarget() {
        if (bot.target != null) return bot.target;
        return farTarget != null && farTarget.isAlive() && !farTarget.isRemoved() ? farTarget : null;
    }

    private double nearestThreat() {
        double best = 99;
        Vec3d eye = mc.player.getEyePos();
        for (PlayerEntity p : enemies.all()) {
            if (state(BlockPos.ofFloored(p.getEyePos())).isOf(Blocks.COBWEB)) continue;
            best = Math.min(best, CrystalPlanner.boxDistance(eye, p.getBoundingBox()));
        }
        return best;
    }

    boolean archerOnYou() {
        return archer() != null;
    }

    boolean readyToUse() {
        return clickReady(null, false);
    }

    private boolean retreat() {
        if (!bot.teamfights.isValue()) {
            retreating = false;
            return false;
        }
        float health = bot.health();
        float limit = bot.outnumberedHealth.getValue();
        int close = enemies.near(7.0);
        if (retreating) {
            if (enemies.near(12.0) < 2 || health > limit + 5f) retreating = false;
        } else if (close >= 2 && health <= limit) {
            retreating = true;
        }
        if (!retreating) {
            fightingBack = false;
            return false;
        }
        Vec3d threatAt = enemies.centroid(12.0);
        if (threatAt == null) {
            retreating = false;
            return false;
        }
        if (pearlOut(threatAt)) return true;
        double nearest = enemies.nearestDistance();
        if (nearest < 2.6) fightingBack = true;
        else if (nearest > 4.0) fightingBack = false;
        if (fightingBack) return false;
        Vec3d direction = escapeDirection(threatAt);
        if (direction == null) return false;
        bot.mode = PvPBot.Mode.RETREAT;
        state = "backing off (" + close + " on you)";
        Vec3d eye = mc.player.getEyePos();
        look(eye.add(direction.multiply(10)).add(0, -1.4, 0), RUN, false, 12f, false);
        aimPrecision = 0.8f;
        move = Move.TOWARD;
        movePoint = mc.player.getEntityPos().add(direction.multiply(10));
        moveSprint = true;
        moveSprintJump = true;
        return true;
    }

    private Vec3d escapeDirection(Vec3d from) {
        Vec3d away = Enemies.flat(mc.player.getEntityPos().subtract(from));
        if (away.lengthSquared() < 0.5) away = forward();
        float base = (float) Math.toDegrees(Math.atan2(-away.x, away.z));
        for (float offset : new float[]{0f, 25f, -25f, 50f, -50f, 80f, -80f}) {
            float yaw = (base + offset) * MathHelper.RADIANS_PER_DEGREE;
            Vec3d direction = new Vec3d(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
            if (pathSafe(direction, 4)) return direction;
        }
        return null;
    }

    private boolean pathSafe(Vec3d direction, int blocks) {
        Vec3d me = mc.player.getEntityPos();
        for (int i = 1; i <= blocks; i++) {
            Vec3d at = me.add(direction.multiply(i));
            BlockPos feet = BlockPos.ofFloored(at.x, me.y + 0.01, at.z);
            if (PvPBot.dangerous(state(feet)) || PvPBot.dangerous(state(feet.up())) || PvPBot.dangerous(state(feet.down()))) return false;
            boolean ground = false;
            for (int down = 0; down <= 3 && !ground; down++) {
                ground = !state(feet.down(down)).getCollisionShape(mc.world, feet.down(down)).isEmpty();
            }
            if (!ground) return false;
        }
        return true;
    }

    private boolean pearlOut(Vec3d threatAt) {
        if (!bot.escapePearls.isValue() || bot.health() < 7f || bot.tick < nextPearlTick) return false;
        int slot = bot.hotbarSlot(Items.ENDER_PEARL);
        if (slot < 0 || mc.player.getItemCooldownManager().isCoolingDown(mc.player.getInventory().getStack(slot))) return false;
        if (pearlRotation == null || bot.tick - pearlPlanTick > 10) {
            pearlRotation = planPearl(threatAt);
            pearlPlanTick = bot.tick;
        }
        if (pearlRotation == null) return false;
        bot.mode = PvPBot.Mode.RETREAT;
        state = "pearling out";
        if (!inHand(slot, "pearl")) return true;
        Vec3d eye = mc.player.getEyePos();
        look(eye.add(Vec3d.fromPolar(pearlRotation[1], pearlRotation[0]).multiply(12)), PEARL, false, 2f, true);
        float error = (float) Math.hypot(MathHelper.wrapDegrees(pearlRotation[0] - mc.player.getYaw()),
                pearlRotation[1] - mc.player.getPitch());
        if (error < 3f) {
            Vec3d land = Ballistics.pearl(mc.world, mc.player, mc.player.getYaw(), mc.player.getPitch());
            if (land != null && landingOk(land) && readyToUse()) {
                bot.click(mc.options.useKey, "pearl out");
                nextPearlTick = bot.tick + 30;
                pearlRotation = null;
            }
        }
        return true;
    }

    private float[] planPearl(Vec3d threatAt) {
        Vec3d away = Enemies.flat(mc.player.getEntityPos().subtract(threatAt));
        if (away.lengthSquared() < 0.5) away = forward();
        float base = (float) Math.toDegrees(Math.atan2(-away.x, away.z));
        float[] best = null;
        double bestScore = 0;
        for (float offset : new float[]{0f, 20f, -20f, 40f, -40f, 65f, -65f}) {
            for (float pitch : new float[]{-25f, -35f, -15f, -45f, -5f}) {
                float yaw = base + offset;
                Vec3d land = Ballistics.pearl(mc.world, mc.player, yaw, pitch);
                if (land == null || !landingOk(land)) continue;
                double score = nearestEnemyTo(land) - Math.abs(offset) * 0.04;
                if (score > bestScore) {
                    bestScore = score;
                    best = new float[]{yaw, pitch};
                }
            }
        }
        return best;
    }

    private boolean landingOk(Vec3d land) {
        if (nearestEnemyTo(land) < 10.0) return false;
        BlockHitResult below = mc.world.raycast(new RaycastContext(land.add(0, 0.2, 0), land.add(0, -5, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, mc.player));
        if (below.getType() == HitResult.Type.MISS) return false;
        BlockPos ground = below.getBlockPos();
        if (PvPBot.dangerous(state(ground)) || mc.world.getFluidState(ground).isIn(FluidTags.LAVA)) return false;
        BlockPos cell = BlockPos.ofFloored(land);
        return !PvPBot.dangerous(state(cell)) && !PvPBot.dangerous(state(cell.up()));
    }

    private double nearestEnemyTo(Vec3d pos) {
        double best = 99;
        for (PlayerEntity p : enemies.all()) best = Math.min(best, p.getEntityPos().distanceTo(pos));
        return best;
    }

    private boolean webStep() {
        if (!bot.cobwebs.isSelected("Smart") || !myWebs.isEmpty()) {
            webVictim = null;
            return false;
        }
        int slot = bot.hotbarSlot(Items.COBWEB);
        if (slot < 0) {
            webVictim = null;
            return false;
        }
        boolean going = webVictim != null && bot.tick - webStart <= 14 && webVictim.isAlive() && !webbed(webVictim);
        if (!going) {
            webVictim = null;
            if (bot.tick < nextWebTick) return false;
            PlayerEntity victim = secondComing();
            String why = victim == null ? null : "holding off " + victim.getName().getString();
            if (victim == null) {
                why = webReason(bot.target);
                if (why != null) victim = bot.target;
            }
            if (victim == null) return false;
            webVictim = victim;
            webWhy = why;
            webStart = bot.tick;
            webAimTicks = 0;
        }
        WebSpot spot = planWeb(webVictim);
        if (spot == null) {
            webVictim = null;
            nextWebTick = bot.tick + 20;
            return false;
        }
        bot.mode = PvPBot.Mode.WEB;
        state = "cobweb: " + webWhy;
        if (!inHand(slot, "cobweb")) return true;
        BlockHitResult hit = crosshairBlock();
        boolean good = hit != null && !interactive(state(hit.getBlockPos())) && goodWebCell(placeCell(hit), webVictim);
        look(spot.point(), WEB, good, spot.size(), false);
        webAimTicks = good ? webAimTicks + 1 : 0;
        if (good && webAimTicks >= (bot.humanize.getValue() > 0.4f ? 2 : 1)) {
            bot.click(mc.options.useKey, "cobweb (" + webWhy + ")");
            webVictim = null;
            nextWebTick = bot.tick + 45 + ThreadLocalRandom.current().nextInt(35);
        }
        return true;
    }

    private String webReason(PlayerEntity t) {
        if (t == null || webbed(t) || t.isTouchingWater() || t.isInLava() || t.isClimbing()) return null;
        if (feetLevel(t) == Integer.MIN_VALUE) return null;
        double distance = bot.distanceToTarget();
        double flat = Math.hypot(t.getX() - mc.player.getX(), t.getZ() - mc.player.getZ());
        if (distance > 4.2 || flat < 1.1) return null;
        int ready = bot.ticksToReady(mc.player.getAttackCooldownProgress(0.5f));
        if (t.getMainHandStack().isOf(Items.MACE)) return "mace pinned";
        if (bot.theirCombo >= 2) return "combo breaker";
        if (bot.health() <= bot.eatHealth.getValue() && healingInHotbar()) return "room to heal";
        if (bot.tracker.closingSpeed(mc.player.getEntityPos()) < -0.1 && bot.targetHealth() <= 10f && distance > 2.5) return "no running";
        if (ready >= 10 && distance >= 2.0 && distance <= 3.9 && bot.critMode()) return "crit trap";
        return null;
    }

    private PlayerEntity secondComing() {
        if (!bot.teamfights.isValue() || bot.target == null) return null;
        Vec3d eye = mc.player.getEyePos();
        for (PlayerEntity p : enemies.all()) {
            if (p == bot.target || webbed(p) || feetLevel(p) == Integer.MIN_VALUE) continue;
            double distance = CrystalPlanner.boxDistance(eye, p.getBoundingBox());
            if (distance > 4.2 || distance < 1.5) continue;
            if (distance > 3.2 && enemies.tracker(p).closingSpeed(mc.player.getEntityPos()) < 0.05) continue;
            return p;
        }
        return null;
    }

    private WebSpot planWeb(PlayerEntity p) {
        int y = feetLevel(p);
        if (y == Integer.MIN_VALUE) return null;
        TargetTracker tracker = trackerOf(p);
        Vec3d now = p.getEntityPos(), soon = tracker.predict(2.0 + bot.pingTicks() * 0.5);
        Box box = p.getBoundingBox();
        Set<BlockPos> cells = new LinkedHashSet<>();
        addFeetCells(cells, box.offset(soon.x - now.x, 0, soon.z - now.z), y);
        addFeetCells(cells, box, y);
        Vec3d eye = mc.player.getEyePos();
        Vec3d look = mc.player.getRotationVector();
        double reach = mc.player.getBlockInteractionRange() - 0.2;
        List<Entity> blockers = mc.world.getOtherEntities(mc.player, mc.player.getBoundingBox().expand(7.0),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());
        WebSpot best = null;
        double bestAngle = Double.MAX_VALUE;
        for (BlockPos cell : cells) {
            if (!canHoldWeb(cell, true)) continue;
            BlockPos support = cell.down();
            BlockState under = state(support);
            if (interactive(under)) continue;
            VoxelShape shape = under.getOutlineShape(mc.world, support);
            if (shape.isEmpty()) continue;
            Box top = shape.getBoundingBox();
            double faceY = support.getY() + top.maxY;
            for (double fx = 0.15; fx < 0.9; fx += 0.35) {
                for (double fz = 0.15; fz < 0.9; fz += 0.35) {
                    Vec3d point = new Vec3d(support.getX() + MathHelper.lerp(fx, top.minX, top.maxX), faceY,
                            support.getZ() + MathHelper.lerp(fz, top.minZ, top.maxZ));
                    if (eye.distanceTo(point) > reach || !webLandsIn(eye, point, cell, blockers)) continue;
                    double angle = Math.acos(MathHelper.clamp(point.subtract(eye).normalize().dotProduct(look), -1.0, 1.0));
                    if (angle < bestAngle) {
                        bestAngle = angle;
                        best = new WebSpot(point, BotAim.angularSize(eye, new Box(cell)) * 0.6f);
                    }
                }
            }
        }
        return best;
    }

    private boolean webLandsIn(Vec3d eye, Vec3d point, BlockPos cell, List<Entity> blockers) {
        Vec3d end = point.add(point.subtract(eye).normalize().multiply(0.08));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK || !placeCell(hit).equals(cell) || interactive(state(hit.getBlockPos()))) return false;
        double blockDistance = eye.squaredDistanceTo(hit.getPos());
        for (Entity e : blockers) {
            Box box = e.getBoundingBox();
            if (box.contains(eye)) return false;
            Optional<Vec3d> entry = box.raycast(eye, end);
            if (entry.isPresent() && eye.squaredDistanceTo(entry.get()) < blockDistance) return false;
        }
        return true;
    }

    private boolean goodWebCell(BlockPos cell, PlayerEntity p) {
        if (!canHoldWeb(cell, true)) return false;
        int y = feetLevel(p);
        if (cell.getY() != y && !(cell.getY() == y + 1 && p.getY() - y > 0.2)) return false;
        Box cellBox = new Box(cell);
        Box box = p.getBoundingBox();
        Vec3d v = trackerOf(p).velocity();
        return box.intersects(cellBox) || box.offset(v.x * 3, 0, v.z * 3).intersects(cellBox);
    }

    private boolean canHoldWeb(BlockPos cell, boolean notNearUs) {
        BlockState s = state(cell);
        if (!(s.isAir() || s.isReplaceable()) || !s.getFluidState().isEmpty()) return false;
        return !notNearUs || !touches(mc.player.getBoundingBox().expand(0.3, 0, 0.3), cell);
    }

    private int feetLevel(PlayerEntity p) {
        if (p.isOnGround()) return MathHelper.floor(p.getY() + 0.01);
        BlockHitResult ground = mc.world.raycast(new RaycastContext(p.getEntityPos(), p.getEntityPos().add(0, -1.4, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        return ground.getType() == HitResult.Type.MISS ? Integer.MIN_VALUE : MathHelper.floor(ground.getPos().y + 0.01);
    }

    private static void addFeetCells(Set<BlockPos> cells, Box box, int y) {
        for (int x = MathHelper.floor(box.minX + 0.02); x <= MathHelper.floor(box.maxX - 0.02); x++) {
            for (int z = MathHelper.floor(box.minZ + 0.02); z <= MathHelper.floor(box.maxZ - 0.02); z++) {
                cells.add(new BlockPos(x, y, z));
            }
        }
    }

    private boolean clearPathWeb() {
        if (bot.cobwebs.isSelected("Off") || bot.target == null) {
            pathWeb = null;
            return false;
        }
        if (pathWeb != null) {
            boolean gone = !state(pathWeb).isOf(Blocks.COBWEB);
            boolean stuck = bot.tick - pathWebStart > 24 || pathWebMiss > 6 || !pathWebMining && bot.distanceToTarget() <= 3.2;
            if (gone || stuck) {
                if (stuck && !gone) pathWebBlockedUntil = bot.tick + 60;
                pathWeb = null;
            }
        }
        if (pathWeb == null) {
            pathWebMining = false;
            pathWebMiss = 0;
            if (bot.tick < pathWebBlockedUntil || bot.distanceToTarget() <= 3.2) return false;
            Vec3d me = mc.player.getEntityPos();
            Vec3d direction = Enemies.flat(bot.target.getEntityPos().subtract(me));
            for (double step = 0.7; step <= 1.6 && pathWeb == null; step += 0.45) {
                Vec3d at = me.add(direction.multiply(step));
                BlockPos feet = BlockPos.ofFloored(at.x, me.y + 0.01, at.z);
                if (state(feet).isOf(Blocks.COBWEB)) pathWeb = feet;
                else if (state(feet.up()).isOf(Blocks.COBWEB)) pathWeb = feet.up();
            }
            if (pathWeb == null) return false;
            pathWebStart = bot.tick;
        }
        int tool = webTool();
        if (tool < 0) {
            pathWeb = null;
            return false;
        }
        bot.mode = PvPBot.Mode.WEB;
        state = "cutting through a web";
        move = Move.STAND;
        if (!inHand(tool, "web breaker")) return true;
        BlockHitResult hit = crosshairBlock();
        boolean onIt = hit != null && hit.getBlockPos().equals(pathWeb);
        look(Vec3d.ofCenter(pathWeb), BREAK, onIt, BotAim.angularSize(mc.player.getEyePos(), new Box(pathWeb)), false);
        if (onIt) {
            attackHeld = true;
            pathWebMining = true;
            pathWebMiss = 0;
        } else {
            pathWebMiss++;
        }
        return true;
    }

    private boolean lavaStep() {
        if (!bot.lavaBuckets.isValue() || fastLava()) return false;
        int slot = bot.hotbarSlot(Items.LAVA_BUCKET);
        PlayerEntity t = bot.target;
        if (slot < 0 || t == null) return false;
        boolean going = bot.tick - lavaStart <= 12;
        if (!going) {
            if (bot.tick < nextLavaTick || !lavaWanted(t)) return false;
            lavaStart = bot.tick;
            lavaAimTicks = 0;
        }
        Vec3d point = lavaPoint(t);
        if (point == null) {
            lavaStart = -100;
            nextLavaTick = bot.tick + 20;
            return false;
        }
        bot.mode = PvPBot.Mode.UTILITY;
        state = "lava on " + t.getName().getString();
        if (!inHand(slot, "lava")) return true;
        BlockHitResult hit = bucketRay(false);
        BlockPos pour = pourCell(hit);
        boolean good = pour != null && lavaCellOk(pour, t) && clickReady(hit, false);
        look(point, LAVA, good, 6f, false);
        lavaAimTicks = good ? lavaAimTicks + 1 : 0;
        if (good && lavaAimTicks >= 2) {
            bot.click(mc.options.useKey, "lava");
            remember(pour, true, 16 + ThreadLocalRandom.current().nextInt(6));
            nextLavaTick = bot.tick + 140 + ThreadLocalRandom.current().nextInt(80);
            lavaStart = -100;
        } else if (bot.tick - lavaStart >= 12) {
            lavaStart = -100;
            nextLavaTick = bot.tick + 30;
        }
        return true;
    }

    private boolean lavaWanted(PlayerEntity t) {
        if (!t.isOnGround() || t.isTouchingWater() || t.isInLava() || t.isOnFire() || webbed(t)) return false;
        if (!mc.player.isOnGround() || mc.player.isTouchingWater()) return false;
        double distance = bot.distanceToTarget();
        double flat = Math.hypot(t.getX() - mc.player.getX(), t.getZ() - mc.player.getZ());
        if (distance < 2.0 || distance > 4.1 || flat < 2.0) return false;
        return bot.ticksToReady(mc.player.getAttackCooldownProgress(0.5f)) >= 10;
    }

    private Vec3d lavaPoint(PlayerEntity t) {
        BlockPos cell = BlockPos.ofFloored(t.getX(), t.getY() + 0.01, t.getZ());
        BlockPos support = cell.down();
        BlockState under = state(support);
        if (interactive(under)) return null;
        VoxelShape shape = under.getOutlineShape(mc.world, support);
        if (shape.isEmpty()) return null;
        Box top = shape.getBoundingBox();
        double faceY = support.getY() + top.maxY;
        Vec3d eye = mc.player.getEyePos();
        double reach = mc.player.getBlockInteractionRange() - 0.2;
        Vec3d best = null;
        double bestDistance = Double.MAX_VALUE;
        for (double fx = 0.2; fx < 0.9; fx += 0.3) {
            for (double fz = 0.2; fz < 0.9; fz += 0.3) {
                Vec3d point = new Vec3d(support.getX() + MathHelper.lerp(fx, top.minX, top.maxX), faceY,
                        support.getZ() + MathHelper.lerp(fz, top.minZ, top.maxZ));
                double distance = eye.distanceTo(point);
                if (distance > reach || distance >= bestDistance) continue;
                Vec3d end = point.add(point.subtract(eye).normalize().multiply(0.08));
                BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.OUTLINE,
                        RaycastContext.FluidHandling.NONE, mc.player));
                BlockPos pour = pourCell(hit);
                if (pour == null || !pour.equals(cell)) continue;
                best = point;
                bestDistance = distance;
            }
        }
        return best;
    }

    private boolean lavaCellOk(BlockPos pour, PlayerEntity t) {
        BlockState s = state(pour);
        if (!(s.isAir() || s.canBucketPlace(Fluids.LAVA)) || !s.getFluidState().isEmpty()) return false;
        if (!t.getBoundingBox().intersects(new Box(pour))) return false;
        Box me = mc.player.getBoundingBox();
        double gapX = Math.max(0, Math.max(pour.getX() - me.maxX, me.minX - (pour.getX() + 1)));
        double gapZ = Math.max(0, Math.max(pour.getZ() - me.maxZ, me.minZ - (pour.getZ() + 1)));
        return Math.hypot(gapX, gapZ) >= 1.0 && pour.getY() <= mc.player.getBlockPos().getY() + 1;
    }

    private boolean bowStep() {
        if (!bot.rangedWeapons.isValue() || bot.tick < rangedBlockedUntil) return false;
        PlayerEntity t = shotTarget();
        int slot = bot.hotbarSlot(Items.BOW);
        if (slot < 0 || t == null || mc.player.getProjectileType(mc.player.getInventory().getStack(slot)).isEmpty()) return false;
        String why = rangedReason(t, 9.0);
        if (why == null || t.isBlocking() && facing(t, 70f)) return false;
        double gap = mc.player.distanceTo(t) - 4.0;
        double closing = trackerOf(t).closingSpeed(mc.player.getEntityPos());
        if (closing > 0.05 && gap / closing < 24) return false;
        Lead lead = lead(t, Ballistics.BOW_SPEED, true);
        if (lead == null) return false;
        bot.mode = PvPBot.Mode.RANGED;
        state = "bow: " + why;
        if (!inHand(slot, "bow")) {
            drawWaitTicks = 0;
            return true;
        }
        if (useCooldown() <= 0 && ++drawWaitTicks > 3) {
            rangedBlockedUntil = bot.tick + 40;
            drawWaitTicks = 0;
            return false;
        }
        look(lead.look(), BOW, false, Math.max(0.6f, lead.size()), false);
        aimRef = t.getBoundingBox().getCenter();
        if (safeToUse()) {
            bot.holdUse(true);
            drawStartTick = bot.tick;
            aimedTicks = 0;
            lostSightTicks = 0;
            extraDraw = ThreadLocalRandom.current().nextInt(5);
        }
        return true;
    }

    void bowTick() {
        PlayerEntity t = shotTarget();
        int used = mc.player.getItemUseTime();
        bot.mode = PvPBot.Mode.RANGED;
        move = Move.STRAFE;
        drawWaitTicks = 0;
        if (nearestThreat() < 4.5) {
            Lead quick = t == null ? null : lead(t, Math.min(1f, BowItemPull.progress(used)) * Ballistics.BOW_SPEED, true);
            if (used >= 12 && quick != null && errorTo(quick) <= tolerance(quick) * 3f) {
                bot.holdUse(false);
                bot.act("quick shot");
            } else {
                cancelDraw();
            }
            return;
        }
        lostSightTicks = t != null && mc.player.canSee(t) ? 0 : lostSightTicks + 1;
        Lead lead = t == null || lostSightTicks > 0 ? null : lead(t, Ballistics.BOW_SPEED, true);
        if (lead == null) {
            state = "bow: waiting for a shot";
            if (lostSightTicks > 30 || used > 140) cancelDraw();
            else bot.holdUse(true);
            return;
        }
        float error = errorTo(lead);
        look(lead.look(), BOW, error < lead.size() * 0.5f, Math.max(0.6f, lead.size()), false);
        aimRef = t.getBoundingBox().getCenter();
        aimedTicks = error <= tolerance(lead) ? aimedTicks + 1 : 0;
        boolean drawn = used >= 20 + extraDraw;
        boolean shielded = t.isBlocking() && facing(t, 70f);
        state = String.format(Locale.ROOT, "bow %d/20 (%.1f off)", Math.min(used, 20), error);
        if (drawn && !shielded && (aimedTicks >= 2 || used > 70 && error <= tolerance(lead) * 2.5f)) {
            bot.holdUse(false);
            bot.act("bow shot");
            aimedTicks = 0;
        } else if (used > 140) {
            cancelDraw();
        } else {
            bot.holdUse(true);
        }
    }

    void cancelDraw() {
        if (mc.player.getActiveHand() == Hand.OFF_HAND) {
            bot.holdUse(false);
            return;
        }
        int weapon = bot.slotOf(PvPBot.WEAPONS);
        int selected = mc.player.getInventory().getSelectedSlot();
        int other = weapon >= 0 && weapon != selected ? weapon : (selected + 1) % 9;
        bot.click(mc.options.hotbarKeys[other], "put the bow away");
        rangedBlockedUntil = bot.tick + 20;
    }

    private boolean crossbowShot() {
        if (!bot.rangedWeapons.isValue()) return false;
        PlayerEntity t = shotTarget();
        int slot = -1;
        for (int i = 0; i < 9 && slot < 0; i++) {
            if (loadedCrossbow(mc.player.getInventory().getStack(i))) slot = i;
        }
        boolean aiming = crossbowAiming && mc.player.getMainHandStack().isOf(Items.CROSSBOW);
        crossbowAiming = false;
        if (slot < 0 || t == null) return false;
        double distance = mc.player.distanceTo(t);
        if (distance < (aiming ? 3.0 : 5.0) || distance > 34.0 || !mc.player.canSee(t)) return false;
        if (!aiming && CrystalPlanner.boxDistance(mc.player.getEyePos(), t.getBoundingBox()) <= 3.4) return false;
        for (PlayerEntity p : enemies.all()) {
            if (p != t && mc.player.distanceTo(p) < 4.5) return false;
        }
        if (t.isBlocking() && facing(t, 70f)) return false;
        Lead lead = lead(t, Ballistics.CROSSBOW_SPEED, false);
        if (lead == null) return false;
        bot.mode = PvPBot.Mode.RANGED;
        state = "crossbow";
        if (!inHand(slot, "crossbow")) {
            aimedTicks = 0;
            return true;
        }
        crossbowAiming = true;
        float error = errorTo(lead);
        look(lead.look(), BOW, error < lead.size() * 0.5f, Math.max(0.6f, lead.size()), false);
        aimRef = t.getBoundingBox().getCenter();
        aimedTicks = error <= tolerance(lead) ? aimedTicks + 1 : 0;
        if (aimedTicks >= 2 && safeToUse()) {
            bot.click(mc.options.useKey, "crossbow shot");
            aimedTicks = 0;
            crossbowAiming = false;
        }
        return true;
    }

    private boolean loadCrossbow() {
        if (!bot.rangedWeapons.isValue() || bot.tick < rangedBlockedUntil || enemies.nearestDistance() < 12.0) return false;
        int slot = -1;
        for (int i = 0; i < 9 && slot < 0; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isOf(Items.CROSSBOW) && !CrossbowItem.isCharged(stack) && !mc.player.getProjectileType(stack).isEmpty()) slot = i;
        }
        if (slot < 0) return false;
        bot.mode = PvPBot.Mode.RANGED;
        state = "loading the crossbow";
        if (!inHand(slot, "crossbow")) {
            drawWaitTicks = 0;
            return true;
        }
        if (useCooldown() <= 0 && ++drawWaitTicks > 3) {
            rangedBlockedUntil = bot.tick + 60;
            drawWaitTicks = 0;
            return false;
        }
        if (readyToUse()) {
            bot.holdUse(true);
            drawStartTick = bot.tick;
        }
        return true;
    }

    void crossbowTick() {
        drawWaitTicks = 0;
        ItemStack held = mc.player.getStackInHand(mc.player.getActiveHand());
        bot.mode = PvPBot.Mode.RANGED;
        state = "loading the crossbow";
        boolean loaded = CrossbowItem.isCharged(held);
        boolean tooLong = mc.player.getItemUseTime() > CrossbowItem.getPullTime(held, mc.player) + 40;
        bot.holdUse(!loaded && !tooLong && nearestThreat() >= 5.0);
    }

    private String rangedReason(PlayerEntity t, double minDistance) {
        double distance = mc.player.distanceTo(t);
        if (distance > 48.0 || !mc.player.canSee(t)) return null;
        for (PlayerEntity p : enemies.all()) {
            if (p != t && mc.player.distanceTo(p) < 6.0) return null;
        }
        double flat = Math.hypot(t.getX() - mc.player.getX(), t.getZ() - mc.player.getZ());
        if (t.getY() - mc.player.getY() >= 3.0 && flat <= 6.0 && distance >= 3.5) return "up high";
        if (distance >= minDistance) return "far";
        if (distance >= 6.0 && trackerOf(t).closingSpeed(mc.player.getEntityPos()) < -0.12) return "running";
        Box box = t.getBoundingBox();
        double top = webTop(box);
        if (!Double.isNaN(top) && (distance >= 5.0 || top >= box.maxY - 0.15)) return "stuck in a web";
        return null;
    }

    private Lead lead(PlayerEntity t, double speed, boolean carries) {
        if (speed < 0.3) return null;
        TargetTracker tracker = trackerOf(t);
        Vec3d origin = new Vec3d(mc.player.getX(), mc.player.getEyeY() - 0.1, mc.player.getZ());
        Vec3d carried = carries ? Ballistics.carried(mc.player) : Vec3d.ZERO;
        Box box = t.getBoundingBox();
        double ticks = origin.distanceTo(box.getCenter()) / speed;
        double latency = bot.pingTicks() * 0.5 + 1.5;
        Ballistics.Shot shot = null;
        Vec3d point = null;
        for (int i = 0; i < 3; i++) {
            Vec3d feet = tracker.predict(ticks + latency);
            point = new Vec3d(feet.x - carried.x * ticks, feet.y + (box.maxY - box.minY) * 0.55, feet.z - carried.z * ticks);
            shot = Ballistics.arrow(Math.hypot(point.x - origin.x, point.z - origin.z), point.y - origin.y, speed);
            if (shot == null) return null;
            ticks = shot.ticks();
        }
        float yaw = (float) Math.toDegrees(Math.atan2(point.z - origin.z, point.x - origin.x)) - 90f;
        if (!Ballistics.clearArrow(mc.world, mc.player, yaw, shot.pitch(), speed, ticks, carried)) return null;
        Vec3d eye = mc.player.getEyePos();
        return new Lead(eye.add(Vec3d.fromPolar(shot.pitch(), yaw).multiply(16)), yaw, shot.pitch(), BotAim.angularSize(eye, box));
    }

    private float errorTo(Lead lead) {
        return (float) Math.hypot(MathHelper.wrapDegrees(lead.yaw() - mc.player.getYaw()), lead.pitch() - mc.player.getPitch());
    }

    private static float tolerance(Lead lead) {
        return Math.max(0.35f, lead.size() * 0.3f);
    }

    private static boolean loadedCrossbow(ItemStack stack) {
        return stack.isOf(Items.CROSSBOW) && CrossbowItem.isCharged(stack);
    }

    private static final class BowItemPull {
        static float progress(int ticks) {
            float f = ticks / 20f;
            f = (f * f + f * 2f) / 3f;
            return Math.min(f, 1f);
        }
    }

    private boolean buffs() {
        if (!bot.potions.isValue() || enemies.nearestDistance() < 11.0
                || bot.tracker.closingSpeed(mc.player.getEntityPos()) > 0.15) return false;
        List<RegistryEntry<StatusEffect>> wanted = List.of(StatusEffects.STRENGTH, StatusEffects.SPEED);
        for (RegistryEntry<StatusEffect> effect : wanted) {
            if (mc.player.hasStatusEffect(effect)) continue;
            int slot = potionSlot(Items.POTION, effect);
            if (slot < 0) continue;
            bot.mode = PvPBot.Mode.HEAL;
            state = "drinking a potion";
            if (!inHand(slot, "potion")) return true;
            if (readyToUse()) {
                bot.holdUse(true);
                bot.act("drinking");
            }
            return true;
        }
        return false;
    }

    private int potionSlot(Item item, RegistryEntry<StatusEffect> effect) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (!stack.isOf(item)) continue;
            PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
            if (contents == null) continue;
            for (StatusEffectInstance instance : contents.getEffects()) {
                if (instance.getEffectType().value() == effect.value()) return slot;
            }
        }
        return -1;
    }

    List<BlockPos> websIn(Box box) {
        List<BlockPos> webs = new ArrayList<>();
        Box b = box.contract(1.0E-4);
        for (BlockPos pos : BlockPos.iterate(MathHelper.floor(b.minX), MathHelper.floor(b.minY), MathHelper.floor(b.minZ),
                MathHelper.floor(b.maxX), MathHelper.floor(b.maxY), MathHelper.floor(b.maxZ))) {
            if (mc.world.getBlockState(pos).isOf(Blocks.COBWEB)) webs.add(pos.toImmutable());
        }
        return webs;
    }

    boolean webbed(PlayerEntity p) {
        return !websIn(p.getBoundingBox()).isEmpty();
    }

    double webTop(Box box) {
        double top = Double.NaN;
        for (BlockPos web : websIn(box)) top = Double.isNaN(top) ? web.getY() + 1 : Math.max(top, web.getY() + 1);
        return top;
    }

    private TargetTracker trackerOf(PlayerEntity p) {
        return p == bot.target ? bot.tracker : enemies.tracker(p);
    }

    private boolean inHand(int slot, String what) {
        if (mc.player.getInventory().getSelectedSlot() == slot) return true;
        bot.click(mc.options.hotbarKeys[slot], "select " + what);
        return false;
    }

    private void look(Vec3d point, Object key, boolean onIt, float size, boolean quick) {
        aimPoint = point;
        aimRef = point;
        aimKey = key;
        aimOnIt = onIt;
        aimSize = size;
        aimPrecision = 1f;
        if (quick && key != lastKey) bot.aim.quickFlick(0.08f, 0.14f);
    }

    private Vec3d below(double ahead) {
        return new Vec3d(mc.player.getX(), Math.floor(mc.player.getY() + 0.01), mc.player.getZ()).add(forward().multiply(ahead));
    }

    private Vec3d forward() {
        return Vec3d.fromPolar(0f, mc.player.getYaw());
    }

    private BlockState state(BlockPos pos) {
        return mc.world.getBlockState(pos);
    }

    private BlockHitResult crosshairBlock() {
        return mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private boolean hitReady() {
        PlayerEntity t = bot.target;
        return t != null && bot.crosshairEntity() == t && bot.attackAllowed()
                && mc.player.getAttackCooldownProgress(0.5f) >= bot.hitCooldown.getValue();
    }

    private BlockHitResult bucketRay(boolean empty) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d end = eye.add(mc.player.getRotationVector().multiply(mc.player.getBlockInteractionRange()));
        return mc.world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.OUTLINE,
                empty ? RaycastContext.FluidHandling.SOURCE_ONLY : RaycastContext.FluidHandling.NONE, mc.player));
    }

    private BlockPos pourCell(BlockHitResult hit) {
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) return null;
        return hit.getBlockPos().offset(hit.getSide());
    }

    private boolean clickReady(BlockHitResult hit, boolean water) {
        BlockHitResult cross = crosshairBlock();
        BlockState at = hit == null || hit.getType() != HitResult.Type.BLOCK ? null : state(hit.getBlockPos());
        boolean risky = at != null && (interactive(at) || water && at.getBlock() instanceof FluidFillable)
                || cross != null && interactive(state(cross.getBlockPos()));
        if (!risky) return true;
        moveSneak = true;
        if (move == Move.NONE) move = Move.STAND;
        return sneakTicks >= 2;
    }

    private int useCooldown() {
        return ((MinecraftClientClickAccessor) mc).amberware$getItemUseCooldown();
    }

    private BlockPos placeCell(BlockHitResult hit) {
        return state(hit.getBlockPos()).isReplaceable() ? hit.getBlockPos() : hit.getBlockPos().offset(hit.getSide());
    }

    private boolean canTakeWater(BlockPos cell) {
        BlockState s = state(cell);
        return s.isAir() || s.canBucketPlace(Fluids.WATER) || s.getBlock() instanceof FluidFillable;
    }

    private boolean waterWorks(BlockPos pos) {
        return !mc.world.getEnvironmentAttributes().getAttributeValue(EnvironmentAttributes.WATER_EVAPORATES_GAMEPLAY, pos);
    }

    private boolean fastLava() {
        return mc.world.getEnvironmentAttributes().getAttributeValue(EnvironmentAttributes.FAST_LAVA_GAMEPLAY);
    }

    private int waterSlot() {
        return bot.hotbarSlot(Items.WATER_BUCKET);
    }

    private static boolean touches(Box box, BlockPos cell) {
        return box.intersects(new Box(cell));
    }

    private boolean facing(PlayerEntity p, float degrees) {
        float yawTo = BotAim.rotationTo(p.getEyePos(), mc.player.getEyePos())[0];
        return Math.abs(MathHelper.wrapDegrees(yawTo - p.getHeadYaw())) <= degrees;
    }

    boolean safeToUse() {
        BlockHitResult hit = crosshairBlock();
        return hit == null || !interactive(state(hit.getBlockPos()));
    }

    static boolean interactive(BlockState state) {
        Block b = state.getBlock();
        return b instanceof BlockEntityProvider || b instanceof DoorBlock || b instanceof TrapdoorBlock || b instanceof FenceGateBlock
                || b instanceof ButtonBlock || b instanceof LeverBlock || b instanceof AbstractRedstoneGateBlock || b instanceof NoteBlock
                || b instanceof CraftingTableBlock || b instanceof AnvilBlock || b instanceof BedBlock || b instanceof CakeBlock
                || b instanceof ComposterBlock || b instanceof AbstractCauldronBlock || b instanceof FlowerPotBlock
                || b instanceof RedstoneWireBlock || b instanceof DragonEggBlock || b instanceof GrindstoneBlock
                || b instanceof StonecutterBlock || b instanceof LoomBlock || b instanceof CartographyTableBlock
                || b instanceof SmithingTableBlock || b instanceof RespawnAnchorBlock || b instanceof SweetBerryBushBlock
                || b instanceof AbstractCandleBlock || b instanceof CandleCakeBlock;
    }
}
