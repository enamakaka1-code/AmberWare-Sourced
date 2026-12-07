package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.ColorUtil;
import amberware.util.inventory.InventoryUtils;
import amberware.util.render.Render3D;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.DamageUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.explosion.ExplosionImpl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class CrystalAura extends ModuleStructure {
    private static final double CRYSTAL_POWER = 6.0;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Direction[] STRICT_FACES = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN};
    private static final int SEQUENTIAL_TIMEOUT = 10;
    private static final double SOUND_SYNC_RANGE = 6.0;

    private final SliderSettings targetRange = new SliderSettings("Target Range", "How far away an enemy can be to get targeted").range(4f, 16f).setValue(10f);
    private final SliderSettings placeRange = new SliderSettings("Place Range", "How far from your eyes a crystal can be placed").range(2f, 6f).setValue(4.5f);
    private final SliderSettings breakRange = new SliderSettings("Break Range", "How far from your eyes a crystal can be hit").range(2f, 6f).setValue(4.5f);
    private final SliderSettings minDamage = new SliderSettings("Min Damage", "Least damage to the enemy worth placing or breaking for").range(0f, 20f).setValue(6f);
    private final SliderSettings maxSelfDamage = new SliderSettings("Max Self Damage", "Most damage you accept taking yourself").range(0f, 20f).setValue(8f);
    private final SliderSettings facePlace = new SliderSettings("Face Place HP", "When the enemy has this much health or less, any damage counts").range(0f, 20f).setValue(8f);
    private final SliderSettings placeDelay = new SliderSettings("Place Delay", "Ticks between placements (0 = every tick)").range(0, 10).setValue(1f);
    private final SliderSettings breakDelay = new SliderSettings("Break Delay", "Ticks between breaks (0 = every tick)").range(0, 10).setValue(1f);
    private final BooleanSetting antiSuicide = new BooleanSetting("Anti Suicide", "Never place or break a crystal that would kill you").setValue(true);
    private final BooleanSetting autoSwitch = new BooleanSetting("Auto Switch", "Switches to crystals in your hotbar when you aren't holding any").setValue(true);
    private final BooleanSetting silentSwap = new BooleanSetting("Silent Swap", "Swaps to crystals only for the placement and back, so your held slot never changes").setValue(false);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends a look packet towards each crystal or spot before using it").setValue(true);
    private final SliderSettings yawStep = new SliderSettings("Yaw Step", "Most degrees the yaw may turn per tick; waits until aligned (0 = off)").range(0, 180).setValue(0f).visible(rotate::isValue);
    private final BooleanSetting strictDirection = new BooleanSetting("Strict Direction", "Only places on a block face you can actually see").setValue(false);
    private final BooleanSetting idPredict = new BooleanSetting("ID Predict", "Hits the crystal you just placed before the server confirms it exists").setValue(false);
    private final BooleanSetting sequential = new BooleanSetting("Sequential", "Waits for the last crystal to break before placing the next one").setValue(false);
    private final BooleanSetting inhibit = new BooleanSetting("Inhibit", "Doesn't hit the same crystal again while waiting for it to break").setValue(false);
    private final SliderSettings inhibitTicks = new SliderSettings("Inhibit Ticks", "How many ticks to leave an already hit crystal alone").range(1, 20).setValue(5f).visible(inhibit::isValue);
    private final BooleanSetting setDead = new BooleanSetting("SetDead", "Removes a crystal on your side right after hitting it").setValue(false);
    private final BooleanSetting soundSync = new BooleanSetting("Sound Sync", "Removes nearby crystals on your side as soon as an explosion sound arrives").setValue(false);
    private final SliderSettings extrapolation = new SliderSettings("Extrapolation", "Ticks ahead to predict where the enemy moves when scoring spots").range(0, 5).setValue(0f);
    private final BooleanSetting pauseEating = new BooleanSetting("Pause While Eating", "Does nothing while you eat or drink").setValue(true);
    private final BooleanSetting render = new BooleanSetting("Render", "Draws a box on the spot it picked").setValue(true);
    private final ColorSetting color = new ColorSetting("Color", "Box colour").value(ColorUtil.getColor(255, 80, 80, 160)).visible(render::isValue);

    private int placeTicks, breakTicks, ticks;
    private BlockPos renderPos;
    private DamageSource explosionSource;
    private RegistryEntry<Enchantment> protection, blastProtection;

    private final AtomicInteger highestId = new AtomicInteger(-1);
    private ClientWorld trackedWorld;
    private final Map<Integer, Integer> hitCrystals = new HashMap<>();
    private BlockPos pendingPlace;
    private boolean pendingSeen;
    private int pendingTicks;
    private float serverYaw, serverPitch, yawBudget;
    private Vec3d targetOffset = Vec3d.ZERO;

    public CrystalAura() {
        super("CrystalAura", "Places and breaks end crystals on the best spot automatically", ModuleCategory.HVH);
        setSection("Crystal");
        settings(targetRange, placeRange, breakRange, minDamage, maxSelfDamage, facePlace, placeDelay, breakDelay,
                antiSuicide, autoSwitch, silentSwap, rotate, yawStep, strictDirection, idPredict, sequential,
                inhibit, inhibitTicks, setDead, soundSync, extrapolation, pauseEating, render, color);
    }

    @Override
    public void activate() {
        placeTicks = breakTicks = ticks = 0;
        renderPos = null;
        explosionSource = null;
        protection = blastProtection = null;
        highestId.set(-1);
        trackedWorld = null;
        hitCrystals.clear();
        pendingPlace = null;
        if (mc.player != null) {
            serverYaw = mc.player.getYaw();
            serverPitch = mc.player.getPitch();
        }
    }

    @Override
    public void deactivate() {
        renderPos = null;
        pendingPlace = null;
        hitCrystals.clear();
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        placeTicks++;
        breakTicks++;
        ticks++;
        yawBudget = yawStep.getValue();

        if (trackedWorld != mc.world) {
            trackedWorld = mc.world;
            highestId.set(-1);
            hitCrystals.clear();
            pendingPlace = null;
        }
        if (idPredict.isValue()) {
            for (Entity e : mc.world.getEntities()) highestId.accumulateAndGet(e.getId(), Math::max);
        }
        int inhibitFor = inhibitTicks.getInt();
        hitCrystals.values().removeIf(tick -> ticks - tick > inhibitFor);
        updatePending();

        if (pauseEating.isValue() && mc.player.isUsingItem()) return;

        PlayerEntity target = HvhUtil.nearestEnemy(targetRange.getValue());
        if (target == null) {
            renderPos = null;
            return;
        }
        if (explosionSource == null) explosionSource = mc.world.getDamageSources().explosion(null, null);
        if (protection == null) {
            protection = enchantment(Enchantments.PROTECTION);
            blastProtection = enchantment(Enchantments.BLAST_PROTECTION);
        }
        int ahead = extrapolation.getInt();
        targetOffset = ahead <= 0 ? Vec3d.ZERO
                : new Vec3d(target.getX() - target.lastX, target.getY() - target.lastY, target.getZ() - target.lastZ).multiply(ahead);

        if (breakTicks > breakDelay.getValue()) {
            EndCrystalEntity crystal = bestCrystal(target);
            if (crystal != null && rotateTo(crystal.getBoundingBox().getCenter())) {
                mc.interactionManager.attackEntity(mc.player, crystal);
                mc.player.swingHand(Hand.MAIN_HAND);
                hitCrystals.put(crystal.getId(), ticks);
                if (setDead.isValue()) mc.world.removeEntity(crystal.getId(), Entity.RemovalReason.KILLED);
                breakTicks = 0;
            }
        }

        Spot spot = bestSpot(target);
        renderPos = spot == null ? null : spot.pos();
        if (spot == null || placeTicks <= placeDelay.getValue()) return;
        if (sequential.isValue() && pendingPlace != null) return;

        Hand held = heldCrystalHand();
        int silentSlot = -1;
        if (held == null) {
            int slot = HvhUtil.findHotbar(Items.END_CRYSTAL);
            if (slot == -1) return;
            if (silentSwap.isValue()) {
                silentSlot = slot;
            } else if (autoSwitch.isValue()) {
                InventoryUtils.selectSlot(slot);
            } else {
                return;
            }
            held = Hand.MAIN_HAND;
        }
        final Hand hand = held;

        if (!rotateTo(spot.hit())) return;
        BlockHitResult hit = new BlockHitResult(spot.hit(), spot.face(), spot.pos(), false);
        if (silentSlot != -1) {
            int original = HvhUtil.selectedSlot();
            send(new UpdateSelectedSlotC2SPacket(silentSlot));
            mc.interactionManager.sendSequencedPacket(mc.world, sequence -> new PlayerInteractBlockC2SPacket(hand, hit, sequence));
            mc.player.swingHand(hand);
            send(new UpdateSelectedSlotC2SPacket(original));
        } else {
            mc.interactionManager.interactBlock(mc.player, hand, hit);
            mc.player.swingHand(hand);
        }
        placeTicks = 0;
        pendingPlace = spot.pos();
        pendingSeen = false;
        pendingTicks = 0;

        if (idPredict.isValue() && highestId.get() >= 0) predictAttack(spot.pos());
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        if (event.isSend()) {
            if (packet instanceof PlayerMoveC2SPacket move && move.changesLook()) {
                serverYaw = move.getYaw(serverYaw);
                serverPitch = move.getPitch(serverPitch);
            }
            return;
        }
        if (packet instanceof EntitySpawnS2CPacket spawn) {
            highestId.accumulateAndGet(spawn.getEntityId(), Math::max);
        } else if (soundSync.isValue() && packet instanceof PlaySoundS2CPacket sound
                && sound.getSound().value() == SoundEvents.ENTITY_GENERIC_EXPLODE.value()) {
            Vec3d at = new Vec3d(sound.getX(), sound.getY(), sound.getZ());
            mc.execute(() -> removeCrystalsNear(at));
        }
    }

    @EventHandler
    public void onRender(WorldRenderEvent event) {
        if (!render.isValue() || renderPos == null || mc.world == null) return;
        Render3D.drawBox(new Box(renderPos), color.getColor(), 1.5f);
    }

    private void updatePending() {
        if (pendingPlace == null) return;
        pendingTicks++;
        Box space = new Box(pendingPlace.up());
        boolean present = !mc.world.getEntitiesByClass(EndCrystalEntity.class, space, Entity::isAlive).isEmpty();
        if (present) pendingSeen = true;
        if ((pendingSeen && !present) || pendingTicks > SEQUENTIAL_TIMEOUT) pendingPlace = null;
    }

    private void predictAttack(BlockPos base) {
        int id = highestId.get() + 1;
        EndCrystalEntity fake = new EndCrystalEntity(mc.world, base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
        fake.setId(id);
        send(PlayerInteractEntityC2SPacket.attack(fake, mc.player.isSneaking()));
        send(new HandSwingC2SPacket(Hand.MAIN_HAND));
        hitCrystals.put(id, ticks);
    }

    private void removeCrystalsNear(Vec3d at) {
        if (mc.world == null) return;
        List<Integer> ids = new ArrayList<>();
        for (EndCrystalEntity crystal : mc.world.getEntitiesByClass(EndCrystalEntity.class,
                new Box(at, at).expand(SOUND_SYNC_RANGE), Entity::isAlive)) {
            if (crystal.squaredDistanceTo(at) <= SOUND_SYNC_RANGE * SOUND_SYNC_RANGE) ids.add(crystal.getId());
        }
        for (int id : ids) mc.world.removeEntity(id, Entity.RemovalReason.KILLED);
    }

    private boolean rotateTo(Vec3d point) {
        if (!rotate.isValue()) return true;
        Vec3d diff = point.subtract(mc.player.getEyePos());
        double flat = Math.sqrt(diff.x * diff.x + diff.z * diff.z);
        float yaw = (float) Math.toDegrees(Math.atan2(diff.z, diff.x)) - 90f;
        float pitch = MathHelper.clamp((float) -Math.toDegrees(Math.atan2(diff.y, flat)), -90f, 90f);

        if (yawStep.getValue() > 0f) {
            float delta = MathHelper.wrapDegrees(yaw - serverYaw);
            if (Math.abs(delta) > yawBudget) {
                if (yawBudget > 0f) sendLook(serverYaw + Math.signum(delta) * yawBudget, pitch);
                yawBudget = 0f;
                return false;
            }
            yawBudget -= Math.abs(delta);
            yaw = serverYaw + delta;
        }
        sendLook(yaw, pitch);
        return true;
    }

    private void sendLook(float yaw, float pitch) {
        serverYaw = yaw;
        serverPitch = pitch;
        send(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, mc.player.isOnGround(), mc.player.horizontalCollision));
    }

    private void send(Packet<?> packet) {
        mc.getNetworkHandler().sendPacket(packet);
    }

    private EndCrystalEntity bestCrystal(PlayerEntity target) {
        Vec3d eye = mc.player.getEyePos();
        double range = breakRange.getValue() * breakRange.getValue();
        EndCrystalEntity best = null;
        float bestScore = Float.NEGATIVE_INFINITY;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof EndCrystalEntity crystal) || !crystal.isAlive()) continue;
            if (inhibit.isValue() && hitCrystals.containsKey(crystal.getId())) continue;
            if (eye.squaredDistanceTo(crystal.getBoundingBox().getCenter()) > range) continue;
            Vec3d center = crystal.getEntityPos();
            float score = score(target, center);
            if (score > bestScore) {
                bestScore = score;
                best = crystal;
            }
        }
        return best;
    }

    private Spot bestSpot(PlayerEntity target) {
        Vec3d eye = mc.player.getEyePos();
        double range = placeRange.getValue();
        int r = MathHelper.ceil(range);
        BlockPos origin = BlockPos.ofFloored(eye);
        Spot best = null;
        float bestScore = Float.NEGATIVE_INFINITY;
        for (BlockPos pos : BlockPos.iterate(origin.add(-r, -r, -r), origin.add(r, r, r))) {
            if (!canPlace(pos)) continue;
            Vec3d top = new Vec3d(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
            if (eye.squaredDistanceTo(top) > range * range) continue;
            float score = score(target, top);
            if (score <= bestScore) continue;
            BlockPos immutable = pos.toImmutable();
            Direction face = Direction.UP;
            Vec3d hit = top;
            if (strictDirection.isValue()) {
                face = visibleFace(eye, immutable);
                if (face == null) continue;
                hit = Vec3d.ofCenter(immutable).offset(face, 0.5);
            }
            bestScore = score;
            best = new Spot(immutable, face, hit);
        }
        return best;
    }

    private Direction visibleFace(Vec3d eye, BlockPos pos) {
        Vec3d center = Vec3d.ofCenter(pos);
        for (Direction face : STRICT_FACES) {
            Vec3d faceCenter = center.offset(face, 0.5);
            if (eye.subtract(faceCenter).dotProduct(face.getDoubleVector()) <= 0) continue;
            Vec3d end = center.offset(face, 0.49);
            BlockHitResult result = mc.world.raycast(new RaycastContext(eye, end,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            if (result.getType() == HitResult.Type.BLOCK && result.getBlockPos().equals(pos) && result.getSide() == face) {
                return face;
            }
        }
        return null;
    }

    private boolean canPlace(BlockPos base) {
        BlockState state = mc.world.getBlockState(base);
        if (!state.isOf(Blocks.OBSIDIAN) && !state.isOf(Blocks.BEDROCK)) return false;
        BlockPos above = base.up();
        if (!mc.world.isAir(above)) return false;
        Box space = new Box(above.getX(), above.getY(), above.getZ(), above.getX() + 1, above.getY() + 2, above.getZ() + 1);
        return mc.world.getOtherEntities(null, space).isEmpty();
    }

    private float score(PlayerEntity target, Vec3d explosion) {
        float targetDamage = crystalDamage(target, explosion, targetOffset);
        float selfDamage = crystalDamage(mc.player, explosion, Vec3d.ZERO);
        float selfHealth = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        float targetHealth = target.getHealth() + target.getAbsorptionAmount();

        if (antiSuicide.isValue() && selfDamage >= selfHealth - 1f) return Float.NEGATIVE_INFINITY;
        if (selfDamage > maxSelfDamage.getValue()) return Float.NEGATIVE_INFINITY;

        boolean lethal = targetDamage >= targetHealth;
        float needed = targetHealth <= facePlace.getValue() ? 1.5f : minDamage.getValue();
        if (!lethal && targetDamage < needed) return Float.NEGATIVE_INFINITY;

        return targetDamage - selfDamage * 0.5f + (lethal ? 100f : 0f);
    }

    private float crystalDamage(LivingEntity entity, Vec3d explosion, Vec3d offset) {
        if (entity instanceof PlayerEntity p && (p.isCreative() || p.isSpectator())) return 0f;
        double radius = CRYSTAL_POWER * 2.0;
        boolean shifted = offset.lengthSquared() > 1.0E-8;
        double dist = Math.sqrt(entity.squaredDistanceTo(shifted ? explosion.subtract(offset) : explosion)) / radius;
        if (dist > 1.0) return 0f;

        float exposure;
        if (shifted) {
            Box original = entity.getBoundingBox();
            entity.setBoundingBox(original.offset(offset));
            try {
                exposure = ExplosionImpl.calculateReceivedDamage(explosion, entity);
            } finally {
                entity.setBoundingBox(original);
            }
        } else {
            exposure = ExplosionImpl.calculateReceivedDamage(explosion, entity);
        }

        double impact = (1.0 - dist) * exposure;
        float damage = (float) ((impact * impact + impact) / 2.0 * 7.0 * radius + 1.0);

        if (entity instanceof PlayerEntity) {
            Difficulty difficulty = mc.world.getDifficulty();
            if (difficulty == Difficulty.PEACEFUL) return 0f;
            if (difficulty == Difficulty.EASY) damage = Math.min(damage / 2f + 1f, damage);
            else if (difficulty == Difficulty.HARD) damage *= 1.5f;
        }

        damage = DamageUtil.getDamageLeft(entity, damage, explosionSource, entity.getArmor(),
                (float) entity.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS));

        StatusEffectInstance resistance = entity.getStatusEffect(StatusEffects.RESISTANCE);
        if (resistance != null) damage *= Math.max(0f, 1f - 0.2f * (resistance.getAmplifier() + 1));

        int protectionPoints = 0;
        for (EquipmentSlot slot : ARMOR) {
            var stack = entity.getEquippedStack(slot);
            if (stack.isEmpty()) continue;
            if (protection != null) protectionPoints += EnchantmentHelper.getLevel(protection, stack);
            if (blastProtection != null) protectionPoints += 2 * EnchantmentHelper.getLevel(blastProtection, stack);
        }
        damage *= 1f - Math.min(protectionPoints, 20) / 25f;

        return Math.max(damage, 0f);
    }

    private Hand heldCrystalHand() {
        if (mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)) return Hand.OFF_HAND;
        if (mc.player.getMainHandStack().isOf(Items.END_CRYSTAL)) return Hand.MAIN_HAND;
        return null;
    }

    private RegistryEntry<Enchantment> enchantment(RegistryKey<Enchantment> key) {
        return mc.world.getRegistryManager().getOptional(RegistryKeys.ENCHANTMENT)
                .flatMap(registry -> registry.getOptional(key))
                .orElse(null);
    }

    private record Spot(BlockPos pos, Direction face, Vec3d hit) {
    }
}
