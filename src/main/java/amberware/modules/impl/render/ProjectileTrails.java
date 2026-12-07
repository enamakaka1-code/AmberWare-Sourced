package amberware.modules.impl.render;

import amberware.util.render.fx.FxBuffers;import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldChangeEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.impl.render.projectiletrails.ProjectileKind;
import amberware.modules.impl.render.projectiletrails.Trail;
import amberware.modules.impl.render.projectiletrails.TrailRibbon;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.util.Instance;
import amberware.util.render.fx.FxColorMode;
import amberware.util.repository.friend.FriendUtils;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class ProjectileTrails extends ModuleStructure {
    public static ProjectileTrails getInstance() {
        return Instance.get(ProjectileTrails.class);
    }

    private static final RenderPipeline DEPTH_PIPELINE = pipeline("depth", DepthTestFunction.LEQUAL_DEPTH_TEST);
    private static final RenderPipeline XRAY_PIPELINE = pipeline("xray", DepthTestFunction.NO_DEPTH_TEST);
    private static final RenderLayer DEPTH_LAYER = RenderLayer.of("amberware_projectile_trails",
            RenderSetup.builder(DEPTH_PIPELINE).expectedBufferSize(262144).build());
    private static final RenderLayer XRAY_LAYER = RenderLayer.of("amberware_projectile_trails_xray",
            RenderSetup.builder(XRAY_PIPELINE).expectedBufferSize(262144).build());

    private static RenderPipeline pipeline(String name, DepthTestFunction depth) {
        return RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                .withLocation(Identifier.of("amberware", "fx/projectile_trails_" + name))
                .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                .withCull(false)
                .withDepthTestFunction(depth)
                .withDepthWrite(false)
                .withBlend(BlendFunction.LIGHTNING)
                .build());
    }

    private final SelectSetting page = new SelectSetting("Page", "Which group of settings is shown.")
            .value("Projectiles", "Look", "Colours");

    private final MultiSelectSetting types = new MultiSelectSetting("Types", "Which projectiles leave a trail.")
            .value(ProjectileKind.labels())
            .selected("Arrows", "Tridents", "Pearls", "Potions", "Wind charges", "Fireworks")
            .visible(() -> page.isSelected("Projectiles"));
    private final MultiSelectSetting owners = new MultiSelectSetting("Thrown by", "Whose projectiles leave a trail.")
            .value("Self", "Friends", "Others").selected("Self", "Friends", "Others")
            .visible(() -> page.isSelected("Projectiles"));
    private final SliderSettings range = new SliderSettings("Range", "Ignore projectiles further away than this.")
            .range(8, 256).setValue(96f)
            .visible(() -> page.isSelected("Projectiles"));
    private final SliderSettings maxTrails = new SliderSettings("Max trails", "Trails drawn at once.")
            .range(1, 64).setValue(32f)
            .visible(() -> page.isSelected("Projectiles"));

    private final SelectSetting style = new SelectSetting("Style",
            "Ribbon = smooth glowing band, Helix = two strands twisting around the path, "
                    + "Comet = glowing sparks that shrink behind it, Dashes = a moving dashed line.")
            .value("Ribbon", "Helix", "Comet", "Dashes")
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings length = new SliderSettings("Length", "How many seconds of flight the trail shows.")
            .range(0.2f, 4f).setValue(1.2f)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings width = new SliderSettings("Width", "Trail width in blocks.")
            .range(0.02f, 0.6f).setValue(0.12f)
            .visible(() -> page.isSelected("Look"));
    private final BooleanSetting glow = new BooleanSetting("Glow", "A wide soft halo around the trail.")
            .setValue(true)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings glowSize = new SliderSettings("Glow size", "How wide the halo is compared to the trail.")
            .range(1.5f, 6f).setValue(3f)
            .visible(() -> page.isSelected("Look") && glow.isValue());
    private final SliderSettings landFade = new SliderSettings("Fade after landing", "Seconds the trail lingers once it lands.")
            .range(0.1f, 3f).setValue(0.8f)
            .visible(() -> page.isSelected("Look"));
    private final SliderSettings opacity = new SliderSettings("Opacity", "Brightness of the trails.")
            .range(0.1f, 1f).setValue(0.85f)
            .visible(() -> page.isSelected("Look"));
    private final BooleanSetting throughWalls = new BooleanSetting("Through walls", "Show trails behind blocks.")
            .setValue(false)
            .visible(() -> page.isSelected("Look"));

    private final SelectSetting colourBy = new SelectSetting("Colour by",
            "Type = a colour per kind of projectile. Owner = you, friends and others each get a colour. Theme = ClickGUI colours.")
            .value("Type", "Owner", "Theme")
            .visible(() -> page.isSelected("Colours"));
    private final BooleanSetting potionColours = new BooleanSetting("Potion colours", "Potions use the colour of their effect.")
            .setValue(true)
            .visible(() -> page.isSelected("Colours") && colourBy.isSelected("Type"));
    private final FxColorMode theme = new FxColorMode("Colour", "Gradient", 0xFFFF5A5A, 0xFFFFC34A,
            () -> page.isSelected("Colours") && colourBy.isSelected("Theme"));
    private final ColorSetting selfColour = new ColorSetting("Your colour", "Colour of your own projectiles.")
            .value(0xFF7C3AED).visible(() -> page.isSelected("Colours") && colourBy.isSelected("Owner"));
    private final ColorSetting friendColour = new ColorSetting("Friend colour", "Colour of your friends' projectiles.")
            .value(0xFF55FF8A).visible(() -> page.isSelected("Colours") && colourBy.isSelected("Owner"));
    private final ColorSetting otherColour = new ColorSetting("Other colour", "Colour of everyone else's projectiles.")
            .value(0xFFFF4D55).visible(() -> page.isSelected("Colours") && colourBy.isSelected("Owner"));
    private final Map<ProjectileKind, ColorSetting> typeColours = new EnumMap<>(ProjectileKind.class);

    private final Map<Integer, Trail> trails = new HashMap<>();
    private final BufferAllocator allocator = new BufferAllocator(262144);

    public ProjectileTrails() {
        super("ProjectileTrails", "Glowing trails behind arrows, pearls and other projectiles", ModuleCategory.RENDER);
        for (ProjectileKind kind : ProjectileKind.values()) {
            typeColours.put(kind, new ColorSetting(kind.label + " colour", "Trail colour for " + kind.label.toLowerCase() + ".")
                    .value(kind.defaultColor)
                    .visible(() -> page.isSelected("Colours") && colourBy.isSelected("Type")));
        }
        settings(page, types, owners, range, maxTrails,
                style, length, width, glow, glowSize, landFade, opacity, throughWalls,
                colourBy, potionColours, theme.mode, theme.first, theme.second, selfColour, friendColour, otherColour);
        for (ProjectileKind kind : ProjectileKind.values()) settings(typeColours.get(kind));
    }

    @Override
    public void deactivate() {
        trails.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        trails.clear();
    }

    @EventHandler
    public void onWorldChange(WorldChangeEvent e) {
        trails.clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (mc.world == null || mc.player == null) return;
        double maxSq = range.getValue() * range.getValue();
        for (Trail trail : trails.values()) trail.seen = false;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof ProjectileEntity projectile)) continue;
            ProjectileKind kind = ProjectileKind.of(projectile);
            if (kind == null || !types.isSelected(kind.label) || !ownerAllowed(projectile)) continue;
            if (projectile.squaredDistanceTo(mc.player) > maxSq) continue;
            Trail trail = trails.get(projectile.getId());
            if (trail == null) {
                if (trails.size() >= maxTrails.getInt() || landed(projectile)) continue;
                trail = new Trail(projectile.getId());
                trails.put(projectile.getId(), trail);
            }
            trail.entity = projectile;
            trail.kind = kind;
            trail.color = colourOf(projectile, kind, trail.seed);
            trail.seen = true;
        }
        long now = System.currentTimeMillis();
        Iterator<Trail> it = trails.values().iterator();
        while (it.hasNext()) {
            Trail trail = it.next();
            if (trail.endedAt == 0L && (!trail.seen || landed(trail.entity))) trail.endedAt = now;
            if (trail.endedAt != 0L && now - trail.endedAt > (long) (landFade.getValue() * 1000f)) it.remove();
        }
    }

    private boolean ownerAllowed(ProjectileEntity projectile) {
        Entity owner = projectile.getOwner();
        if (owner == mc.player) return owners.isSelected("Self");
        if (owner instanceof PlayerEntity && FriendUtils.isFriend(owner)) return owners.isSelected("Friends");
        return owners.isSelected("Others");
    }

    private static boolean landed(ProjectileEntity projectile) {
        if (projectile == null || projectile.isRemoved()) return true;
        if (projectile instanceof PersistentProjectileEntity arrow && arrow.isInGround()) return true;
        return projectile.age > 2 && projectile.getVelocity().lengthSquared() < 1.0e-5;
    }

    private int colourOf(ProjectileEntity projectile, ProjectileKind kind, int seed) {
        return switch (colourBy.getSelected()) {
            case "Owner" -> {
                Entity owner = projectile.getOwner();
                if (owner == mc.player) yield selfColour.getColor();
                if (owner instanceof PlayerEntity && FriendUtils.isFriend(owner)) yield friendColour.getColor();
                yield otherColour.getColor();
            }
            case "Theme" -> theme.get(seed * 37);
            default -> {
                if (kind == ProjectileKind.POTION && potionColours.isValue() && projectile instanceof ThrownItemEntity thrown) {
                    PotionContentsComponent contents = thrown.getStack().get(DataComponentTypes.POTION_CONTENTS);
                    if (contents != null) yield 0xFF000000 | contents.getColor();
                }
                yield typeColours.get(kind).getColor();
            }
        };
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (trails.isEmpty() || mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();
        long lifeMs = (long) (length.getValue() * 1000f);
        float delta = e.getPartialTicks();
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        Matrix4f m = e.getStack().peek().getPositionMatrix();
        VertexConsumerProvider.Immediate immediate = FxBuffers.of(allocator);
        VertexConsumer buf = immediate.getBuffer(throughWalls.isValue() ? XRAY_LAYER : DEPTH_LAYER);
        float time = (now % 100_000L) / 1000f;

        for (Trail trail : trails.values()) {
            if (trail.endedAt == 0L && trail.entity != null) trail.sample(trail.entity.getLerpedPos(delta), now);
            trail.trim(now, lifeMs);
            int n = trail.points.size();
            if (n < 2) continue;

            Vector3f[] p = new Vector3f[n];
            float[] fade = new float[n];
            int i = 0;
            for (Trail.Point point : trail.points) {
                p[i] = new Vector3f((float) (point.pos().x - cam.x), (float) (point.pos().y - cam.y), (float) (point.pos().z - cam.z));
                float age = Math.min(1f, (now - point.time()) / (float) lifeMs);
                fade[i] = (float) Math.pow(1f - age, 1.4);
                i++;
            }
            float alpha = opacity.getValue();
            if (trail.endedAt != 0L) alpha *= 1f - Math.min(1f, (now - trail.endedAt) / (landFade.getValue() * 1000f));
            if (alpha <= 0.01f) continue;
            draw(buf, m, trail, p, fade, n, alpha, time);
        }
        immediate.draw();
    }

    private void draw(VertexConsumer buf, Matrix4f m, Trail trail, Vector3f[] p, float[] fade, int n, float alpha, float time) {
        int c = trail.color;
        int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
        int wr = Math.min(255, r + 90), wg = Math.min(255, g + 90), wb = Math.min(255, b + 90);
        float w = width.getValue();
        if (glow.isValue()) TrailRibbon.ribbon(buf, m, p, fade, n, w * glowSize.getValue(), r, g, b, alpha * 0.22f, 0, 0f);
        switch (style.getSelected()) {
            case "Helix" -> {
                TrailRibbon.helix(buf, m, p, fade, n, w * 1.6f, w * 0.35f, time * 6f + trail.seed, wr, wg, wb, alpha);
                TrailRibbon.ribbon(buf, m, p, fade, n, w * 0.3f, r, g, b, alpha * 0.6f, 0, 0f);
            }
            case "Comet" -> {
                TrailRibbon.ribbon(buf, m, p, fade, n, w * 0.35f, wr, wg, wb, alpha * 0.8f, 0, 0f);
                TrailRibbon.comet(buf, m, p, fade, n, w * 2.2f, Math.max(1, n / 14), r, g, b, alpha);
            }
            case "Dashes" -> TrailRibbon.ribbon(buf, m, p, fade, n, w, wr, wg, wb, alpha, 3, -time * 18f);
            default -> {
                TrailRibbon.ribbon(buf, m, p, fade, n, w, r, g, b, alpha, 0, 0f);
                TrailRibbon.ribbon(buf, m, p, fade, n, w * 0.35f, wr, wg, wb, alpha, 0, 0f);
            }
        }
    }
}
