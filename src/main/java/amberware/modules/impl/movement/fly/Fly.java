package amberware.modules.impl.movement.fly;

import amberware.events.api.EventHandler;
import amberware.events.impl.PacketEvent;
import amberware.lb.LbModule;
import amberware.lb.ModeGroup;
import amberware.lb.ToggleGroup;
import amberware.modules.impl.movement.fly.event.FlyStrideEvent;
import amberware.modules.impl.movement.fly.modes.FlyAirWalk;
import amberware.modules.impl.movement.fly.modes.FlyCreative;
import amberware.modules.impl.movement.fly.modes.FlyEnderpearl;
import amberware.modules.impl.movement.fly.modes.FlyExplosion;
import amberware.modules.impl.movement.fly.modes.FlyJetpack;
import amberware.modules.impl.movement.fly.modes.FlySafe;
import amberware.modules.impl.movement.fly.modes.FlyVanilla;
import amberware.modules.impl.movement.fly.modes.fireball.FlyFireball;
import amberware.modules.impl.movement.fly.modes.grim.FlyGrim2373Jan15;
import amberware.modules.impl.movement.fly.modes.grim.FlyGrim2859V;
import amberware.modules.impl.movement.fly.modes.hypixel.FlyHypixel;
import amberware.modules.impl.movement.fly.modes.hypixel.FlyHypixelFlat;
import amberware.modules.impl.movement.fly.modes.polar.FlyHycraftDamage;
import amberware.modules.impl.movement.fly.modes.sentinel.FlySentinel10thMar;
import amberware.modules.impl.movement.fly.modes.sentinel.FlySentinel20thApr;
import amberware.modules.impl.movement.fly.modes.sentinel.FlySentinel26thDec;
import amberware.modules.impl.movement.fly.modes.sentinel.FlySentinel27thJan;
import amberware.modules.impl.movement.fly.modes.spartan.FlySpartan524;
import amberware.modules.impl.movement.fly.modes.specific.FlyNcpClip;
import amberware.modules.impl.movement.fly.modes.verus.FlyVerusB3869Flat;
import amberware.modules.impl.movement.fly.modes.verus.FlyVerusB3896Damage;
import amberware.modules.impl.movement.fly.modes.vulcan.FlyVulcan277;
import amberware.modules.impl.movement.fly.modes.vulcan.FlyVulcan286;
import amberware.modules.impl.movement.fly.modes.vulcan.FlyVulcan286MC18;
import amberware.modules.impl.movement.fly.modes.vulcan.FlyVulcan286Teleport;
import amberware.modules.module.category.ModuleCategory;
import amberware.modules.module.setting.implement.BooleanSetting;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.PlayerAbilitiesS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;

public class Fly extends LbModule {
    private static Fly instance;

    public static Fly getInstance() {
        return instance;
    }

    public final ModeGroup modes = new ModeGroup(this, "Mode", "How Fly moves you.", "Safe");

    public final FlySafe safe = new FlySafe(modes);

    public final FlyVanilla vanilla = new FlyVanilla(modes);
    public final FlyCreative creative = new FlyCreative(modes);
    public final FlyJetpack jetpack = new FlyJetpack(modes);
    public final FlyEnderpearl enderpearl = new FlyEnderpearl(modes);
    public final FlyAirWalk airWalk = new FlyAirWalk(modes);
    public final FlyExplosion explosion = new FlyExplosion(modes);
    public final FlyFireball fireball = new FlyFireball(modes);

    public final FlyVulcan277 vulcan277 = new FlyVulcan277(modes);
    public final FlyVulcan286 vulcan286 = new FlyVulcan286(modes);
    public final FlyVulcan286MC18 vulcan286MC18 = new FlyVulcan286MC18(modes);
    public final FlyVulcan286Teleport vulcan286Teleport = new FlyVulcan286Teleport(modes);
    public final FlyGrim2859V grim2859V = new FlyGrim2859V(modes);
    public final FlyGrim2373Jan15 grim2373Jan15 = new FlyGrim2373Jan15(modes);
    public final FlySpartan524 spartan524 = new FlySpartan524(modes);

    public final FlySentinel20thApr sentinel20thApr = new FlySentinel20thApr(modes);
    public final FlySentinel27thJan sentinel27thJan = new FlySentinel27thJan(modes);
    public final FlySentinel10thMar sentinel10thMar = new FlySentinel10thMar(modes);
    public final FlySentinel26thDec sentinel26thDec = new FlySentinel26thDec(modes);

    public final FlyVerusB3896Damage verusB3896Damage = new FlyVerusB3896Damage(modes);
    public final FlyVerusB3869Flat verusB3869Flat = new FlyVerusB3869Flat(modes);
    public final FlyNcpClip ncpClip = new FlyNcpClip(modes);

    public final FlyHypixel hypixel = new FlyHypixel(modes);
    public final FlyHypixelFlat hypixelFlat = new FlyHypixelFlat(modes);

    public final FlyHycraftDamage hycraftDamage = new FlyHycraftDamage(modes);

    private final Visuals visuals = new Visuals(this);

    private final BooleanSetting disableOnSetback = new BooleanSetting("Disable On Setback",
            "Turns Fly off when the server teleports you back.").setValue(false);

    private volatile boolean wasFlyingAllowed;

    public Fly() {
        super("Fly", "Allows you to fly in survival mode.", ModuleCategory.MOVEMENT);
        settings(disableOnSetback);
        instance = this;
        FlyHotbar.init();
    }

    @Override
    public void onEnabled() {
        wasFlyingAllowed = mc.player.getAbilities().allowFlying;
        if (!modes.is("Safe")) mc.player.getAbilities().allowFlying = false;
    }

    @Override
    public void onDisabled() {
        if (mc.player != null) mc.player.getAbilities().allowFlying = wasFlyingAllowed;
    }

    public void disableFly() {
        if (mc.isOnThread() || Thread.currentThread().isVirtual()) {
            setState(false);
        } else {
            mc.execute(() -> setState(false));
        }
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!running()) return;
        Packet<?> packet = event.getPacket();

        if (disableOnSetback.isValue() && packet instanceof PlayerPositionLookS2CPacket) {
            chat("§cYou have been set back by the server! Fly has been disabled to prevent further setbacks.");
            disableFly();
        }

        if (packet instanceof PlayerAbilitiesS2CPacket abilities) {
            wasFlyingAllowed = abilities.allowFlying();
        }
    }

    public static final class Visuals extends ToggleGroup {
        private final BooleanSetting stride = setting(new BooleanSetting("Stride",
                "Keeps the walking camera bob while you fly.").setValue(true));

        Visuals(LbModule module) {
            super(module, "Visuals", "Visual tweaks while flying.", true);
        }

        @EventHandler
        public void onStride(FlyStrideEvent event) {
            if (stride.isValue()) {
                event.setStrideForce((float) Math.min(0.1, mc.player.getVelocity().horizontalLength()));
            }
        }
    }
}
