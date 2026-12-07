package amberware.modules.impl.render.projectiletrails;

import net.minecraft.entity.projectile.AbstractWindChargeEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.thrown.EggEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.entity.projectile.thrown.ExperienceBottleEntity;
import net.minecraft.entity.projectile.thrown.PotionEntity;
import net.minecraft.entity.projectile.thrown.SnowballEntity;

public enum ProjectileKind {
    ARROW("Arrows", 0xFFFF5A5A),
    TRIDENT("Tridents", 0xFF3FE0FF),
    PEARL("Pearls", 0xFF2FD3A8),
    THROWABLE("Snowballs & eggs", 0xFFF2F2FF),
    POTION("Potions", 0xFFFF6BE8),
    WIND_CHARGE("Wind charges", 0xFFB7F7FF),
    FIREWORK("Fireworks", 0xFFFFC34A),
    OTHER("Other", 0xFFFF8C3A);

    public final String label;
    public final int defaultColor;

    ProjectileKind(String label, int defaultColor) {
        this.label = label;
        this.defaultColor = defaultColor;
    }

    public static String[] labels() {
        ProjectileKind[] values = values();
        String[] out = new String[values.length];
        for (int i = 0; i < values.length; i++) out[i] = values[i].label;
        return out;
    }

    public static ProjectileKind of(ProjectileEntity entity) {
        if (entity instanceof FishingBobberEntity) return null;
        if (entity instanceof TridentEntity) return TRIDENT;
        if (entity instanceof PersistentProjectileEntity) return ARROW;
        if (entity instanceof EnderPearlEntity) return PEARL;
        if (entity instanceof SnowballEntity || entity instanceof EggEntity) return THROWABLE;
        if (entity instanceof PotionEntity || entity instanceof ExperienceBottleEntity) return POTION;
        if (entity instanceof AbstractWindChargeEntity) return WIND_CHARGE;
        if (entity instanceof FireworkRocketEntity) return FIREWORK;
        return OTHER;
    }
}
