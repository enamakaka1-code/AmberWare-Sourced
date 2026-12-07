package amberware.modules.module;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import amberware.modules.impl.combat.*;
import amberware.modules.impl.combat.AutoTotem;
import amberware.modules.impl.combat.backtrack.Backtrack;
import amberware.modules.impl.combat.criticals.Criticals;
import amberware.modules.impl.combat.pvpbot.MaceBot;
import amberware.modules.impl.combat.pvpbot.PvPBot;
import amberware.modules.impl.combat.velocity.Velocity;
import amberware.modules.impl.hvh.*;
import amberware.modules.impl.movement.fly.Fly;
import amberware.modules.impl.movement.highjump.HighJump;
import amberware.modules.impl.movement.inventorymove.InventoryMove;
import amberware.modules.impl.movement.longjump.LongJump;
import amberware.modules.impl.movement.noslow.NoSlow;
import amberware.modules.impl.movement.noweb.NoWeb;
import amberware.modules.impl.movement.safewalk.SafeWalk;
import amberware.modules.impl.movement.speed.Speed;
import amberware.modules.impl.movement.spider.Spider;
import amberware.modules.impl.movement.step.Step;
import amberware.modules.impl.misc.*;
import amberware.modules.impl.movement.*;
import amberware.modules.impl.player.*;
import amberware.modules.impl.render.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ModuleRepository {
    List<ModuleStructure> moduleStructures = new ArrayList<>();
    List<ModuleStructure> hiddenModules = new ArrayList<>();
    Set<Class<? extends ModuleStructure>> registeredClasses = new HashSet<>();

    public void setup() {
        builder()
                .add(new AdminEvent())
                .add(new AimAssist())
                .add(new Ambience())
                .add(new Aura())
                .add(new AutoAnchor())
                .add(new AutoCrystal())
                .add(new AutoTotem())
                .add(new AutoTrap())
                .add(new Backtrack())
                .add(new BedESP())
                .add(new BlockESP())
                .add(new BlockOverlay())
                .add(new Breadcrumbs())
                .add(new BreakIndicators())
                .add(new CameraSettings())
                .add(new Capes())
                .add(new Celestial())
                .add(new Chams())
                .add(new ChestESP())
                .add(new ChinaHat())
                .add(new ColorGrade())
                .add(new Companion())
                .add(new Criticals())
                .add(new CrystalAura())
                .add(new CrossHair())
                .add(new CustomCursor())
                .add(new ClickGUI())
                .add(new DamageNumbers())
                .add(new DeathMarker())
                .add(new Diarrhea())
                .add(new DropBeacons())
                .add(new Drugs())
                .add(new Esp())
                .add(new FakeLag())
                .add(new FireFlies())
                .add(new Fly())
                .add(new FogBlur())
                .add(new Footsteps())
                .add(new FreeCam())
                .add(new FreeLook())
                .add(new FullBright())
                .add(new GlassBlock())
                .add(new GlassHands())
                .add(new GlowCubes())
                .add(new Halo())
                .add(new HealthAlert())
                .add(new HighJump())
                .add(new Hitbox())
                .add(new HitEffect())
                .add(new HitMarker())
                .add(new HitSound())
                .add(new HotKeyHealing())
                .add(new HotKeyPearl())
                .add(new Hud())
                .add(new InventoryMove())
                .add(new JumpCircle())
                .add(new JumpCube())
                .add(new JumpReset())
                .add(new KeepSprint())
                .add(new KillEffect())
                .add(new LandingImpact())
                .add(new LongJump())
                .add(new MaceBot())
                .add(new MaceTarget())
                .add(new MotionBlur())
                .add(new MusicGUI())
                .add(new NoPush())
                .add(new NoRender())
                .add(new NoSlow())
                .add(new NoWeb())
                .add(new Offhand())
                .add(new Orbiters())
                .add(new Particles())
                .add(new Projectiles())
                .add(new PvPBot())
                .add(new ProjectileTrails())
                .add(new Radar())
                .add(new Rain())
                .add(new Reach())
                .add(new RealisticSkies())
                .add(new RealisticWater())
                .add(new Reflections())
                .add(new ReZero())
                .add(new SafeWalk())
                .add(new Scaffold())
                .add(new ScanWorld())
                .add(new ShaderEsp())
                .add(new ShaderSky())
                .add(new SoulAura())
                .add(new Speed())
                .add(new SpeedLines())
                .add(new Spider())
                .add(new Sprint())
                .add(new Step())
                .add(new Strafe())
                .add(new StunSlam())
                .add(new SuperKnockback())
                .add(new Surround())
                .add(new SusChunks())
                .add(new SwingAnimation())
                .add(new TargetEsp())
                .add(new TargetHUD())
                .add(new TargetStrafe())
                .add(new TickBase())
                .add(new Tooltips())
                .add(new TotemGhost())
                .add(new Tracers())
                .add(new Trails())
                .add(new Trajectories())
                .add(new TriggerBot())
                .add(new Velocity())
                .add(new ViewModel())
                .add(new Wings())
                .add(new WorldGrid())
                .add(new WorldLyrics())
                .add(new WorldParticles())
                .add(new WTap())
                .add(new XRay())
                .add(new AirJump())
                .add(new AntiAnvil())
                .add(new AntiBed())
                .add(new AntiFireball())
                .add(new ArrowDodge())
                .add(new AutoDoubleHand())
                .add(new AutoWeapon())
                .add(new BlockIn())
                .add(new DelayRemover())
                .add(new FastSwim())
                .add(new Glide())
                .add(new HitSelect())
                .add(new HoverTotem())
                .add(new InstantStop())
                .add(new NoJumpDelay())
                .add(new Omnisprint())
                .add(new SelfWeb())
                .add(new ShieldBreaker())
                .add(new Slippy())
                .add(new SwordGap())
                .add(new TickShift())
                .add(new AntiRegear())
                .add(new AntiTrap())
                .add(new AnvilAura())
                .add(new ArrowDMG())
                .add(new AutoBedCraft())
                .add(new AutoHitCrystal())
                .add(new AutoInventoryTotem())
                .add(new AutoMLG())
                .add(new AutoRegear())
                .add(new AutoWasp())
                .add(new Blocker())
                .add(new BoatPhase())
                .add(new BurrowBreaker())
                .add(new CartAura())
                .add(new ChestSwap())
                .add(new ChorusControl())
                .add(new CivBreaker())
                .add(new ClickTP())
                .add(new Confuse())
                .add(new CrystalOptimizer())
                .add(new DamageFly())
                .add(new DoubleMine())
                .add(new ElytraBoost())
                .add(new ElytraBounce())
                .add(new ElytraRecast())
                .add(new ElytraReplace())
                .add(new Expand())
                .add(new FastBow())
                .add(new Godbridge())
                .add(new HoleTP())
                .add(new InstantRebreak())
                .add(new KeepY())
                .add(new PearlPhase())
                .add(new PhaseWalk())
                .add(new PistonPush())
                .add(new Pitch40())
                .add(new SandPhase())
                .add(new SelfAnvil())
                .add(new Telly())
                .add(new TNTAura())
                .add(new TPAura())
                .add(new TridentBoost());
    }

    public ModuleBuilder builder() {
        return new ModuleBuilder(this);
    }

    void registerModule(ModuleStructure module, boolean hidden) {
        Class<? extends ModuleStructure> clazz = module.getClass();
        if (registeredClasses.contains(clazz)) {
            throw new DuplicateModuleException(clazz.getSimpleName());
        }
        registeredClasses.add(clazz);
        if (hidden) {
            hiddenModules.add(module);
            module.setState(true);
        } else {
            moduleStructures.add(module);
        }
    }

    public List<ModuleStructure> modules() {
        return moduleStructures;
    }

    public List<ModuleStructure> hiddenModules() {
        return hiddenModules;
    }

    public List<ModuleStructure> allModules() {
        List<ModuleStructure> all = new ArrayList<>(moduleStructures);
        all.addAll(hiddenModules);
        return all;
    }
}
