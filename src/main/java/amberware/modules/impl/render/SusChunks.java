package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ButtonSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.ColorUtil;
import amberware.util.Instance;
import amberware.util.render.Render3D;
import amberware.util.string.chat.ChatMessage;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.*;
import net.minecraft.block.enums.ChestType;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.passive.AbstractDonkeyEntity;
import net.minecraft.entity.vehicle.AbstractChestBoatEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraft.world.chunk.PalettedContainer;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SusChunks extends ModuleStructure {
    public static SusChunks getInstance() {
        return Instance.get(SusChunks.class);
    }

    final SliderSettings threshold = new SliderSettings("Threshold", "Score (0-100) a chunk needs to count as a base")
            .range(10, 95).setValue(45);
    final SliderSettings minContainers = new SliderSettings("Min containers", "Loose chests / barrels / ender chests needed when there is no shulker or double chest")
            .range(1, 12).setValue(3);
    final SliderSettings range = new SliderSettings("Range", "How many chunks around you get drawn")
            .range(4, 64).setValue(32);
    final SliderSettings height = new SliderSettings("Height", "Draw height, relative to your feet")
            .range(-64, 64).setValue(0);
    final SliderSettings spawnIgnore = new SliderSettings("Ignore spawn", "Ignore chunks this many blocks around 0,0 (nether distance counts x8)")
            .range(0, 20000).setValue(1000);
    final BooleanSetting containerBoxes = new BooleanSetting("Container boxes", "Outline every shulker / chest / barrel inside a base, through walls").setValue(true);
    final BooleanSetting beams = new BooleanSetting("Beams", "Tall line over bases so you can spot them from far away").setValue(true);
    final BooleanSetting showNew = new BooleanSetting("New chunks", "Shade chunks that were just generated; nobody has been there before").setValue(true);
    final ColorSetting newColor = new ColorSetting("New color", "Colour of freshly generated chunks")
            .value(argb(60, 255, 255, 255)).visible(showNew::isValue);
    final BooleanSetting showOld = new BooleanSetting("Old generation", "Shade chunks from older versions (pre-1.18 overworld, pre-1.16 nether); lines of them are old trails").setValue(true);
    final ColorSetting oldColor = new ColorSetting("Old color", "Colour of old-generation chunks")
            .value(argb(60, 80, 220, 140)).visible(showOld::isValue);
    final BooleanSetting chatAlerts = new BooleanSetting("Chat alerts", "Print the coordinates when a new base is found").setValue(true);
    final BooleanSetting hudList = new BooleanSetting("HUD list", "Show the best bases in a HUD card (HUD > Elements > SusChunks)").setValue(true);
    final SliderSettings listSize = new SliderSettings("List size", "How many bases the HUD card shows")
            .range(3, 10).setValue(5).visible(hudList::isValue);
    final ButtonSetting clear = new ButtonSetting("Clear data", "Forget everything found on this server and dimension");

    private static final int SCAN_BUDGET = 6;
    private static final long RESCAN_MS = 20_000;
    private static final long FRESH_WINDOW_MS = 10_000;
    private static final float SCORE_SCALE = 22f;
    private static final float SUPPORT_CAP = 30f;
    private static final int MAX_BOXES = 800;

    private final Map<Long, ChunkInfo> chunks = new HashMap<>();
    private final Map<Long, Long> arrivals = new ConcurrentHashMap<>();
    private final Set<Long> freshKeys = ConcurrentHashMap.newKeySet();
    private List<Row> top = List.of();
    private String worldId;
    private int ticks;
    private boolean dirty;

    public SusChunks() {
        super("Sus Chunks", "Finds bases by their storage", ModuleCategory.RENDER);
        clear.setRunnable(this::clearData);
        clear.setButtonName("Clear");
        settings(threshold, minContainers, range, height, spawnIgnore, containerBoxes, beams,
                showNew, newColor, showOld, oldColor, chatAlerts, hudList, listSize, clear);
    }

    @Override
    public void activate() {
        switchWorld();
    }

    @Override
    public void deactivate() {
        save(false);
        chunks.clear();
        arrivals.clear();
        freshKeys.clear();
        top = List.of();
        worldId = null;
    }

    @EventHandler
    public void onPacket(PacketEvent e) {
        if (e.isSend()) return;
        if (e.getPacket() instanceof ChunkDataS2CPacket p) {
            arrivals.put(ChunkPos.toLong(p.getChunkX(), p.getChunkZ()), System.currentTimeMillis());
        } else if (e.getPacket() instanceof BlockUpdateS2CPacket p) {
            checkFluid(p.getPos(), p.getState());
        } else if (e.getPacket() instanceof ChunkDeltaUpdateS2CPacket p) {
            p.visitUpdates(this::checkFluid);
        }
    }

    private void checkFluid(BlockPos pos, BlockState state) {
        FluidState fluid = state.getFluidState();
        if (fluid.isEmpty() || fluid.isStill()) return;
        long key = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
        Long arrived = arrivals.get(key);
        if (arrived != null && System.currentTimeMillis() - arrived < FRESH_WINDOW_MS) freshKeys.add(key);
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.world == null || mc.player == null) return;
        if (!currentWorldId().equals(worldId)) switchWorld();

        if (!freshKeys.isEmpty()) {
            for (Iterator<Long> it = freshKeys.iterator(); it.hasNext(); ) {
                long key = it.next();
                it.remove();
                info(ChunkPos.getPackedX(key), ChunkPos.getPackedZ(key)).fresh = true;
                dirty = true;
            }
        }

        ticks++;
        if (ticks % 5 == 0) scanBatch();
        if (ticks % 20 == 0) {
            long now = System.currentTimeMillis();
            arrivals.values().removeIf(t -> now - t > FRESH_WINDOW_MS * 3);
            rebuildTop();
        }
        if (ticks % 1200 == 0 && dirty) save(true);
    }

    private void scanBatch() {
        int pcx = mc.player.getBlockX() >> 4, pcz = mc.player.getBlockZ() >> 4;
        int radius = mc.options.getClampedViewDistance() + 1;
        long now = System.currentTimeMillis();
        List<WorldChunk> batch = new ArrayList<>(SCAN_BUDGET);

        rings:
        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int cx = pcx + dx, cz = pcz + dz;
                    ChunkInfo known = chunks.get(ChunkPos.toLong(cx, cz));
                    if (known != null && now - known.scannedAt < RESCAN_MS) continue;
                    if (!mc.world.getChunkManager().isChunkLoaded(cx, cz)) continue;
                    WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(cx, cz);
                    if (chunk == null || chunk instanceof EmptyChunk) continue;
                    batch.add(chunk);
                    if (batch.size() >= SCAN_BUDGET) break rings;
                }
            }
        }
        if (batch.isEmpty()) return;

        Map<Long, int[]> entities = countEntities();
        for (WorldChunk chunk : batch) analyze(chunk, entities.get(chunk.getPos().toLong()), now);
    }

    private static final int E_ARMOR_STAND = 0, E_ITEM_FRAME = 1, E_CHEST_BOAT = 2, E_CHEST_DONKEY = 3;

    private Map<Long, int[]> countEntities() {
        Map<Long, int[]> out = new HashMap<>();
        for (Entity entity : mc.world.getEntities()) {
            int slot;
            if (entity instanceof ArmorStandEntity) slot = E_ARMOR_STAND;
            else if (entity instanceof ItemFrameEntity) slot = E_ITEM_FRAME;
            else if (entity instanceof AbstractChestBoatEntity) slot = E_CHEST_BOAT;
            else if (entity instanceof AbstractDonkeyEntity donkey && donkey.hasChest()) slot = E_CHEST_DONKEY;
            else continue;
            out.computeIfAbsent(entity.getChunkPos().toLong(), k -> new int[4])[slot]++;
        }
        return out;
    }

    private void analyze(WorldChunk chunk, int[] entities, long now) {
        boolean nether = mc.world.getRegistryKey() == World.NETHER;
        boolean end = mc.world.getRegistryKey() == World.END;
        Storage s = new Storage();
        Map<Extra, Integer> extras = new EnumMap<>(Extra.class);

        for (BlockEntity be : chunk.getBlockEntities().values()) {
            BlockPos pos = be.getPos();
            if (be instanceof ShulkerBoxBlockEntity) s.add(Kind.SHULKER, pos);
            else if (be instanceof EnderChestBlockEntity) s.add(Kind.ENDER_CHEST, pos);
            else if (be instanceof TrappedChestBlockEntity) s.add(Kind.TRAPPED_CHEST, pos);
            else if (be instanceof ChestBlockEntity) {
                BlockState state = be.getCachedState();
                boolean isDouble = state.contains(ChestBlock.CHEST_TYPE) && state.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE;
                s.add(isDouble ? Kind.DOUBLE_CHEST : Kind.CHEST, pos);
            } else if (be instanceof BarrelBlockEntity) s.add(Kind.BARREL, pos);
            else {
                Extra extra = blockEntityExtra(be, nether, end);
                if (extra != null) extras.merge(extra, 1, Integer::sum);
            }
        }
        if (entities != null) {
            s.chestBoats = entities[E_CHEST_BOAT];
            s.chestDonkeys = entities[E_CHEST_DONKEY];
            if (entities[E_ARMOR_STAND] > 0) extras.merge(Extra.ARMOR_STAND, entities[E_ARMOR_STAND], Integer::sum);
            if (entities[E_ITEM_FRAME] > 0 && !end) extras.merge(Extra.ITEM_FRAME, entities[E_ITEM_FRAME], Integer::sum);
        }

        ChunkSection[] sections = chunk.getSectionArray();
        int bottom = chunk.getBottomSectionCoord();
        int kelpTops = 0, kelpGrown = 0;
        boolean structure = false;
        for (int i = 0; i < sections.length; i++) {
            ChunkSection section = sections[i];
            if (section == null || section.isEmpty()) continue;
            PalettedContainer<BlockState> palette = section.getBlockStateContainer();
            if (!structure && palette.hasAny(st -> STRUCTURE_MARKERS.contains(st.getBlock()))) structure = true;
            if (!palette.hasAny(st -> st.isOf(Blocks.KELP) || blockExtra(st.getBlock(), end) != null)) continue;

            int baseY = (bottom + i) << 4;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (state.isAir()) continue;
                        if (state.isOf(Blocks.KELP)) {
                            kelpTops++;
                            if (kelpAtSurface(chunk, x, baseY + y, z)) kelpGrown++;
                            continue;
                        }
                        Extra extra = blockExtra(state.getBlock(), end);
                        if (extra != null) extras.merge(extra, 1, Integer::sum);
                    }
                }
            }
        }
        if (kelpTops >= 10 && kelpGrown >= kelpTops * 0.7f) extras.put(Extra.KELP, 1);
        if (extras.containsKey(Extra.PORTAL)) extras.put(Extra.PORTAL, 1);

        if (structure) {
            s.containers.removeIf(c -> c.kind == Kind.CHEST || c.kind == Kind.BARREL);
            s.chests = 0;
            s.barrels = 0;
        }

        ChunkInfo info = info(chunk.getPos().x, chunk.getPos().z);
        info.gen = generation(chunk, nether, end);
        info.scannedAt = now;
        info.shulkers = s.shulkers;
        info.doubleHalves = s.doubleHalves + s.trapped;
        info.chests = s.chests;
        info.enderChests = s.enderChests;
        info.barrels = s.barrels + s.chestBoats + s.chestDonkeys;
        info.containers = s.containers;

        float storage = s.points();
        int loose = s.chests + s.barrels + s.enderChests + s.chestBoats + s.chestDonkeys;
        boolean isBase = s.shulkers > 0 || s.doubleHalves + s.trapped > 0 || loose >= minContainers.getInt();

        if (!isBase || storage <= 0) {
            info.score = 0;
            info.extras = "";
            info.containers = List.of();
        } else {
            float support = 0;
            List<Map.Entry<Extra, Integer>> ranked = new ArrayList<>(extras.entrySet());
            ranked.sort(Comparator.comparingDouble((Map.Entry<Extra, Integer> en) -> -en.getKey().points(en.getValue())));
            for (Map.Entry<Extra, Integer> en : ranked) support += en.getKey().points(en.getValue());
            support = Math.min(support, Math.min(SUPPORT_CAP, storage));
            float raw = storage + support;
            info.score = (float) (100 * (1 - Math.exp(-raw / SCORE_SCALE)));
            info.extras = describeExtras(ranked);
        }
        dirty = true;

        if (!info.alerted && effectiveScore(info) >= threshold.getValue()) {
            info.alerted = true;
            if (chatAlerts.isValue() && !neighbourAlerted(info)) {
                ChatMessage.brandmessage("Base at " + (info.x * 16 + 8) + ", " + (info.z * 16 + 8)
                        + " | " + describeStorage(info.shulkers, info.doubleHalves, info.chests, info.enderChests, info.barrels)
                        + " | score " + Math.round(info.score));
            }
        }
    }

    private boolean neighbourAlerted(ChunkInfo info) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                ChunkInfo n = chunks.get(ChunkPos.toLong(info.x + dx, info.z + dz));
                if (n != null && n.alerted && n.score > 0) return true;
            }
        }
        return false;
    }

    private static boolean kelpAtSurface(WorldChunk chunk, int x, int y, int z) {
        int wx = chunk.getPos().getStartX() + x, wz = chunk.getPos().getStartZ() + z;
        if (!chunk.getBlockState(new BlockPos(wx, y + 1, wz)).isOf(Blocks.WATER)) return false;
        if (chunk.getBlockState(new BlockPos(wx, y + 2, wz)).isOf(Blocks.WATER)) return false;
        int length = 1;
        while (length < 8 && chunk.getBlockState(new BlockPos(wx, y - length, wz)).isOf(Blocks.KELP_PLANT)) length++;
        return length >= 6;
    }

    private int generation(WorldChunk chunk, boolean nether, boolean end) {
        if (end) return 0;
        ChunkSection[] sections = chunk.getSectionArray();
        int bottom = chunk.getBottomSectionCoord();

        if (nether) {
            boolean netherrack = false;
            for (ChunkSection section : sections) {
                if (section == null || section.isEmpty()) continue;
                PalettedContainer<BlockState> palette = section.getBlockStateContainer();
                if (palette.hasAny(st -> NETHER_1_16.contains(st.getBlock()))) return 2;
                if (!netherrack && palette.hasAny(st -> st.isOf(Blocks.NETHERRACK))) netherrack = true;
            }
            return netherrack ? 1 : 0;
        }

        if (bottom >= 0) return 0;
        for (int i = 0; i < sections.length; i++) {
            int minY = (bottom + i) << 4;
            if (minY < 0 || minY >= 128 || sections[i] == null || sections[i].isEmpty()) continue;
            if (sections[i].getBlockStateContainer().hasAny(st -> st.isOf(Blocks.COPPER_ORE))) return 2;
        }
        ChunkSection zero = sections[-bottom];
        if (zero == null || zero.isEmpty()) return 0;
        int stone = 0, deepslate = 0;
        for (int y = 5; y < 8; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    Block block = zero.getBlockState(x, y, z).getBlock();
                    if (block == Blocks.STONE || block == Blocks.ANDESITE || block == Blocks.DIORITE || block == Blocks.GRANITE) stone++;
                    else if (block == Blocks.DEEPSLATE || block == Blocks.TUFF || Registries.BLOCK.getId(block).getPath().startsWith("deepslate_")) deepslate++;
                }
            }
        }
        if (deepslate >= 3) return 2;
        return stone >= 96 ? 1 : 0;
    }

    enum Kind {
        SHULKER(0xFFE070FF), DOUBLE_CHEST(0xFFFF9F2E), TRAPPED_CHEST(0xFFFF6A3D), CHEST(0xFFFFD166), ENDER_CHEST(0xFF3BE0C8), BARREL(0xFFC8925A);

        final int color;

        Kind(int color) {
            this.color = color;
        }
    }

    private record Container(BlockPos pos, Kind kind) {}

    private static final class Storage {
        int shulkers, doubleHalves, trapped, chests, enderChests, barrels, chestBoats, chestDonkeys;
        final List<Container> containers = new ArrayList<>();

        void add(Kind kind, BlockPos pos) {
            switch (kind) {
                case SHULKER -> shulkers++;
                case DOUBLE_CHEST -> doubleHalves++;
                case TRAPPED_CHEST -> trapped++;
                case CHEST -> chests++;
                case ENDER_CHEST -> enderChests++;
                case BARREL -> barrels++;
            }
            containers.add(new Container(pos.toImmutable(), kind));
        }

        float points() {
            return Math.min(shulkers * 15f, 150f)
                    + Math.min((doubleHalves + trapped) * 4f, 80f)
                    + Math.min(chests * 1.5f, 15f)
                    + Math.min(barrels * 2f, 20f)
                    + Math.min(enderChests * 5f, 15f)
                    + Math.min(chestBoats * 5f, 20f)
                    + Math.min(chestDonkeys * 4f, 12f);
        }
    }

    enum Extra {
        BEACON("beacon", 12, 24),
        CONDUIT("conduit", 8, 8),
        ENCHANTING("enchanting table", 5, 5),
        ANVIL("anvil", 3, 6),
        BED("bed", 3, 9),
        RESPAWN_ANCHOR("respawn anchor", 2, 4),
        BREWING("brewing stand", 2, 4),
        CRAFTER("crafter", 2, 4),
        CRAFTING("crafting table", 1.5f, 3),
        FURNACE("furnace", 1, 4),
        HOPPER("hopper", 1, 8),
        SIGN("sign", 1.5f, 6),
        ITEM_FRAME("item frame", 1.5f, 6),
        ARMOR_STAND("armor stand", 2, 6),
        PORTAL("nether portal", 3, 3),
        KELP("AFK kelp", 6, 6),
        REDSTONE("redstone", 0.5f, 3),
        HEAD("mob head", 1, 3);

        final String label;
        final float weight, cap;

        Extra(String label, float weight, float cap) {
            this.label = label;
            this.weight = weight;
            this.cap = cap;
        }

        float points(int count) {
            return Math.min(cap, count * weight);
        }
    }

    private static final Set<Block> STRUCTURE_MARKERS = Set.of(
            Blocks.SPAWNER, Blocks.TRIAL_SPAWNER, Blocks.VAULT, Blocks.SUSPICIOUS_SAND, Blocks.SUSPICIOUS_GRAVEL,
            Blocks.BELL, Blocks.SCULK_SHRIEKER, Blocks.REINFORCED_DEEPSLATE, Blocks.END_PORTAL_FRAME,
            Blocks.INFESTED_STONE_BRICKS, Blocks.INFESTED_MOSSY_STONE_BRICKS, Blocks.INFESTED_CRACKED_STONE_BRICKS,
            Blocks.INFESTED_CHISELED_STONE_BRICKS, Blocks.GILDED_BLACKSTONE);

    private static final Set<Block> NETHER_1_16 = Set.of(Blocks.NETHER_GOLD_ORE, Blocks.ANCIENT_DEBRIS, Blocks.BASALT,
            Blocks.SOUL_SOIL, Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM, Blocks.CRIMSON_STEM, Blocks.WARPED_STEM);

    private static Extra blockEntityExtra(BlockEntity be, boolean nether, boolean end) {
        if (be instanceof BeaconBlockEntity) return Extra.BEACON;
        if (be instanceof ConduitBlockEntity) return Extra.CONDUIT;
        if (be instanceof EnchantingTableBlockEntity) return Extra.ENCHANTING;
        if (be instanceof BedBlockEntity) return Extra.BED;
        if (be instanceof BrewingStandBlockEntity) return Extra.BREWING;
        if (be instanceof CrafterBlockEntity) return Extra.CRAFTER;
        if (be instanceof AbstractFurnaceBlockEntity) return Extra.FURNACE;
        if (be instanceof HopperBlockEntity) return Extra.HOPPER;
        if (be instanceof SignBlockEntity) return Extra.SIGN;
        if (be instanceof ComparatorBlockEntity || be instanceof DaylightDetectorBlockEntity) return Extra.REDSTONE;
        if (be instanceof SkullBlockEntity) return Extra.HEAD;
        return null;
    }

    private static Extra blockExtra(Block block, boolean end) {
        if (block == Blocks.RESPAWN_ANCHOR) return Extra.RESPAWN_ANCHOR;
        if (block == Blocks.CRAFTING_TABLE) return Extra.CRAFTING;
        if (block == Blocks.NETHER_PORTAL) return Extra.PORTAL;
        if (block == Blocks.OBSERVER || block == Blocks.REPEATER) return Extra.REDSTONE;
        if (block.getDefaultState().isIn(BlockTags.ANVIL)) return Extra.ANVIL;
        return null;
    }

    private static String describeExtras(List<Map.Entry<Extra, Integer>> ranked) {
        StringBuilder out = new StringBuilder();
        int shown = 0;
        for (Map.Entry<Extra, Integer> en : ranked) {
            if (shown == 2) break;
            if (!out.isEmpty()) out.append(", ");
            int count = en.getKey() == Extra.KELP || en.getKey() == Extra.PORTAL ? 1 : en.getValue();
            out.append(count > 1 ? count + " " + plural(en.getKey().label) : en.getKey().label);
            shown++;
        }
        return out.toString();
    }

    static String describeStorage(int shulkers, int doubleHalves, int chests, int enderChests, int other) {
        List<String> parts = new ArrayList<>();
        if (shulkers > 0) parts.add(count(shulkers, "shulker"));
        int doubles = (doubleHalves + 1) / 2;
        if (doubles > 0) parts.add(count(doubles, "double chest"));
        if (chests > 0) parts.add(count(chests, "chest"));
        if (enderChests > 0) parts.add(count(enderChests, "ender chest"));
        if (other > 0) parts.add(count(other, "barrel"));
        return String.join(", ", parts.subList(0, Math.min(parts.size(), 3)));
    }

    private static String count(int n, String word) {
        return n + " " + (n == 1 ? word : plural(word));
    }

    private static String plural(String word) {
        return word.endsWith("ch") || word.endsWith("sh") ? word + "es" : word + "s";
    }

    private static final RenderLayer FILL_THROUGH = RenderLayer.of("amberware_sus_fill", RenderSetup.builder(RenderPipelines.register(
                    RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                            .withLocation(Identifier.of("amberware", "pipeline/sus_fill"))
                            .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                            .withBlend(BlendFunction.TRANSLUCENT)
                            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()))
            .translucent().build());
    private static final RenderLayer LINES_THROUGH = RenderLayer.of("amberware_sus_lines", RenderSetup.builder(RenderPipelines.register(
                    RenderPipeline.builder(RenderPipelines.RENDERTYPE_LINES_SNIPPET)
                            .withLocation(Identifier.of("amberware", "pipeline/sus_lines"))
                            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()))
            .build());

    @EventHandler
    public void onRender(WorldRenderEvent e) {
        if (mc.world == null || mc.player == null || chunks.isEmpty()) return;

        Vec3d feet = mc.player.getLerpedPos(e.getPartialTicks());
        Vec3d cam = Render3D.lastCameraPos;
        float y = (float) (Math.floor(feet.y) + height.getValue() + 0.02 - cam.y);
        int pcx = mc.player.getBlockX() >> 4, pcz = mc.player.getBlockZ() >> 4;
        int r = range.getInt();
        float thr = threshold.getValue();
        float pulse = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0));

        MatrixStack.Entry entry = e.getStack().peek();
        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();
        VertexConsumer fill = immediate.getBuffer(FILL_THROUGH);

        List<Seg> lines = new ArrayList<>();
        List<ChunkInfo> bases = new ArrayList<>();
        for (ChunkInfo info : chunks.values()) {
            if (Math.abs(info.x - pcx) > r || Math.abs(info.z - pcz) > r) continue;
            float x0 = (float) (info.x * 16 + 0.15 - cam.x), z0 = (float) (info.z * 16 + 0.15 - cam.z);
            float x1 = x0 + 15.7f, z1 = z0 + 15.7f;
            float score = effectiveScore(info);

            if (score >= thr) {
                bases.add(info);
                int color = scoreColor(score, 255);
                quad(fill, entry, x0, y, z0, x1, z1, ColorUtil.applyAlpha(color, 0.22f + 0.18f * pulse));
                lines.add(new Seg(x0, y, z0, x1, y, z0, color, color));
                lines.add(new Seg(x1, y, z0, x1, y, z1, color, color));
                lines.add(new Seg(x1, y, z1, x0, y, z1, color, color));
                lines.add(new Seg(x0, y, z1, x0, y, z0, color, color));
                if (beams.isValue()) {
                    float cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
                    lines.add(new Seg(cx, y, cz, cx, y + 96, cz, color, ColorUtil.applyAlpha(color, 0f)));
                }
            } else if (info.fresh && showNew.isValue()) {
                quad(fill, entry, x0, y, z0, x1, z1, newColor.getColor());
            } else if (info.gen == 1 && showOld.isValue()) {
                quad(fill, entry, x0, y, z0, x1, z1, oldColor.getColor());
            }
        }

        if (containerBoxes.isValue()) {
            int drawn = 0;
            outer:
            for (ChunkInfo info : bases) {
                for (Container c : info.containers) {
                    if (drawn++ >= MAX_BOXES) break outer;
                    float bx = (float) (c.pos.getX() - cam.x), by = (float) (c.pos.getY() - cam.y), bz = (float) (c.pos.getZ() - cam.z);
                    box(fill, lines, entry, bx + 0.06f, by + 0.06f, bz + 0.06f, bx + 0.94f, by + 0.94f, bz + 0.94f, c.kind.color);
                }
            }
        }
        immediate.draw(FILL_THROUGH);

        if (!lines.isEmpty()) {
            VertexConsumer buffer = immediate.getBuffer(LINES_THROUGH);
            for (Seg l : lines) {
                Vector3f normal = new Vector3f(l.x1 - l.x0, l.y1 - l.y0, l.z1 - l.z0).normalize();
                buffer.vertex(entry, l.x0, l.y0, l.z0).color(l.c0).normal(entry, normal).lineWidth(2.5f);
                buffer.vertex(entry, l.x1, l.y1, l.z1).color(l.c1).normal(entry, normal).lineWidth(2.5f);
            }
            immediate.draw(LINES_THROUGH);
        }
    }

    private record Seg(float x0, float y0, float z0, float x1, float y1, float z1, int c0, int c1) {}

    private static void quad(VertexConsumer buffer, MatrixStack.Entry entry, float x0, float y, float z0, float x1, float z1, int color) {
        buffer.vertex(entry, x0, y, z0).color(color);
        buffer.vertex(entry, x0, y, z1).color(color);
        buffer.vertex(entry, x1, y, z1).color(color);
        buffer.vertex(entry, x1, y, z0).color(color);
    }

    private static void box(VertexConsumer fill, List<Seg> lines, MatrixStack.Entry entry,
                            float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        int face = ColorUtil.applyAlpha(color, 0.18f);
        quad(fill, entry, x0, y0, z0, x1, z1, face);
        quad(fill, entry, x0, y1, z0, x1, z1, face);
        fill.vertex(entry, x0, y0, z0).color(face);
        fill.vertex(entry, x1, y0, z0).color(face);
        fill.vertex(entry, x1, y1, z0).color(face);
        fill.vertex(entry, x0, y1, z0).color(face);
        fill.vertex(entry, x0, y0, z1).color(face);
        fill.vertex(entry, x1, y0, z1).color(face);
        fill.vertex(entry, x1, y1, z1).color(face);
        fill.vertex(entry, x0, y1, z1).color(face);
        fill.vertex(entry, x0, y0, z0).color(face);
        fill.vertex(entry, x0, y0, z1).color(face);
        fill.vertex(entry, x0, y1, z1).color(face);
        fill.vertex(entry, x0, y1, z0).color(face);
        fill.vertex(entry, x1, y0, z0).color(face);
        fill.vertex(entry, x1, y0, z1).color(face);
        fill.vertex(entry, x1, y1, z1).color(face);
        fill.vertex(entry, x1, y1, z0).color(face);

        float[][] edges = {
                {x0, y0, z0, x1, y0, z0}, {x1, y0, z0, x1, y0, z1}, {x1, y0, z1, x0, y0, z1}, {x0, y0, z1, x0, y0, z0},
                {x0, y1, z0, x1, y1, z0}, {x1, y1, z0, x1, y1, z1}, {x1, y1, z1, x0, y1, z1}, {x0, y1, z1, x0, y1, z0},
                {x0, y0, z0, x0, y1, z0}, {x1, y0, z0, x1, y1, z0}, {x1, y0, z1, x1, y1, z1}, {x0, y0, z1, x0, y1, z1}};
        for (float[] ed : edges) lines.add(new Seg(ed[0], ed[1], ed[2], ed[3], ed[4], ed[5], color, color));
    }

    public record Row(int x, int z, float score, String storage, String extras, int chunks, int distance) {}

    public List<Row> topRows() {
        return top;
    }

    public boolean showHudList() {
        return hudList.isValue();
    }

    private void rebuildTop() {
        if (mc.player == null) return;
        float thr = threshold.getValue();
        Map<Long, ChunkInfo> sus = new HashMap<>();
        for (Map.Entry<Long, ChunkInfo> en : chunks.entrySet()) {
            if (effectiveScore(en.getValue()) >= thr) sus.put(en.getKey(), en.getValue());
        }

        double px = mc.player.getX(), pz = mc.player.getZ();
        List<Row> rows = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Map.Entry<Long, ChunkInfo> start : sus.entrySet()) {
            if (!seen.add(start.getKey())) continue;
            ArrayDeque<ChunkInfo> queue = new ArrayDeque<>(List.of(start.getValue()));
            ChunkInfo best = start.getValue();
            int shulkers = 0, doubles = 0, chests = 0, ender = 0, other = 0, size = 0;
            while (!queue.isEmpty()) {
                ChunkInfo c = queue.poll();
                size++;
                shulkers += c.shulkers;
                doubles += c.doubleHalves;
                chests += c.chests;
                ender += c.enderChests;
                other += c.barrels;
                if (c.score > best.score) best = c;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        long key = ChunkPos.toLong(c.x + dx, c.z + dz);
                        ChunkInfo n = sus.get(key);
                        if (n != null && seen.add(key)) queue.add(n);
                    }
                }
            }
            int bx = best.x * 16 + 8, bz = best.z * 16 + 8;
            float score = Math.min(100f, best.score + (size - 1) * 2f);
            rows.add(new Row(bx, bz, score, describeStorage(shulkers, doubles, chests, ender, other), best.extras,
                    size, (int) Math.hypot(bx - px, bz - pz)));
        }
        rows.sort(Comparator.comparingDouble((Row row) -> -row.score()).thenComparingInt(Row::distance));
        top = List.copyOf(rows.subList(0, Math.min(rows.size(), listSize.getInt())));
    }

    public int scoreColor(float score, int alpha) {
        float thr = threshold.getValue();
        float t = Math.max(0f, Math.min(1f, (score - thr) / Math.max(1f, 100f - thr)));
        return argb(alpha, 255, (int) (215 - 160 * t), (int) (70 - 20 * t));
    }

    private float effectiveScore(ChunkInfo info) {
        if (info.score <= 0) return 0;
        boolean nether = mc.world != null && mc.world.getRegistryKey() == World.NETHER;
        double scale = nether ? 8 : 1;
        double dist = Math.hypot(info.x * 16 + 8, info.z * 16 + 8) * scale;
        return dist < spawnIgnore.getValue() ? 0 : info.score;
    }

    private static final class ChunkInfo {
        final int x, z;
        float score;
        int gen;
        boolean fresh, alerted;
        int shulkers, doubleHalves, chests, enderChests, barrels;
        String extras = "";
        List<Container> containers = List.of();
        long scannedAt;

        ChunkInfo(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }

    private ChunkInfo info(int x, int z) {
        return chunks.computeIfAbsent(ChunkPos.toLong(x, z), k -> new ChunkInfo(x, z));
    }

    private String currentWorldId() {
        ServerInfo server = mc.getCurrentServerEntry();
        String host = server != null ? server.address : "singleplayer";
        return host + "_" + mc.world.getRegistryKey().getValue().getPath();
    }

    private void switchWorld() {
        if (worldId != null) save(false);
        chunks.clear();
        freshKeys.clear();
        top = List.of();
        worldId = mc.world == null ? null : currentWorldId();
        if (worldId != null) load();
    }

    private static final String FILE_HEADER = "#suschunks v2";

    private Path file() {
        String safe = worldId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        return mc.runDirectory.toPath().resolve("AmberWare").resolve("suschunks").resolve(safe + ".txt");
    }

    private void load() {
        Path file = file();
        if (!Files.exists(file)) return;
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.isEmpty() || !lines.get(0).equals(FILE_HEADER)) return;
            for (String line : lines.subList(1, lines.size())) {
                String[] p = line.split(" ", 12);
                if (p.length < 11) continue;
                ChunkInfo info = info(Integer.parseInt(p[0]), Integer.parseInt(p[1]));
                info.score = Float.parseFloat(p[2]);
                info.gen = Integer.parseInt(p[3]);
                info.fresh = p[4].equals("1");
                info.alerted = p[5].equals("1");
                info.shulkers = Integer.parseInt(p[6]);
                info.doubleHalves = Integer.parseInt(p[7]);
                info.chests = Integer.parseInt(p[8]);
                info.enderChests = Integer.parseInt(p[9]);
                info.barrels = Integer.parseInt(p[10]);
                info.extras = p.length > 11 ? p[11] : "";
            }
        } catch (IOException | RuntimeException ignored) {
        }
        dirty = false;
    }

    private void save(boolean async) {
        if (worldId == null || !dirty) return;
        StringBuilder out = new StringBuilder(FILE_HEADER).append('\n');
        for (ChunkInfo info : chunks.values()) {
            if (info.score <= 0 && info.gen != 1 && !info.fresh) continue;
            out.append(info.x).append(' ').append(info.z).append(' ')
                    .append(String.format(Locale.ROOT, "%.1f", info.score)).append(' ')
                    .append(info.gen).append(' ').append(info.fresh ? 1 : 0).append(' ').append(info.alerted ? 1 : 0).append(' ')
                    .append(info.shulkers).append(' ').append(info.doubleHalves).append(' ').append(info.chests).append(' ')
                    .append(info.enderChests).append(' ').append(info.barrels).append(' ')
                    .append(info.extras).append('\n');
        }
        Path file = file();
        String text = out.toString();
        dirty = false;
        Runnable write = () -> {
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, text, StandardCharsets.UTF_8);
            } catch (IOException ignored) {
            }
        };
        if (async) {
            Thread thread = new Thread(write, "AmberWare-SusChunks-save");
            thread.setDaemon(true);
            thread.start();
        } else {
            write.run();
        }
    }

    private void clearData() {
        chunks.clear();
        freshKeys.clear();
        top = List.of();
        dirty = false;
        if (worldId != null) {
            try {
                Files.deleteIfExists(file());
            } catch (IOException ignored) {
            }
        }
    }

    private static int argb(int a, int r, int g, int b) {
        return (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
    }
}
