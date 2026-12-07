package amberware.modules.impl.render;

import com.mojang.blaze3d.systems.RenderSystem;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.Heightmap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Matrix4f;
import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.grassfield.GrassFieldMesh;
import amberware.modules.impl.render.grassfield.GrassFieldRenderer;
import amberware.modules.impl.render.grassfield.TrampleSimulation;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.Render3D;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class Drugs extends ModuleStructure {
    public static Drugs getInstance() {
        return Instance.get(Drugs.class);
    }

    static final int MARGIN = 6;
    static final int REBUILD_DISTANCE = 4;
    static final int RECHECK_TICKS = 40;

    public SelectSetting drug = new SelectSetting("Drug",
            "The style of the trip: haze colour, flower colours and how Visuals / Realism behave. "
                    + "Heroin = warm golden haze and drowsy. Weed = soft green, saturated. "
                    + "LSD = shifting colours and a strongly warping world. Shrooms = lavender haze, breathing world.")
            .value("Heroin", "Weed", "LSD", "Shrooms")
            .selected("Heroin");

    public SliderSettings intensity = new SliderSettings("Intensity",
            "How strong the screen effects of Visuals and Realism are. 0 = none, 1 = full strength. "
                    + "Does not change the meadow or the fog.")
            .range(0.0f, 1.0f)
            .setValue(1.0f);

    public SliderSettings onset = new SliderSettings("Onset",
            "Seconds until everything has fully faded in after you turn the module on. The meadow spreads out "
                    + "from you while the haze rolls in. 0 = instant. Stops counting while the game is paused.")
            .range(0.0f, 60.0f)
            .setValue(20.0f);

    public SliderSettings duration = new SliderSettings("Duration",
            "Seconds until the effects wear off again. 0 = they last until you turn the module off. "
                    + "The module itself never switches off; toggle it to start a new trip. "
                    + "Time in pause menus does not count.")
            .range(0, 600)
            .setValue(0);

    public BooleanSetting visuals = new BooleanSetting("Visuals",
            "Screen effects: motion trails, a soft glow around bright things, colour grading and a gently "
                    + "warping world. The style depends on the Drug, the strength on Intensity.")
            .setValue(false);

    public BooleanSetting realism = new BooleanSetting("Realism",
            "Body effects: heavy eyelids that slowly droop shut and snap back open, slow breathing, "
                    + "a dark vignette and blurry vision in the distance.")
            .setValue(false);

    public BooleanSetting flowerField = new BooleanSetting("Flower field",
            "Grows a realistic 3D grass and flower meadow over the ground around you and closes the world off "
                    + "with thick haze, so only things close to you are visible.")
            .setValue(true);

    public SelectSetting fieldQuality = new SelectSetting("Field quality",
            "How many grass blades are drawn. Low = fastest, Ultra = densest grass. Higher quality uses more "
                    + "video memory and takes a little longer to build while you walk.")
            .value("Low", "Medium", "High", "Ultra")
            .selected("High")
            .visible(() -> flowerField.isValue());

    public SliderSettings fieldSize = new SliderSettings("Field size",
            "How far the meadow reaches around you, in blocks. Anything further away is hidden in the haze. "
                    + "Bigger fields cost more video memory.")
            .range(16, 32)
            .setValue(24)
            .visible(() -> flowerField.isValue());

    public SliderSettings viewDistance = new SliderSettings("View distance",
            "How far you can see through the haze, in blocks (where things are half faded). "
                    + "Lower = thicker, dreamier fog. Everything is fully hidden a few blocks before the field ends.")
            .range(4.0f, 18.0f)
            .setValue(9.0f)
            .visible(() -> flowerField.isValue());

    public SliderSettings grassHeight = new SliderSettings("Grass height",
            "Height of the tall grass in blocks. 0.4 = short lawn, 0.85 = knee-high meadow, "
                    + "1.3+ = wild overgrown field you wade through.")
            .range(0.3f, 1.6f)
            .setValue(0.85f)
            .visible(() -> flowerField.isValue());

    public SelectSetting grassType = new SelectSetting("Grass type",
            "Colour and condition of the grass. Lush = deep fresh green. Meadow = natural green with some dry "
                    + "blades. Dry summer = sun-bleached straw. Autumn = golden and rusty.")
            .value("Lush", "Meadow", "Dry summer", "Autumn")
            .selected("Meadow")
            .visible(() -> flowerField.isValue());

    public SliderSettings flowers = new SliderSettings("Flowers",
            "Flowers per block. 0 = only grass, 2 = a colourful meadow, 4 = a carpet of flowers. "
                    + "Their colours follow the Drug.")
            .range(0.0f, 4.0f)
            .setValue(2.0f)
            .visible(() -> flowerField.isValue());

    public SliderSettings flowerSize = new SliderSettings("Flower size",
            "Size of the flower heads. 1 = natural cosmos size.")
            .range(0.5f, 1.8f)
            .setValue(1.0f)
            .visible(() -> flowerField.isValue() && flowers.getValue() > 0f);

    public SliderSettings wind = new SliderSettings("Wind",
            "How hard the wind blows through the grass. 0 = completely still air, 1 = gentle breeze with "
                    + "gusts rolling across the field, 2 = stormy.")
            .range(0.0f, 2.0f)
            .setValue(1.0f)
            .visible(() -> flowerField.isValue());

    public SliderSettings windSpeed = new SliderSettings("Wind speed",
            "How fast the grass sways and how quickly gusts travel across the field. 1 = natural.")
            .range(0.2f, 3.0f)
            .setValue(1.0f)
            .visible(() -> flowerField.isValue() && wind.getValue() > 0f);

    public BooleanSetting walkPhysics = new BooleanSetting("Walk physics",
            "Grass is pushed aside and trampled flat where you and other players or mobs walk, "
                    + "then springs back and slowly stands up again.")
            .setValue(true)
            .visible(() -> flowerField.isValue());

    public SliderSettings trailTime = new SliderSettings("Trail time",
            "Seconds a trampled path stays visible before the grass has fully stood back up.")
            .range(2.0f, 30.0f)
            .setValue(8.0f)
            .visible(() -> flowerField.isValue() && walkPhysics.isValue());

    public SelectSetting growOn = new SelectSetting("Grow on",
            "Where the meadow grows. Natural ground = grass, dirt, moss, sand, gravel, stone, snow and similar. "
                    + "Everywhere = also on planks, bricks, wool and other full blocks. Never on slabs, stairs, "
                    + "fences, water or leaves.")
            .value("Natural ground", "Everywhere")
            .selected("Natural ground")
            .visible(() -> flowerField.isValue());

    public BooleanSetting hideVanilla = new BooleanSetting("Hide vanilla plants",
            "Hides Minecraft's own flat grass, ferns and flowers so they don't poke through the 3D meadow. "
                    + "The world reloads once when this switches on or off.")
            .setValue(true)
            .visible(() -> flowerField.isValue());

    public BooleanSetting cloudShadows = new BooleanSetting("Cloud shadows",
            "Soft shadows of clouds slowly drift across the field.")
            .setValue(true)
            .visible(() -> flowerField.isValue());

    final GrassFieldRenderer renderer = new GrassFieldRenderer();
    final GrassFieldRenderer.FrameData frame = new GrassFieldRenderer.FrameData();
    final AtomicReference<GrassFieldMesh.Result> finished = new AtomicReference<>();
    final TrampleSimulation trample = new TrampleSimulation();
    final List<TrampleSimulation.Body> bodies = new ArrayList<>();

    ExecutorService worker;
    volatile boolean building;
    long requestedGeneration;
    GrassFieldMesh.Snapshot requestedSnapshot;
    int requestedSettingsHash;
    ClientWorld lastWorld;
    int ticksSinceCheck;
    boolean loggedReady;

    float tripSeconds;
    float animSeconds;
    long lastFrameNanos = -1;
    float envelope;

    private static volatile boolean hideVanillaPlants;

    private static final Set<Block> REPLACED_PLANTS = Set.of(
            Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.FERN, Blocks.LARGE_FERN, Blocks.BUSH,
            Blocks.SHORT_DRY_GRASS, Blocks.TALL_DRY_GRASS,
            Blocks.SUNFLOWER, Blocks.LILAC, Blocks.ROSE_BUSH, Blocks.PEONY);

    private static final Set<Block> NATURAL_EXTRA = Set.of(
            Blocks.GRAVEL, Blocks.CLAY, Blocks.SNOW_BLOCK, Blocks.FARMLAND, Blocks.DIRT_PATH,
            Blocks.PACKED_MUD, Blocks.SUSPICIOUS_GRAVEL, Blocks.SUSPICIOUS_SAND);

    public Drugs() {
        super("Drugs", "Visual trip: a realistic flower meadow in thick haze, trails and drowsiness", ModuleCategory.RENDER);
        settings(drug, intensity, onset, duration, visuals, realism, flowerField, fieldQuality, fieldSize, viewDistance,
                grassHeight, grassType, flowers, flowerSize, wind, windSpeed, walkPhysics, trailTime, growOn,
                hideVanilla, cloudShadows);
    }

    public static boolean hidesVanillaPlants() {
        return hideVanillaPlants;
    }

    public static boolean isReplacedPlant(BlockState state) {
        return REPLACED_PLANTS.contains(state.getBlock()) || state.isIn(BlockTags.SMALL_FLOWERS);
    }

    private void setHideVanillaPlants(boolean hide) {
        if (hideVanillaPlants == hide) return;
        hideVanillaPlants = hide;
        if (mc.worldRenderer != null) mc.worldRenderer.reload();
    }

    @Override
    public void activate() {
        tripSeconds = 0f;
        requestedSnapshot = null;
        ticksSinceCheck = 0;
    }

    @Override
    public void deactivate() {
        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }
        building = false;
        GrassFieldMesh.Result pending = finished.getAndSet(null);
        if (pending != null) pending.free();
        requestedSnapshot = null;
        lastWorld = null;
        tripSeconds = 0f;
        envelope = 0f;
        lastFrameNanos = -1;
        loggedReady = false;
        setHideVanillaPlants(false);
        trample.close();
        renderer.close();
    }

    private record DrugPreset(int horizon, int zenith, String palette,
                              float gradeR, float gradeG, float gradeB, float bloom,
                              float trails, float warp, float saturation, float aberration,
                              float wind, float windSpeed, float clouds, float nodding) {
    }

    private static final DrugPreset HEROIN = new DrugPreset(0xEDD29C, 0xC3C9D1, "Cosmos",
            1.07f, 1.0f, 0.86f, 0.35f, 0.72f, 0.12f, 0.9f, 0.0008f, 0.7f, 0.8f, 0.7f, 0.85f);
    private static final DrugPreset WEED = new DrugPreset(0xDCE3A8, 0xC5CFC2, "Pastel",
            0.98f, 1.05f, 0.9f, 0.2f, 0.45f, 0.3f, 1.25f, 0.001f, 0.9f, 1.0f, 0.6f, 0.5f);
    private static final DrugPreset LSD = new DrugPreset(0xF2C6DA, 0xBCC3EA, "Sunset",
            1.0f, 1.0f, 1.0f, 0.3f, 0.85f, 1.0f, 1.65f, 0.0045f, 1.1f, 1.4f, 0.8f, 0.15f);
    private static final DrugPreset SHROOMS = new DrugPreset(0xDCC6E8, 0xB6B5DA, "Snow",
            1.0f, 0.95f, 1.08f, 0.25f, 0.6f, 0.6f, 1.35f, 0.0018f, 0.8f, 0.9f, 0.7f, 0.3f);

    private DrugPreset preset() {
        return switch (drug.getSelected()) {
            case "Weed" -> WEED;
            case "LSD" -> LSD;
            case "Shrooms" -> SHROOMS;
            default -> HEROIN;
        };
    }

    private float density() {
        return switch (fieldQuality.getSelected()) {
            case "Low" -> 14f;
            case "Medium" -> 22f;
            case "Ultra" -> 46f;
            default -> 34f;
        };
    }

    private float[] grassLook() {
        return switch (grassType.getSelected()) {
            case "Lush" -> new float[]{0x3F8C22, 0.03f};
            case "Dry summer" -> new float[]{0x8C8A3C, 0.45f};
            case "Autumn" -> new float[]{0x8E7128, 0.35f};
            default -> new float[]{0x4E8A1E, 0.1f};
        };
    }

    private float radius() {
        return fieldSize.getInt();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        ClientWorld world = mc.world;
        if (world == null || mc.player == null) return;

        if (!mc.isPaused()) tripSeconds += 0.05f;
        updateEnvelope();

        if (world != lastWorld) {
            lastWorld = world;
            requestedSnapshot = null;
            GrassFieldMesh.Result stale = finished.getAndSet(null);
            if (stale != null) stale.free();
            trample.reset();
            renderer.close();
        }

        setHideVanillaPlants(flowerField.isValue() && hideVanilla.isValue() && envelope > 0.35f);

        if (!flowerField.isValue() || building) return;

        int half = (int) radius() + MARGIN;
        int settingsHash = settingsHash();
        BlockPos playerPos = mc.player.getBlockPos();

        boolean moved = requestedSnapshot == null
                || requestedSnapshot.halfSize() != half
                || horizontalDistanceSq(playerPos, requestedSnapshot) > REBUILD_DISTANCE * REBUILD_DISTANCE;

        if (moved || settingsHash != requestedSettingsHash) {
            int ax = moved ? playerPos.getX() : requestedSnapshot.anchorX();
            int ay = moved ? playerPos.getY() : requestedSnapshot.anchorY();
            int az = moved ? playerPos.getZ() : requestedSnapshot.anchorZ();
            requestBuild(snapshot(world, ax, ay, az, half), settingsHash);
            ticksSinceCheck = 0;
            return;
        }

        if (++ticksSinceCheck >= RECHECK_TICKS) {
            ticksSinceCheck = 0;
            GrassFieldMesh.Snapshot fresh = snapshot(world, requestedSnapshot.anchorX(), requestedSnapshot.anchorY(),
                    requestedSnapshot.anchorZ(), half);
            if (!Arrays.equals(fresh.surface(), requestedSnapshot.surface())
                    || !Arrays.equals(fresh.terrain(), requestedSnapshot.terrain())) {
                requestBuild(fresh, settingsHash);
            }
        }
    }

    private void updateEnvelope() {
        float onsetSeconds = onset.getValue();
        float value = onsetSeconds <= 0.05f ? 1f : smooth(tripSeconds / onsetSeconds);

        float durationSeconds = duration.getValue();
        if (durationSeconds >= 5f) {
            float comedown = Math.max(onsetSeconds, 5f);
            value *= 1f - smooth((tripSeconds - durationSeconds) / comedown);
        }
        envelope = value;
    }

    private void requestBuild(GrassFieldMesh.Snapshot snapshot, int settingsHash) {
        if (worker == null) {
            worker = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "AmberWare-FlowerField");
                t.setDaemon(true);
                t.setPriority(Thread.NORM_PRIORITY - 1);
                return t;
            });
        }

        float[] look = grassLook();
        GrassFieldMesh.Settings meshSettings = new GrassFieldMesh.Settings(
                density(), grassHeight.getValue(), flowers.getValue(), flowerSize.getValue(), true,
                (int) look[0], preset().palette(), look[1]);
        long generation = ++requestedGeneration;
        requestedSnapshot = snapshot;
        requestedSettingsHash = settingsHash;
        building = true;

        worker.execute(() -> {
            try {
                GrassFieldMesh.Result result = new GrassFieldMesh(snapshot, meshSettings, generation).build();
                GrassFieldMesh.Result previous = finished.getAndSet(result);
                if (previous != null) previous.free();
            } catch (Throwable t) {
                System.err.println("[AmberWare] Flower field mesh build failed: " + t);
            } finally {
                building = false;
            }
        });
    }

    private GrassFieldMesh.Snapshot snapshot(ClientWorld world, int ax, int ay, int az, int half) {
        int size = half * 2 + 1;
        float[] surface = new float[size * size];
        float[] terrain = new float[size * size];
        float limitSq = (half + 2f) * (half + 2f);
        int bottom = world.getBottomY();
        boolean everywhere = growOn.isSelected("Everywhere");
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (int dz = -half; dz <= half; dz++) {
            for (int dx = -half; dx <= half; dx++) {
                int index = (dz + half) * size + (dx + half);
                surface[index] = Float.NaN;
                terrain[index] = Float.NaN;
                if (dx * dx + dz * dz > limitSq) continue;

                int wx = ax + dx;
                int wz = az + dz;
                if (!world.getChunkManager().isChunkLoaded(wx >> 4, wz >> 4)) continue;

                int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, wx, wz);
                if (top <= bottom) continue;

                pos.set(wx, top - 1, wz);
                BlockState state = world.getBlockState(pos);
                VoxelShape shape = state.getCollisionShape(world, pos);
                double maxY = shape.isEmpty() ? 0.9 : Math.min(1.0, shape.getMax(Direction.Axis.Y));
                terrain[index] = (float) (top - 1 + maxY);

                if (!state.getFluidState().isEmpty() || shape.isEmpty()) continue;
                if (maxY < 0.9 || !Block.isFaceFullSquare(shape, Direction.UP) && !NATURAL_EXTRA.contains(state.getBlock())) {
                    continue;
                }
                if (!everywhere && !isNaturalGround(state)) continue;
                surface[index] = terrain[index];
            }
        }
        return new GrassFieldMesh.Snapshot(ax, ay, az, half, surface, terrain);
    }

    private static boolean isNaturalGround(BlockState state) {
        return state.isIn(BlockTags.DIRT) || state.isIn(BlockTags.SAND) || state.isIn(BlockTags.BASE_STONE_OVERWORLD)
                || state.isIn(BlockTags.TERRACOTTA) || NATURAL_EXTRA.contains(state.getBlock());
    }

    private static int horizontalDistanceSq(BlockPos pos, GrassFieldMesh.Snapshot snapshot) {
        int dx = pos.getX() - snapshot.anchorX();
        int dz = pos.getZ() - snapshot.anchorZ();
        return dx * dx + dz * dz;
    }

    private int settingsHash() {
        return Objects.hash(fieldQuality.getSelected(), drug.getSelected(), fieldSize.getInt(),
                Math.round(grassHeight.getValue() * 100f), grassType.getSelected(),
                Math.round(flowers.getValue() * 10f), Math.round(flowerSize.getValue() * 10f), growOn.getSelected());
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        ClientWorld world = mc.world;
        if (world == null || mc.player == null || world != lastWorld) return;

        long now = System.nanoTime();
        float frameSeconds = lastFrameNanos < 0 ? 0f : Math.min(0.1f, (now - lastFrameNanos) / 1.0e9f);
        lastFrameNanos = now;
        float dt = mc.isPaused() ? 0f : frameSeconds;
        animSeconds = (animSeconds + dt) % 10000f;

        GrassFieldMesh.Result result = finished.getAndSet(null);
        if (result != null) {
            if (result.generation > renderer.latestGeneration()) {
                if (!loggedReady) {
                    loggedReady = true;
                    System.out.println("[AmberWare] Drugs: flower field ready - " + result.vertexCount + " vertices, "
                            + result.sectors.size() + " sectors, sun angle " + sunDegrees(e.getPartialTicks()));
                }
                renderer.upload(result);
            } else {
                result.free();
            }
        }
        if (envelope <= 0.001f) return;

        float tickDelta = e.getPartialTicks();
        Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();
        fillFrame(world, camera, tickDelta);

        boolean field = flowerField.isValue();
        boolean composite = field || frame.visuals > 0f || frame.realism > 0f;

        if (field) {
            bodies.clear();
            if (walkPhysics.isValue()) collectBodies(world, camera, tickDelta, radius());
            trample.setTrailSeconds(trailTime.getValue());
            ByteBuffer pixels = trample.update(camera.x, camera.z, bodies, dt);
            if (pixels != null) renderer.uploadTrample(pixels);
        }

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(e.getStack().peek().getPositionMatrix());
        Matrix4f projection = new Matrix4f(Render3D.lastProjMat);
        renderer.render(frame, modelView, projection, field, composite);
    }

    private float sunDegrees(float tickDelta) {
        try {
            Float value = mc.gameRenderer.getCamera().getEnvironmentAttributeInterpolator()
                    .get(EnvironmentAttributes.SUN_ANGLE_VISUAL, tickDelta);
            if (value != null) return value;
        } catch (RuntimeException ignored) {
        }
        Float value = mc.world.getEnvironmentAttributes().getAttributeValue(EnvironmentAttributes.SUN_ANGLE_VISUAL);
        return value != null ? value : 0f;
    }

    private void fillFrame(ClientWorld world, Vec3d camera, float tickDelta) {
        GrassFieldRenderer.FrameData f = frame;
        DrugPreset p = preset();
        float strength = envelope * intensity.getValue();

        f.cameraX = camera.x;
        f.cameraY = camera.y;
        f.cameraZ = camera.z;
        f.time = animSeconds;

        float windAngle = 0.65f + 0.45f * MathHelper.sin(f.time * 0.021f);
        f.windX = MathHelper.cos(windAngle);
        f.windZ = MathHelper.sin(windAngle);
        f.windStrength = p.wind() * wind.getValue() * 1.15f;
        f.windSpeed = p.windSpeed() * windSpeed.getValue();

        float angle = sunDegrees(tickDelta) * MathHelper.RADIANS_PER_DEGREE;
        float sx = -MathHelper.sin(angle), sy = MathHelper.cos(angle), sz = 0.3f;
        float sl = MathHelper.sqrt(sx * sx + sy * sy + sz * sz);
        f.sunX = sx / sl;
        f.sunY = sy / sl;
        f.sunZ = sz / sl;
        f.daylight = MathHelper.clamp(MathHelper.cos(angle) * 2.0f + 0.5f, 0.0f, 1.0f);
        f.rain = world.getRainGradient(tickDelta);

        float radius = radius();
        f.radius = radius;
        f.lodStart = Math.max(5f, radius * 0.28f);
        f.cloudAmount = p.clouds();
        f.cloudShadows = cloudShadows.isValue() ? 1f : 0f;
        f.growth = envelope;
        f.envelope = envelope;
        f.fog = flowerField.isValue();
        f.visibility = Math.min(viewDistance.getValue(), radius * 0.6f);
        setColor(p.horizon(), true);
        setColor(p.zenith(), false);

        f.visuals = visuals.isValue() ? strength : 0f;
        f.trails = p.trails();
        f.warp = p.warp();
        f.saturation = p.saturation();
        f.gradeR = p.gradeR();
        f.gradeG = p.gradeG();
        f.gradeB = p.gradeB();
        f.bloom = p.bloom();
        f.aberration = visuals.isValue() ? p.aberration() * strength : 0f;
        f.hueShift = switch (drug.getSelected()) {
            case "LSD" -> (f.time * 0.45f) % MathHelper.TAU;
            case "Shrooms" -> 0.35f * MathHelper.sin(f.time * 0.3f);
            default -> 0f;
        };

        f.realism = realism.isValue() ? strength : 0f;
        f.eyelids = realism.isValue() ? eyelids(f.time, p.nodding()) * strength : 0f;
        f.breath = f.time * MathHelper.TAU * 0.22f;
    }

    private static float eyelids(float time, float nodding) {
        float period = 13f;
        int cycle = (int) Math.floor(time / period);
        float phase = time - cycle * period;
        float amplitude = nodding * (0.55f + 0.4f * cycleRandom(cycle));
        float closing;
        if (phase < 3f) {
            closing = smooth(phase / 3f);
        } else if (phase < 4.2f) {
            closing = 1f;
        } else if (phase < 4.7f) {
            closing = 1f - smooth((phase - 4.2f) / 0.5f);
        } else {
            closing = 0f;
        }
        return Math.min(0.92f, 0.12f * nodding + amplitude * closing);
    }

    private static float cycleRandom(int cycle) {
        int h = cycle * 0x27D4EB2D;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return (h & 0xFFFF) / 65535f;
    }

    private void setColor(int rgb, boolean horizon) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        if (horizon) {
            frame.horizonR = r;
            frame.horizonG = g;
            frame.horizonB = b;
        } else {
            frame.zenithR = r;
            frame.zenithG = g;
            frame.zenithB = b;
        }
    }

    private static float smooth(float t) {
        t = MathHelper.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private void collectBodies(ClientWorld world, Vec3d camera, float tickDelta, float fieldRadius) {
        double maxDistSq = (fieldRadius + 2.0) * (fieldRadius + 2.0);
        GrassFieldMesh.Snapshot snapshot = renderer.meshSnapshot();

        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof LivingEntity) || entity.isSpectator() || entity.hasVehicle()) continue;
            Vec3d pos = entity.getLerpedPos(tickDelta);
            double dx = pos.x - camera.x;
            double dz = pos.z - camera.z;
            if (dx * dx + dz * dz > maxDistSq) continue;

            double heightAboveGround = 0.0;
            if (snapshot != null) {
                float surface = snapshot.surfaceAt(MathHelper.floor(pos.x) - snapshot.anchorX(),
                        MathHelper.floor(pos.z) - snapshot.anchorZ());
                if (Float.isNaN(surface)) continue;
                heightAboveGround = pos.y - surface;
            }
            if (heightAboveGround < -0.6 || heightAboveGround > 1.1) continue;

            double velocityX = (entity.getX() - entity.lastX) * 20.0;
            double velocityZ = (entity.getZ() - entity.lastZ) * 20.0;
            boolean grounded = entity.isOnGround() || heightAboveGround < 0.25;
            float radius = Math.max(0.25f, entity.getWidth() * 0.5f);
            float contact = (float) MathHelper.clamp(1.0 - heightAboveGround / 1.1, 0.0, 1.0);
            bodies.add(new TrampleSimulation.Body(pos.x, pos.y, pos.z, velocityX, velocityZ,
                    radius * (0.6f + 0.4f * contact), grounded));
        }
    }
}
