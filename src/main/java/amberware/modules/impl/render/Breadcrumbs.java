package amberware.modules.impl.render;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.events.impl.WorldRenderEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.modules.module.setting.implement.SelectSetting;
import amberware.modules.module.setting.implement.SliderSettings;
import amberware.screens.clickgui.window.ColorTheme;
import amberware.util.render.Render3D;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.registry.RegistryKey;

import java.awt.Color;
import java.util.ArrayDeque;
import java.util.Iterator;

public class Breadcrumbs extends ModuleStructure {
    private static final double TELEPORT_DISTANCE = 8.0;
    private static final double MIN_STEP = 0.2;
    private static final int MAX_POINTS = 20_000;

    private record Point(Vec3d pos, long time, boolean breakBefore) {
    }

    public SliderSettings length = new SliderSettings("Length",
            "How many seconds of walking the trail remembers before it fades away. 600 = ten minutes.")
            .range(5, 600)
            .setValue(60);

    public SelectSetting colorMode = new SelectSetting("Colour",
            "Theme = your ClickGUI theme colour. Custom = the colour below. "
                    + "Rainbow = the colour shifts along the trail.")
            .value("Theme", "Custom", "Rainbow")
            .selected("Theme");

    public ColorSetting customColor = new ColorSetting("Custom colour", "Colour used when Colour is set to Custom.")
            .value(0xFFB389FF)
            .visible(() -> colorMode.isSelected("Custom"));

    public SliderSettings width = new SliderSettings("Width", "Thickness of the trail line.")
            .range(1.0f, 6.0f)
            .setValue(2.5f);

    public SliderSettings height = new SliderSettings("Height",
            "How high above the ground the trail floats. 0.05 = on the floor, 1 = about waist height.")
            .range(0.0f, 1.8f)
            .setValue(0.08f);

    public BooleanSetting fade = new BooleanSetting("Fade with age",
            "Older parts of the trail get fainter, so you can tell which way you went.")
            .setValue(true);

    public BooleanSetting glow = new BooleanSetting("Glow",
            "Draws a soft wide line under the trail so it stands out in dark caves.")
            .setValue(true);

    private final ArrayDeque<Point> points = new ArrayDeque<>();
    private RegistryKey<World> dimension;
    private boolean wasAlive = true;

    public Breadcrumbs() {
        super("Breadcrumbs", "Leaves a fading trail along the path you walked", ModuleCategory.RENDER);
        settings(length, colorMode, customColor, width, height, fade, glow);
    }

    @Override
    public void activate() {
        points.clear();
        dimension = null;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) {
            points.clear();
            return;
        }

        RegistryKey<World> current = mc.world.getRegistryKey();
        if (!current.equals(dimension)) {
            points.clear();
            dimension = current;
        }

        boolean alive = mc.player.isAlive();
        boolean respawned = alive && !wasAlive;
        wasAlive = alive;
        if (!alive) return;

        long now = System.currentTimeMillis();
        long maxAge = (long) (length.getValue() * 1000L);
        while (!points.isEmpty() && now - points.peekFirst().time() > maxAge) points.pollFirst();
        while (points.size() > MAX_POINTS) points.pollFirst();

        Vec3d pos = mc.player.getEntityPos();
        Point last = points.peekLast();
        if (last == null) {
            points.addLast(new Point(pos, now, true));
            return;
        }
        double moved = last.pos().distanceTo(pos);
        if (moved < MIN_STEP && !respawned) return;
        points.addLast(new Point(pos, now, respawned || moved > TELEPORT_DISTANCE));
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent event) {
        if (mc.player == null || points.size() < 1) return;

        long now = System.currentTimeMillis();
        float maxAge = length.getValue() * 1000f;
        double lift = height.getValue();
        float lineWidth = width.getValue();
        boolean faded = fade.isValue();
        boolean withGlow = glow.isValue();

        Vec3d head = mc.player.getLerpedPos(event.getPartialTicks());

        Point previous = null;
        int index = 0;
        int count = points.size();
        Iterator<Point> it = points.iterator();
        while (it.hasNext()) {
            Point point = it.next();
            if (previous != null && !point.breakBefore()) {
                segment(previous.pos(), point.pos(), previous.time(), point.time(), index - 1, index, count, now,
                        maxAge, lift, lineWidth, faded, withGlow);
            }
            previous = point;
            index++;
        }
        if (previous != null && previous.pos().distanceTo(head) < TELEPORT_DISTANCE) {
            segment(previous.pos(), head, previous.time(), now, count - 1, count, count, now, maxAge, lift, lineWidth,
                    faded, withGlow);
        }
    }

    private void segment(Vec3d a, Vec3d b, long timeA, long timeB, int indexA, int indexB, int count, long now,
                         float maxAge, double lift, float lineWidth, boolean faded, boolean withGlow) {
        float alphaA = faded ? alphaFor(now - timeA, maxAge) : 0.9f;
        float alphaB = faded ? alphaFor(now - timeB, maxAge) : 0.9f;
        if (alphaA <= 0.01f && alphaB <= 0.01f) return;

        Vec3d from = a.add(0, lift, 0);
        Vec3d to = b.add(0, lift, 0);
        int colourA = colourAt(indexA, count, timeA);
        int colourB = colourAt(indexB, count, timeB);

        if (withGlow) {
            Render3D.drawLine(null, from, to, withAlpha(colourA, alphaA * 0.22f), withAlpha(colourB, alphaB * 0.22f),
                    lineWidth * 3.2f, true);
        }
        Render3D.drawLine(null, from, to, withAlpha(colourA, alphaA), withAlpha(colourB, alphaB), lineWidth, true);
    }

    private static float alphaFor(long age, float maxAge) {
        float t = MathHelper.clamp(age / maxAge, 0f, 1f);
        float out = t < 0.5f ? 1f : 1f - smoothstep((t - 0.5f) / 0.5f);
        return 0.9f * out;
    }

    private int colourAt(int index, int count, long time) {
        return switch (colorMode.getSelected()) {
            case "Custom" -> customColor.getColor() | 0xFF000000;
            case "Rainbow" -> Color.HSBtoRGB(((time / 40L) % 360L) / 360f, 0.6f, 1f) | 0xFF000000;
            default -> ColorTheme.getActive().accent.getRGB() | 0xFF000000;
        };
    }

    private static float smoothstep(float t) {
        float c = MathHelper.clamp(t, 0f, 1f);
        return c * c * (3f - 2f * c);
    }

    private static int withAlpha(int colour, float alpha) {
        int a = MathHelper.clamp(Math.round(alpha * 255f), 0, 255);
        return (colour & 0x00FFFFFF) | (a << 24);
    }
}
