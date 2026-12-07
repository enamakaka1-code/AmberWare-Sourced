package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.DrawEvent;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldLoadEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.MultiSelectSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.Instance;
import amberware.util.math.Projection;
import amberware.util.modules.esp.RwPrefix;
import amberware.util.network.Network;
import amberware.util.render.Render2D;
import amberware.util.render.Render3D;
import amberware.util.render.font.Fonts;
import amberware.util.repository.friend.FriendUtils;
import amberware.util.string.PlayerInteractionHelper;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import org.joml.Vector4d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class Esp extends ModuleStructure {
    public static Esp getInstance() {
        return Instance.get(Esp.class);
    }

    private static final Identifier SHULKER_TEXTURE = Identifier.of("amberware", "textures/features/esp/container.png");
    private static final int WHITE = 0xFFFFFFFF;
    private static final float TEXT_SIZE = 5.5f;

    private static final float TAG_NAME = 6f;
    private static final float TAG_SMALL = 5.4f;
    private static final float TAG_PAD = 4f;
    private static final float TAG_PAD_Y = 2f;
    private static final float TAG_ROW = 8f;
    private static final float TAG_BASELINE = 6.1f;
    private static final float TAG_GAP = 3.5f;
    private static final float TAG_BAR = 1.5f;
    private static final float TAG_MIN_WIDTH = 40f;
    private static final float TAG_RADIUS = 3.5f;
    private static final float ASCENT = 0.95f;
    private static final float GEAR = 8f;
    private static final float GEAR_GAP = 1.5f;
    private static final int RED = 0xF87171, YELLOW = 0xFDE047, GREEN = 0x4ADE80;
    private static final int GOLD = 0xFFFBBF24;
    private static final EquipmentSlot[] GEAR_SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};
    private static final String[] COUNTS = new String[100];
    private static final Comparator<PlayerEntity> FAR_FIRST =
            (a, b) -> Double.compare(b.squaredDistanceTo(mc.player), a.squaredDistanceTo(mc.player));

    public MultiSelectSetting entityType = new MultiSelectSetting("Entity Type",
            "What to show: other players, and dropped items (shulker boxes show their contents).")
            .value("Player", "Item").selected("Player", "Item");

    private final MultiSelectSetting playerSetting = new MultiSelectSetting("Player Settings",
            "What to draw on players. Box = the outline (style below). Health = a bar beside the box. "
                    + "Armor = their armor and held items above the name tag, with durability bars. "
                    + "NameTags = name, rank and clan. Tag Health = health number and bar in the name tag "
                    + "(gold = absorption). Ping = their ping in ms. Hand Items = what they're holding, under the box. "
                    + "Distance = how far away they are.")
            .value("Box", "Health", "Armor", "NameTags", "Tag Health", "Ping", "Hand Items", "Distance")
            .selected("Box", "Health", "Armor", "NameTags", "Tag Health", "Ping", "Hand Items")
            .visible(() -> entityType.isSelected("Player"));

    public SelectSetting boxType = new SelectSetting("Type",
            "Corner = only the corners of a 2D box. Full = a whole 2D rectangle. 3D Box = a box around them in "
                    + "the world.")
            .value("Corner", "Full", "3D Box").selected("Corner")
            .visible(() -> playerSetting.isSelected("Box"));

    public ColorSetting boxColor = new ColorSetting("Box Color", "Colour of the box for everyone who isn't a friend.")
            .value(0xFFFFAA00)
            .visible(() -> playerSetting.isSelected("Box"));

    public ColorSetting friendColor = new ColorSetting("Friend Color", "Colour of the box and the name tag accent for friends.")
            .value(0xFF00FF00)
            .visible(() -> playerSetting.isSelected("Box") || playerSetting.isSelected("NameTags"));

    public BooleanSetting flatBoxOutline = new BooleanSetting("Outline",
            "A thin dark border around the box so it stays readable on bright backgrounds.")
            .setValue(true)
            .visible(() -> playerSetting.isSelected("Box") && !boxType.isSelected("3D Box"));

    public SliderSettings boxAlpha = new SliderSettings("Opacity", "How solid the box is, for every box type.")
            .setValue(1.0F).range(0.1F, 1.0F)
            .visible(() -> playerSetting.isSelected("Box"));

    public BooleanSetting throughWalls = new BooleanSetting("Through Walls",
            "3D Box only: show the box even when the player is behind blocks.")
            .setValue(true)
            .visible(() -> playerSetting.isSelected("Box") && boxType.isSelected("3D Box"));

    private final SliderSettings tagScale = new SliderSettings("Tag Scale",
            "Size of the name tag and its items. It stays this size on screen at any distance.")
            .setValue(1.0F).range(0.6F, 1.6F)
            .visible(() -> showsTag() || playerSetting.isSelected("Armor"));

    private final SliderSettings tagOpacity = new SliderSettings("Tag Opacity", "How solid the name tag background is.")
            .setValue(0.8F).range(0.2F, 1.0F)
            .visible(this::showsTag);

    public SliderSettings maxDistance = new SliderSettings("Max Distance",
            "Players and items further away than this many blocks are not shown.")
            .range(8, 256).setValue(128);

    private static final RenderLayer FILL_THROUGH = RenderLayer.of("amberware_esp_fill", RenderSetup.builder(RenderPipelines.register(
                    RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
                            .withLocation(Identifier.of("amberware", "pipeline/esp_fill"))
                            .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                            .withBlend(BlendFunction.TRANSLUCENT)
                            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()))
            .translucent().build());
    private static final RenderLayer LINES_THROUGH = RenderLayer.of("amberware_esp_lines", RenderSetup.builder(RenderPipelines.register(
                    RenderPipeline.builder(RenderPipelines.RENDERTYPE_LINES_SNIPPET)
                            .withLocation(Identifier.of("amberware", "pipeline/esp_lines"))
                            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                            .withDepthWrite(false)
                            .withCull(false)
                            .build()))
            .build());

    private final List<PlayerEntity> players = new ArrayList<>();
    private final Map<PlayerEntity, Tag> tags = new IdentityHashMap<>();
    private final ItemStack[] gear = new ItemStack[GEAR_SLOTS.length];
    private final int[] colours = new int[4];
    private int tickStamp;
    private long lastFrame;

    public Esp() {
        super("Esp", "Shows players and dropped items through walls", ModuleCategory.RENDER);
        settings(entityType, playerSetting, boxType, boxColor, friendColor, flatBoxOutline, boxAlpha, throughWalls,
                tagScale, tagOpacity, maxDistance);
    }

    @Override
    public void deactivate() {
        players.clear();
        tags.clear();
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        players.clear();
        tags.clear();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        players.clear();
        if (mc.world == null) return;
        int stamp = ++tickStamp;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) continue;
            if (player.getCustomName() != null && player.getCustomName().getString().startsWith("Ghost_")) continue;
            players.add(player);
            Tag tag = tags.get(player);
            if (tag == null) tags.put(player, tag = new Tag());
            tag.seen = stamp;
            refresh(tag, player);
        }
        Iterator<Tag> it = tags.values().iterator();
        while (it.hasNext()) {
            if (it.next().seen != stamp) it.remove();
        }
        if (mc.player != null) players.sort(FAR_FIRST);
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (!entityType.isSelected("Player") || !playerSetting.isSelected("Box") || !boxType.isSelected("3D Box")) return;
        if (players.isEmpty()) return;

        float tickDelta = e.getPartialTicks();
        Vec3d cam = Render3D.lastCameraPos;
        float alpha = boxAlpha.getValue();
        boolean through = throughWalls.isValue();
        MatrixStack.Entry entry = e.getStack().peek();
        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();

        List<Edge> lines = new ArrayList<>();
        VertexConsumer fill = through ? immediate.getBuffer(FILL_THROUGH) : null;
        for (PlayerEntity player : players) {
            Vec3d pos = player.getLerpedPos(tickDelta);
            double distance = cam.distanceTo(pos);
            if (distance < 1 || distance > maxDistance.getValue()) continue;

            int colour = colourFor(player);
            int line = withAlpha(colour, alpha);
            int face = withAlpha(colour, 0.18f * alpha);
            Box box = player.getDimensions(player.getPose()).getBoxAt(pos.x, pos.y, pos.z);

            if (through) {
                float x0 = (float) (box.minX - cam.x), y0 = (float) (box.minY - cam.y), z0 = (float) (box.minZ - cam.z);
                float x1 = (float) (box.maxX - cam.x), y1 = (float) (box.maxY - cam.y), z1 = (float) (box.maxZ - cam.z);
                cubeFaces(fill, entry, x0, y0, z0, x1, y1, z1, face);
                cubeEdges(lines, x0, y0, z0, x1, y1, z1, line);
            } else {
                Render3D.drawBox(box, withAlpha(colour, 0.6f * alpha), 2f, false, true, true);
                Render3D.drawBox(box, line, 2f, true, false, true);
            }
        }
        if (!through) return;
        immediate.draw(FILL_THROUGH);
        if (!lines.isEmpty()) {
            VertexConsumer buffer = immediate.getBuffer(LINES_THROUGH);
            for (Edge l : lines) {
                Vector3f normal = new Vector3f(l.x1() - l.x0(), l.y1() - l.y0(), l.z1() - l.z0()).normalize();
                buffer.vertex(entry, l.x0(), l.y0(), l.z0()).color(l.colour()).normal(entry, normal).lineWidth(2f);
                buffer.vertex(entry, l.x1(), l.y1(), l.z1()).color(l.colour()).normal(entry, normal).lineWidth(2f);
            }
            immediate.draw(LINES_THROUGH);
        }
    }

    private static void cubeFaces(VertexConsumer b, MatrixStack.Entry e, float x0, float y0, float z0,
                                  float x1, float y1, float z1, int c) {
        float[][] faces = {
                {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1}, {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
                {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0}, {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
                {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0}, {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1}};
        for (float[] f : faces) {
            for (int i = 0; i < 4; i++) b.vertex(e, f[i * 3], f[i * 3 + 1], f[i * 3 + 2]).color(c);
        }
    }

    private record Edge(float x0, float y0, float z0, float x1, float y1, float z1, int colour) {
    }

    private static void cubeEdges(List<Edge> out, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        float[][] edges = {
                {x0, y0, z0, x1, y0, z0}, {x1, y0, z0, x1, y0, z1}, {x1, y0, z1, x0, y0, z1}, {x0, y0, z1, x0, y0, z0},
                {x0, y1, z0, x1, y1, z0}, {x1, y1, z0, x1, y1, z1}, {x1, y1, z1, x0, y1, z1}, {x0, y1, z1, x0, y1, z0},
                {x0, y0, z0, x0, y1, z0}, {x1, y0, z0, x1, y1, z0}, {x1, y0, z1, x1, y1, z1}, {x0, y0, z1, x0, y1, z1}};
        for (float[] ed : edges) out.add(new Edge(ed[0], ed[1], ed[2], ed[3], ed[4], ed[5], c));
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        DrawContext context = e.getDrawContext();
        float tickDelta = e.getPartialTicks();
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        long now = System.nanoTime();
        float dt = lastFrame == 0L ? 0f : Math.min(0.1f, (now - lastFrame) / 1.0E9f);
        lastFrame = now;

        if (entityType.isSelected("Player")) {
            boolean tagged = showsTag();
            for (PlayerEntity player : players) {
                Vec3d pos = player.getLerpedPos(tickDelta);
                double distance = cam.distanceTo(pos);
                if (distance < 1 || distance > maxDistance.getValue()) continue;

                Vector4d projected = Projection.getVector4D(player, tickDelta);
                if (Projection.cantSee(projected)) continue;
                Vector4d box = toFixed(projected);
                Tag tag = tags.get(player);

                if (playerSetting.isSelected("Box") && !boxType.isSelected("3D Box")) drawBox(box, colourFor(player));
                if (playerSetting.isSelected("Health")) drawHealth(player, box);
                if (playerSetting.isSelected("Hand Items")) drawHands(player, box);

                float top = (float) box.y - 2f;
                if (tagged && tag != null) {
                    float tagTop = drawTag(tag, player, centerX(box), top, distance, dt);
                    if (tagTop < top) top = tagTop - 1.5f * tagScale();
                }
                if (playerSetting.isSelected("Armor")) drawArmor(context, player, centerX(box), top);
            }
        }

        if (entityType.isSelected("Item")) {
            for (Entity entity : PlayerInteractionHelper.streamEntities().toList()) {
                if (!(entity instanceof ItemEntity item)) continue;
                if (cam.distanceTo(entity.getLerpedPos(tickDelta)) > maxDistance.getValue()) continue;
                Vector4d projected = Projection.getVector4D(entity, tickDelta);
                if (Projection.cantSee(projected)) continue;
                Vector4d box = toFixed(projected);

                ItemStack stack = item.getStack();
                ContainerComponent container = stack.get(DataComponentTypes.CONTAINER);
                List<ItemStack> contents = container != null ? container.stream().toList() : List.of();
                if (!contents.isEmpty() && stack.getItem() instanceof BlockItem) {
                    drawShulkerBox(context, stack, contents, box);
                } else {
                    String text = stack.getName().getString() + (stack.getCount() > 1 ? " x" + stack.getCount() : "");
                    drawLabel(text, centerX(box), (float) box.y - 1f, WHITE);
                }
            }
        }
    }

    private void drawBox(Vector4d v, int colour) {
        float alpha = boxAlpha.getValue();
        int c = withAlpha(colour, alpha);
        int shadow = withAlpha(0xFF000000, 0.6f * alpha);
        float x0 = (float) v.x, y0 = (float) v.y, x1 = (float) v.z, y1 = (float) v.w;
        float t = 0.5f;
        boolean outline = flatBoxOutline.isValue();

        if (boxType.isSelected("Full")) {
            if (outline) {
                frame(x0 + t, y0 + t, x1 - t, y1 - t, t * 3f, shadow);
            }
            frame(x0, y0, x1, y1, t, c);
            return;
        }

        float lenX = (x1 - x0) / 3f, lenY = Math.min((y1 - y0) / 4f, lenX * 1.5f);
        if (outline) corners(x0, y0, x1, y1, lenX, lenY, t, t, shadow);
        corners(x0, y0, x1, y1, lenX, lenY, t, 0f, c);
    }

    private static void frame(float x0, float y0, float x1, float y1, float t, int c) {
        Render2D.rect(x0 - t, y0 - t, x1 - x0 + t * 2f, t, c);
        Render2D.rect(x0 - t, y1, x1 - x0 + t * 2f, t, c);
        Render2D.rect(x0 - t, y0, t, y1 - y0, c);
        Render2D.rect(x1, y0, t, y1 - y0, c);
    }

    private static void corners(float x0, float y0, float x1, float y1, float lenX, float lenY, float t, float grow, int c) {
        float w = t + grow * 2f;
        Render2D.rect(x0 - t - grow, y0 - t - grow, lenX + grow * 2f, w, c);
        Render2D.rect(x0 - t - grow, y0 - t - grow, w, lenY + grow * 2f, c);
        Render2D.rect(x1 - lenX + t - grow, y0 - t - grow, lenX + grow * 2f, w, c);
        Render2D.rect(x1 - grow, y0 - t - grow, w, lenY + grow * 2f, c);
        Render2D.rect(x0 - t - grow, y1 - grow, lenX + grow * 2f, w, c);
        Render2D.rect(x0 - t - grow, y1 - lenY + t - grow, w, lenY + grow * 2f, c);
        Render2D.rect(x1 - lenX + t - grow, y1 - grow, lenX + grow * 2f, w, c);
        Render2D.rect(x1 - grow, y1 - lenY + t - grow, w, lenY + grow * 2f, c);
    }

    private void drawHealth(PlayerEntity player, Vector4d v) {
        float health = player.getHealth() + player.getAbsorptionAmount();
        float max = Math.max(1f, player.getMaxHealth() + player.getAbsorptionAmount());
        float fraction = MathHelper.clamp(health / max, 0f, 1f);
        float x = (float) v.x - 3.5f;
        float y0 = (float) v.y, y1 = (float) v.w;
        float h = y1 - y0;
        Render2D.rect(x - 0.5f, y0 - 0.5f, 2f, h + 1f, 0xB0000000);
        int colour = java.awt.Color.HSBtoRGB(fraction * 0.33f, 0.85f, 0.95f) | 0xFF000000;
        Render2D.rect(x, y1 - h * fraction, 1f, h * fraction, colour);
    }

    private boolean showsTag() {
        return playerSetting.isSelected("NameTags") || playerSetting.isSelected("Tag Health")
                || playerSetting.isSelected("Ping") || playerSetting.isSelected("Distance");
    }

    private float tagScale() {
        return Math.round(tagScale.getValue() * 20f) / 20f;
    }

    private void refresh(Tag tag, PlayerEntity player) {
        tag.friend = FriendUtils.isFriend(player);
        if (playerSetting.isSelected("NameTags")) {
            String raw = player.getDisplayName().getString();
            if (!raw.equals(tag.raw)) {
                tag.raw = raw;
                RwPrefix.ParsedName parsed = RwPrefix.parseDisplayName(raw);
                tag.prefix = parsed.prefix.isEmpty() ? "" : parsed.prefix + " ";
                tag.name = parsed.name;
                tag.clan = parsed.clan.isEmpty() ? "" : " " + parsed.clan;
                tag.dirty = true;
            }
            ItemStack offHand = player.getStackInHand(Hand.OFF_HAND);
            String sphere = offHand.isOf(Items.PLAYER_HEAD) || offHand.isOf(Items.TOTEM_OF_UNDYING) ? getSphere(offHand) : "";
            if (!sphere.equals(tag.sphere)) {
                tag.sphere = sphere;
                tag.dirty = true;
            }
        }
        if (playerSetting.isSelected("Ping")) {
            ClientPlayNetworkHandler handler = mc.getNetworkHandler();
            PlayerListEntry entry = handler != null ? handler.getPlayerListEntry(player.getUuid()) : null;
            int ping = entry != null ? entry.getLatency() : -1;
            if (ping != tag.ping) {
                tag.ping = ping;
                tag.pingText = ping >= 0 ? ping + "ms" : "";
                tag.dirty = true;
            }
        }
    }

    private float drawTag(Tag tag, PlayerEntity player, float centerX, float bottom, double distance, float dt) {
        boolean showName = playerSetting.isSelected("NameTags");
        boolean showHealth = playerSetting.isSelected("Tag Health");
        boolean showPing = playerSetting.isSelected("Ping") && tag.ping >= 0;
        boolean showDist = playerSetting.isSelected("Distance");

        float hp = Math.max(0f, player.getHealth());
        float max = Math.max(1f, player.getMaxHealth());
        float abs = Network.isFunTime() ? 0f : Math.max(0f, player.getAbsorptionAmount());
        if (tag.dirty) measure(tag);
        if (showHealth) {
            int hpKey = Math.round(hp * 2f);
            if (hpKey != tag.hpKey) {
                tag.hpKey = hpKey;
                tag.hpText = half(hpKey);
                tag.wHp = tagWidth(tag.hpText, TAG_SMALL);
            }
            int absKey = Math.round(abs * 2f);
            if (absKey != tag.absKey) {
                tag.absKey = absKey;
                tag.absText = absKey > 0 ? " +" + half(absKey) : "";
                tag.wAbs = tagWidth(tag.absText, TAG_SMALL);
            }
        }
        if (showDist) {
            int distKey = distance < 9.95 ? (int) Math.round(distance * 10.0) : 1000 + (int) Math.round(distance);
            if (distKey != tag.distKey) {
                tag.distKey = distKey;
                tag.distText = distKey < 1000 ? distKey / 10 + "." + distKey % 10 + "m" : (distKey - 1000) + "m";
                tag.wDist = tagWidth(tag.distText, TAG_SMALL);
            }
        }

        float k = tagScale();
        float wName = showName ? (tag.wPrefix + tag.wName + tag.wClan + tag.wSphere) * k : 0f;
        float wHealth = showHealth ? (tag.wHp + tag.wAbs) * k : 0f;
        float wPing = showPing ? tag.wPing * k : 0f;
        float wDist = showDist ? tag.wDist * k : 0f;
        int parts = (wName > 0f ? 1 : 0) + (wHealth > 0f ? 1 : 0) + (wPing > 0f ? 1 : 0) + (wDist > 0f ? 1 : 0);
        if (parts == 0) return bottom;

        float gap = TAG_GAP * k;
        float content = wName + wHealth + wPing + wDist + gap * (parts - 1);
        float pad = TAG_PAD * k;
        float w = content + pad * 2f;
        if (showHealth) w = Math.max(w, TAG_MIN_WIDTH * k);
        w = snap(w);
        float h = snap((TAG_PAD_Y * 2f + TAG_ROW + (showHealth ? TAG_BAR + 1f : 0f)) * k);
        float x = snap(centerX - w / 2f);
        float y = snap(bottom - h);
        drawTagPanel(x, y, w, h, k, tag.friend);

        ColorTheme th = ColorTheme.getActive();
        int dim = ColorTheme.argb(th.secondaryText, 1f);
        float base = y + (TAG_PAD_Y + TAG_BASELINE) * k;
        float tx = x + (w - content) / 2f;
        float big = TAG_NAME * k, small = TAG_SMALL * k;
        if (wName > 0f) {
            int nameColour = tag.friend ? friendColor.getColorNoAlpha() : ColorTheme.argb(th.primaryText, 1f);
            tx = tagText(tag.prefix, tx, base, big, tag.wPrefix * k, dim);
            tx = tagText(tag.name, tx, base, big, tag.wName * k, nameColour);
            tx = tagText(tag.clan, tx, base, big, tag.wClan * k, dim);
            tx = tagText(tag.sphere, tx, base, big, tag.wSphere * k, dim) + gap;
        }
        if (wHealth > 0f) {
            tx = tagText(tag.hpText, tx, base, small, tag.wHp * k, ramp(hp / max));
            tx = tagText(tag.absText, tx, base, small, tag.wAbs * k, GOLD) + gap;
        }
        if (wPing > 0f) {
            tx = tagText(tag.pingText, tx, base, small, wPing, ramp(1f - (tag.ping - 50) / 250f)) + gap;
        }
        if (wDist > 0f) tagText(tag.distText, tx, base, small, wDist, dim);

        if (showHealth) {
            float by = snap(y + (TAG_PAD_Y + TAG_ROW + 0.5f) * k);
            drawTagHealth(tag, x + pad, by, w - pad * 2f, TAG_BAR * k, hp, abs, max, dt);
        }
        return y;
    }

    private void drawTagPanel(float x, float y, float w, float h, float k, boolean friend) {
        ColorTheme th = ColorTheme.getActive();
        float op = tagOpacity.getValue();
        float r = Math.min(TAG_RADIUS * k, h / 2f);
        colours[0] = colours[1] = ColorTheme.argb(th.cardGlass, op);
        colours[2] = colours[3] = ColorTheme.argb(th.shellGlass, op);
        Render2D.gradientRect(x, y, w, h, colours, r);

        int friendRgb = friendColor.getColorNoAlpha();
        Render2D.outline(x, y, w, h, 0.5f, friend ? withAlpha(friendRgb, 0.85f) : ColorTheme.argb(th.border, 0.9f), r);
        float line = Math.max(0.5f, snap(k));
        if (friend) {
            Render2D.rect(x + r, y, w - r * 2f, line, withAlpha(friendRgb, 0.95f), 0f);
        } else {
            colours[0] = colours[3] = ColorTheme.argb(th.accent, 0.95f);
            colours[1] = colours[2] = ColorTheme.argb(th.secondaryAccent, 0.95f);
            Render2D.gradientRect(x + r, y, w - r * 2f, line, colours, 0f);
        }
    }

    private void drawTagHealth(Tag tag, float x, float y, float w, float h, float hp, float abs, float max, float dt) {
        float total = Math.max(max, hp + abs);
        float hpFrac = MathHelper.clamp(hp / total, 0f, 1f);
        float absFrac = MathHelper.clamp(abs / total, 0f, 1f);
        if (tag.health < 0f) {
            tag.health = tag.trail = hpFrac;
            tag.absorption = absFrac;
        }
        tag.health = approach(tag.health, hpFrac, dt, 14f);
        if (hpFrac > tag.trail) tag.trail = hpFrac;
        tag.trail = approach(tag.trail, hpFrac, dt, 3f);
        tag.absorption = approach(tag.absorption, absFrac, dt, 10f);

        float r = h / 2f;
        Render2D.rect(x, y, w, h, 0x1AFFFFFF, r);
        if (tag.trail > tag.health + 0.004f) {
            float tw = w * tag.trail;
            Render2D.rect(x, y, tw, h, 0x4DFFFFFF, Math.min(r, tw / 2f));
        }
        float hw = w * tag.health;
        float aw = w * Math.min(tag.absorption, 1f - tag.health);
        boolean hasHp = hw > 0.25f, hasAbs = aw > 0.25f;
        if (hasHp) {
            float hr = Math.min(r, hw / 2f), end = hasAbs ? 0f : hr;
            Render2D.rect(x, y, hw, h, ramp(hp / max), hr, end, end, hr);
        }
        if (hasAbs) {
            float ar = Math.min(r, aw / 2f), start = hasHp ? 0f : ar;
            Render2D.rect(x + hw, y, aw, h, GOLD, start, ar, ar, start);
        }
    }

    private static void measure(Tag tag) {
        tag.wPrefix = tagWidth(tag.prefix, TAG_NAME);
        tag.wName = tagWidth(tag.name, TAG_NAME);
        tag.wClan = tagWidth(tag.clan, TAG_NAME);
        tag.wSphere = tagWidth(tag.sphere, TAG_NAME);
        tag.wPing = tagWidth(tag.pingText, TAG_SMALL);
        tag.dirty = tag.wName == 0f && !tag.name.isEmpty();
    }

    private static float tagText(String s, float x, float baseline, float size, float w, int colour) {
        if (!s.isEmpty()) Fonts.BOLD.draw(s, x, baseline - ASCENT * size, size, colour);
        return x + w;
    }

    private static float tagWidth(String s, float size) {
        return s.isEmpty() ? 0f : Fonts.BOLD.getWidth(s, size);
    }

    private static String half(int halves) {
        return (halves & 1) == 0 ? Integer.toString(halves >> 1) : (halves >> 1) + ".5";
    }

    private static float approach(float current, float target, float dt, float speed) {
        return current + (target - current) * (float) (1.0 - Math.exp(-dt * speed));
    }

    private static float snap(float v) {
        float g = Render2D.getFixedGuiScale();
        return Math.round(v * g) / g;
    }

    private static int ramp(float t) {
        float f = MathHelper.clamp(t, 0f, 1f);
        return f < 0.5f ? lerpRgb(RED, YELLOW, f * 2f) : lerpRgb(YELLOW, GREEN, (f - 0.5f) * 2f);
    }

    private static int lerpRgb(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static float width(String s) {
        return s.isEmpty() ? 0f : Fonts.TEST.getWidth(s, TEXT_SIZE);
    }

    private void drawArmor(DrawContext context, PlayerEntity player, float centerX, float bottom) {
        int n = 0;
        boolean bars = false;
        for (EquipmentSlot slot : GEAR_SLOTS) {
            ItemStack stack = player.getEquippedStack(slot);
            if (stack.isEmpty()) continue;
            gear[n++] = stack;
            bars |= stack.isDamageable();
        }
        if (n == 0) return;
        float k = tagScale();
        float size = snap(GEAR * k), gap = GEAR_GAP * k;
        float barH = Math.max(0.5f, snap(k)), barGap = Math.max(0.5f, snap(0.5f * k));
        float total = n * size + (n - 1) * gap;
        float x = centerX - total / 2f;
        float y = snap(bottom - size - (bars ? barH + barGap : 0f));
        for (int i = 0; i < n; i++) {
            ItemStack stack = gear[i];
            gear[i] = null;
            float ix = snap(x + i * (size + gap));
            drawGearItem(context, player, stack, ix, y, size, i);
            if (stack.isDamageable()) drawDurability(stack, ix + snap(0.5f * k), y + size + barGap, size - snap(0.5f * k) * 2f, barH);
        }
    }

    private void drawGearItem(DrawContext context, PlayerEntity player, ItemStack stack, float x, float y, float size, int seed) {
        float toGui = Render2D.getFixedGuiScale() / (float) mc.getWindow().getScaleFactor();
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x * toGui, y * toGui);
        float s = size / 16f * toGui;
        matrices.scale(s, s);
        context.drawItem(player, stack, 0, 0, player.getId() * 31 + seed);
        if (stack.getCount() > 1) {
            String count = countText(stack.getCount());
            context.drawText(mc.textRenderer, count, 17 - mc.textRenderer.getWidth(count), 9, WHITE, true);
        }
        matrices.popMatrix();
    }

    private static void drawDurability(ItemStack stack, float x, float y, float w, float h) {
        int max = stack.getMaxDamage();
        float f = max <= 0 ? 1f : MathHelper.clamp((max - stack.getDamage()) / (float) max, 0f, 1f);
        float fw = snap(w * f);
        if (fw < w) Render2D.rect(x + fw, y, w - fw, h, 0xA0000000);
        if (fw > 0f) Render2D.rect(x, y, fw, h, ramp(f));
    }

    private static String countText(int count) {
        if (count >= COUNTS.length) return Integer.toString(count);
        String s = COUNTS[count];
        if (s == null) COUNTS[count] = s = Integer.toString(count);
        return s;
    }

    private void drawHands(PlayerEntity player, Vector4d v) {
        float y = (float) v.w + 2f + Fonts.TEST.getHeight(TEXT_SIZE);
        for (ItemStack stack : new ItemStack[]{player.getStackInHand(Hand.MAIN_HAND), player.getStackInHand(Hand.OFF_HAND)}) {
            if (stack.isEmpty()) continue;
            drawLabel(stack.getName().getString(), centerX(v), y, WHITE);
            y += Fonts.TEST.getHeight(TEXT_SIZE) + 3f;
        }
    }

    private void drawShulkerBox(DrawContext context, ItemStack shulker, List<ItemStack> stacks, Vector4d v) {
        float scale = 0.5f;
        float w = 176 * scale, h = 67 * scale;
        int colour = ((BlockItem) shulker.getItem()).getBlock().getDefaultMapColor().color | 0xFF000000;
        float x = centerX(v) - w / 2f;
        float y = (float) v.y - h - 2f;
        Render2D.texture(SHULKER_TEXTURE, x, y, w, h, colour);

        float slot = 18 * scale;
        int col = 0, row = 0;
        for (ItemStack stack : stacks) {
            drawItem(context, stack, x + 7 * scale + col * slot + 0.5f, y + 6 * scale + row * slot + 0.5f, 16 * scale);
            if (++col >= 9) {
                col = 0;
                row++;
            }
        }
    }

    private void drawLabel(String text, float centerX, float bottom, int colour) {
        String clean = RwPrefix.stripFormatting(text);
        float w = width(clean), h = Fonts.TEST.getHeight(TEXT_SIZE);
        float x = centerX - w / 2f, y = bottom - h;
        Render2D.rect(x - 4f, y - 1f, w + 8f, h + 2f, 0x80000000, 2f);
        Fonts.TEST.draw(clean, x, y, TEXT_SIZE, colour);
    }

    private void drawItem(DrawContext context, ItemStack stack, float x, float y, float size) {
        float toGui = Render2D.getFixedGuiScale() / (float) mc.getWindow().getScaleFactor();
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x * toGui, y * toGui);
        float s = size / 16f * toGui;
        matrices.scale(s, s);
        context.drawItem(stack, 0, 0);
        context.drawStackOverlay(mc.textRenderer, stack, 0, 0);
        matrices.popMatrix();
    }

    public boolean replacesNametags() {
        return isState() && entityType.isSelected("Player") && playerSetting.isSelected("NameTags");
    }

    private Vector4d toFixed(Vector4d gui) {
        double k = mc.getWindow().getScaleFactor() / Render2D.getFixedGuiScale();
        return new Vector4d(gui.x * k, gui.y * k, gui.z * k, gui.w * k);
    }

    private static float centerX(Vector4d v) {
        return (float) (v.x + (v.z - v.x) / 2.0);
    }

    private int colourFor(PlayerEntity player) {
        return (FriendUtils.isFriend(player) ? friendColor.getColorNoAlpha() : boxColor.getColorNoAlpha()) | 0xFF000000;
    }

    private static int withAlpha(int colour, float alpha) {
        int a = MathHelper.clamp(Math.round(alpha * 255f), 0, 255);
        return (colour & 0x00FFFFFF) | (a << 24);
    }

    private String getSphere(ItemStack stack) {
        var component = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (Network.isFunTime() && component != null) {
            NbtCompound compound = component.copyNbt();
            int level = compound.getInt("tslevel").orElse(0);
            if (level != 0) {
                String donItem = compound.getString("don-item").orElse("");
                return " [" + donItem.replace("sphere-", "").toUpperCase() + "]";
            }
        }
        return "";
    }

    private static final class Tag {
        int seen;
        boolean friend;
        boolean dirty = true;
        String raw;
        String prefix = "", name = "", clan = "", sphere = "";
        String pingText = "", hpText = "", absText = "", distText = "";
        int ping = -1, hpKey = -1, absKey = -1, distKey = -1;
        float wPrefix, wName, wClan, wSphere, wPing, wHp, wAbs, wDist;
        float health = -1f, trail, absorption;
    }
}
