package amberware.modules.impl.render.rezero;

import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.random.Random;

public class TimedSound extends MovingSoundInstance {
    private static final int FADE_TICKS = 8;

    private final int totalTicks;
    private final int fadeTicks;
    private final float baseVolume;
    private int age;

    public TimedSound(SoundEvent event, float volume, float pitch, float seconds) {
        super(event, SoundCategory.MASTER, Random.create());
        this.baseVolume = volume;
        this.volume = volume;
        this.pitch = pitch;
        this.totalTicks = Math.max(1, Math.round(seconds * 20f));
        this.fadeTicks = Math.min(this.totalTicks, FADE_TICKS);
        this.relative = true;
        this.attenuationType = SoundInstance.AttenuationType.NONE;
        this.repeat = false;
        this.repeatDelay = 0;
        this.x = 0.0;
        this.y = 0.0;
        this.z = 0.0;
    }

    @Override
    public void tick() {
        age++;
        if (age >= totalTicks) {
            volume = 0f;
            setDone();
            return;
        }
        int remaining = totalTicks - age;
        volume = remaining < fadeTicks ? baseVolume * (remaining / (float) fadeTicks) : baseVolume;
    }
}
