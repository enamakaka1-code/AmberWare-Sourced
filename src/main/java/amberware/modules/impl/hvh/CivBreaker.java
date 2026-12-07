package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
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
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.explosion.ExplosionImpl;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CivBreaker extends ModuleStructure {
    private static final double CRYSTAL_POWER = 6.0;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final int WAIT_TIMEOUT = 20;

    private final SliderSettings targetRange = new SliderSettings("Target Range", "How close an enemy has to be").range(2f, 10f).setValue(6f);
    private final SliderSettings range = new SliderSettings("Range", "How far from your eyes it mines and places").range(2f, 6f).setValue(4.5f);
    private final SliderSettings breakAt = new SliderSettings("Break At", "Mining progress at which it finishes the block (vanilla servers accept 0.7 and up)").range(0.7f, 1f).setValue(1f);
    private final SliderSettings maxSelfDamage = new SliderSettings("Max Self Damage", "Skips a spot whose crystal would hurt you more than this").range(0f, 20f).setValue(8f);
    private final BooleanSetting antiSuicide = new BooleanSetting("Anti Suicide", "Never uses a crystal that would kill you").setValue(true);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", "Goes back to the slot you had after mining and placing").setValue(true);
    private final BooleanSetting rotate = new BooleanSetting("Rotate", "Sends look packets towards the block and the crystal").setValue(true);

    private enum Stage { IDLE, MINING, WAIT_BROKEN, PLACE, BREAK }

    private final HvhBlockMiner miner = new HvhBlockMiner();
    private Stage stage = Stage.IDLE;
    private BlockPos spot;
    private int stageTicks;
    private DamageSource explosionSource;
    private RegistryEntry<Enchantment> protection, blastProtection;

    public CivBreaker() {
        super("CivBreaker", "Mines the block beside an enemy's head and crystals the gap", ModuleCategory.HVH);
        setSection("Crystal");
        settings(targetRange, range, breakAt, maxSelfDamage, antiSuicide, switchBack, rotate);
    }

    @Override
    public void activate() {
        reset();
        explosionSource = null;
        protection = blastProtection = null;
        miner.reset();
    }

    @Override
    public void deactivate() {
        miner.abort();
        reset();
    }

    private void reset() {
        stage = Stage.IDLE;
        spot = null;
        stageTicks = 0;
    }

    private void setStage(Stage next) {
        stage = next;
        stageTicks = 0;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            miner.reset();
            reset();
            return;
        }
        if (explosionSource == null) explosionSource = mc.world.getDamageSources().explosion(null, null);
        if (protection == null) {
            protection = enchantment(Enchantments.PROTECTION);
            blastProtection = enchantment(Enchantments.BLAST_PROTECTION);
        }
        stageTicks++;

        switch (stage) {
            case IDLE -> pickSpot();
            case MINING -> {
                if (miner.tick(range.getValue(), breakAt.getValue(), rotate.isValue(), switchBack.isValue())) {
                    setStage(Stage.WAIT_BROKEN);
                } else if (!miner.isMining()) {
                    reset();
                }
            }
            case WAIT_BROKEN -> {
                if (mc.world.getBlockState(spot).isAir()) {
                    setStage(Stage.PLACE);
                    placeCrystal();
                } else if (stageTicks > WAIT_TIMEOUT) {
                    reset();
                }
            }
            case PLACE -> placeCrystal();
            case BREAK -> {
                if (breakCrystal() || stageTicks > WAIT_TIMEOUT) reset();
            }
        }
    }

    private void pickSpot() {
        PlayerEntity target = HvhUtil.nearestEnemy(targetRange.getValue());
        if (target == null) return;

        Set<BlockPos> heads = new HashSet<>();
        for (BlockPos feet : HvhUtil.feetBlocks(target)) heads.add(feet.up());

        BlockPos toMine = null;
        for (BlockPos pos : HvhUtil.ringAround(heads)) {
            if (!HvhUtil.inReach(pos, range.getValue()) || !validBase(pos.down()) || !mc.world.isAir(pos.up())) continue;
            if (!selfSafe(pos)) continue;
            BlockState state = mc.world.getBlockState(pos);
            if (state.isAir()) {
                spot = pos.toImmutable();
                setStage(Stage.PLACE);
                placeCrystal();
                return;
            }
            if (toMine == null && !state.isReplaceable() && state.getHardness(mc.world, pos) >= 0f) toMine = pos.toImmutable();
        }

        if (toMine != null) {
            spot = toMine;
            miner.start(spot, rotate.isValue());
            setStage(Stage.MINING);
        }
    }

    private void placeCrystal() {
        BlockPos base = spot.down();
        if (!validBase(base) || !mc.world.isAir(spot)) {
            reset();
            return;
        }
        if (crystalAt(spot) != null) {
            setStage(Stage.BREAK);
            if (breakCrystal()) reset();
            return;
        }
        Box space = new Box(spot.getX(), spot.getY(), spot.getZ(), spot.getX() + 1, spot.getY() + 2, spot.getZ() + 1);
        if (!mc.world.getOtherEntities(null, space).isEmpty()) {
            if (stageTicks > WAIT_TIMEOUT) reset();
            return;
        }

        Hand hand;
        int previous = HvhUtil.selectedSlot();
        boolean switched = false;
        if (mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)) {
            hand = Hand.OFF_HAND;
        } else {
            int slot = HvhUtil.findHotbar(Items.END_CRYSTAL);
            if (slot == -1) {
                reset();
                return;
            }
            if (slot != previous) {
                HvhUtil.select(slot);
                switched = true;
            }
            hand = Hand.MAIN_HAND;
        }

        Vec3d hit = new Vec3d(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
        if (rotate.isValue()) HvhUtil.lookAt(hit);
        mc.interactionManager.interactBlock(mc.player, hand, new BlockHitResult(hit, Direction.UP, base, false));
        mc.player.swingHand(hand);
        if (switched && switchBack.isValue()) HvhUtil.select(previous);
        setStage(Stage.BREAK);
    }

    private boolean breakCrystal() {
        EndCrystalEntity crystal = crystalAt(spot);
        if (crystal == null) return false;
        if (rotate.isValue()) HvhUtil.lookAt(crystal.getBoundingBox().getCenter());
        mc.interactionManager.attackEntity(mc.player, crystal);
        mc.player.swingHand(Hand.MAIN_HAND);
        return true;
    }

    private EndCrystalEntity crystalAt(BlockPos pos) {
        List<EndCrystalEntity> crystals = mc.world.getEntitiesByClass(EndCrystalEntity.class, new Box(pos), Entity::isAlive);
        return crystals.isEmpty() ? null : crystals.get(0);
    }

    private boolean validBase(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK);
    }

    private boolean selfSafe(BlockPos pos) {
        Vec3d explosion = new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        float self = crystalDamage(mc.player, explosion);
        if (antiSuicide.isValue() && self >= mc.player.getHealth() + mc.player.getAbsorptionAmount() - 1f) return false;
        return self <= maxSelfDamage.getValue();
    }

    private float crystalDamage(LivingEntity entity, Vec3d explosion) {
        if (entity instanceof PlayerEntity p && (p.isCreative() || p.isSpectator())) return 0f;
        double radius = CRYSTAL_POWER * 2.0;
        double dist = Math.sqrt(entity.squaredDistanceTo(explosion)) / radius;
        if (dist > 1.0) return 0f;

        double impact = (1.0 - dist) * ExplosionImpl.calculateReceivedDamage(explosion, entity);
        float damage = (float) ((impact * impact + impact) / 2.0 * 7.0 * radius + 1.0);

        Difficulty difficulty = mc.world.getDifficulty();
        if (difficulty == Difficulty.PEACEFUL) return 0f;
        if (difficulty == Difficulty.EASY) damage = Math.min(damage / 2f + 1f, damage);
        else if (difficulty == Difficulty.HARD) damage *= 1.5f;

        damage = DamageUtil.getDamageLeft(entity, damage, explosionSource, entity.getArmor(),
                (float) entity.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS));

        StatusEffectInstance resistance = entity.getStatusEffect(StatusEffects.RESISTANCE);
        if (resistance != null) damage *= Math.max(0f, 1f - 0.2f * (resistance.getAmplifier() + 1));

        int protectionPoints = 0;
        for (EquipmentSlot slot : ARMOR) {
            ItemStack stack = entity.getEquippedStack(slot);
            if (stack.isEmpty()) continue;
            if (protection != null) protectionPoints += EnchantmentHelper.getLevel(protection, stack);
            if (blastProtection != null) protectionPoints += 2 * EnchantmentHelper.getLevel(blastProtection, stack);
        }
        damage *= 1f - Math.min(protectionPoints, 20) / 25f;
        return Math.max(damage, 0f);
    }

    private RegistryEntry<Enchantment> enchantment(RegistryKey<Enchantment> key) {
        return mc.world.getRegistryManager().getOptional(RegistryKeys.ENCHANTMENT)
                .flatMap(registry -> registry.getOptional(key))
                .orElse(null);
    }
}
