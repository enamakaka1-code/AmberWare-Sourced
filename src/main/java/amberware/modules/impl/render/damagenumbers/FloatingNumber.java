package amberware.modules.impl.render.damagenumbers;

import net.minecraft.util.math.Vec3d;

import java.util.concurrent.ThreadLocalRandom;

public final class FloatingNumber {
    public final int entityId;
    public final boolean heal;
    public final Vec3d origin;
    public final float dirX, dirZ;
    public long start = System.currentTimeMillis();
    public long bumped = start;
    public float amount;
    public int combo = 1;
    public boolean crit;
    public boolean byYou;

    public FloatingNumber(int entityId, Vec3d origin, float amount, boolean heal, boolean crit, boolean byYou) {
        this.entityId = entityId;
        this.origin = origin;
        this.amount = amount;
        this.heal = heal;
        this.crit = crit;
        this.byYou = byYou;
        double a = ThreadLocalRandom.current().nextDouble() * Math.PI * 2;
        this.dirX = (float) Math.cos(a);
        this.dirZ = (float) Math.sin(a);
    }

    public void merge(float more, boolean crit) {
        amount += more;
        combo++;
        this.crit |= crit;
        bumped = System.currentTimeMillis();
        start = Math.max(start, bumped - 250L);
    }
}
