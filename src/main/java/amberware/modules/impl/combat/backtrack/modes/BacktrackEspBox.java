package amberware.modules.impl.combat.backtrack.modes;

import amberware.events.api.EventHandler;
import amberware.events.impl.WorldRenderEvent;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.modules.impl.combat.backtrack.Backtrack;
import amberware.modules.module.setting.implement.ColorSetting;
import amberware.util.render.Render3D;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.function.Supplier;

public class BacktrackEspBox extends Mode {
    private final ColorSetting color = setting(new ColorSetting("Esp Color", "Fill color of the box")
            .value(0x57242093));
    private final ColorSetting outlineColor = setting(new ColorSetting("Esp Outline Color", "Outline color of the box")
            .value(0xFF242093));

    private final Supplier<Backtrack.EspData> espData;

    public BacktrackEspBox(ModeGroup group, Supplier<Backtrack.EspData> espData) {
        super(group, "Box");
        this.espData = espData;
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent event) {
        Backtrack.EspData data = espData.get();
        if (data == null) {
            return;
        }

        Entity entity = data.entity();
        EntityDimensions dimensions = entity.getDimensions(entity.getPose());
        double d = dimensions.width() / 2.0;

        Vec3d pos = data.pos();
        Box box = new Box(-d, 0.0, -d, d, dimensions.height(), d).expand(0.05).offset(pos);

        int fill = color.getColor();
        if ((fill >>> 24) != 0) {
            drawFill(box, fill);
        }

        int outline = outlineColor.getColor();
        if ((outline >>> 24) != 0) {
            Render3D.drawBox(box, outline, 1.5f, true, false, false);
        }
    }

    private void drawFill(Box box, int color) {
        double x1 = box.minX, y1 = box.minY, z1 = box.minZ;
        double x2 = box.maxX, y2 = box.maxY, z2 = box.maxZ;
        Render3D.drawQuad(new Vec3d(x1, y1, z1), new Vec3d(x2, y1, z1), new Vec3d(x2, y1, z2), new Vec3d(x1, y1, z2), color, false);
        Render3D.drawQuad(new Vec3d(x1, y1, z1), new Vec3d(x1, y2, z1), new Vec3d(x2, y2, z1), new Vec3d(x2, y1, z1), color, false);
        Render3D.drawQuad(new Vec3d(x2, y1, z1), new Vec3d(x2, y2, z1), new Vec3d(x2, y2, z2), new Vec3d(x2, y1, z2), color, false);
        Render3D.drawQuad(new Vec3d(x1, y1, z2), new Vec3d(x2, y1, z2), new Vec3d(x2, y2, z2), new Vec3d(x1, y2, z2), color, false);
        Render3D.drawQuad(new Vec3d(x1, y1, z1), new Vec3d(x1, y1, z2), new Vec3d(x1, y2, z2), new Vec3d(x1, y2, z1), color, false);
        Render3D.drawQuad(new Vec3d(x1, y2, z1), new Vec3d(x1, y2, z2), new Vec3d(x2, y2, z2), new Vec3d(x2, y2, z1), color, false);
    }
}
