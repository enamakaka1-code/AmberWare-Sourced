package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.SliderSettings;
import net.minecraft.client.network.ClientPlayerEntity;

public class Pitch40 extends ModuleStructure {
    private final SliderSettings minHeight = new SliderSettings("Min Height",
            "Y level where it stops diving and starts climbing").range(-64, 400).setValue(200);
    private final SliderSettings maxHeight = new SliderSettings("Max Height",
            "Y level where it stops climbing and starts diving").range(-64, 400).setValue(240);
    private final SliderSettings rotateSpeed = new SliderSettings("Rotate Speed",
            "How many degrees your pitch changes per tick when switching").range(1, 40).setValue(4);

    private boolean climbing;

    public Pitch40() {
        super("Pitch40", "Gains height with an elytra by swinging your pitch between climb and dive", ModuleCategory.HVH);
        setSection("Flight");
        settings(minHeight, maxHeight, rotateSpeed);
    }

    @Override
    public void activate() {
        climbing = false;
    }

    @EventHandler
    public void onTick(TickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || !player.isGliding()) return;

        double y = player.getY();
        float low = Math.min(minHeight.getValue(), maxHeight.getValue());
        float high = Math.max(minHeight.getValue(), maxHeight.getValue());

        if (climbing) {
            boolean stalled = player.getPitch() <= -39f && player.getVelocity().y < 0;
            if (y >= high || stalled) climbing = false;
        } else if (y <= low) {
            climbing = true;
        }

        float target = climbing ? -40f : 40f;
        float current = player.getPitch();
        float step = rotateSpeed.getValue();
        float next = current < target ? Math.min(current + step, target) : Math.max(current - step, target);
        player.setPitch(next);
    }
}
