package amberware.modules.impl.hvh;

import amberware.events.api.EventHandler;
import amberware.events.impl.AttackEvent;
import amberware.events.impl.PacketEvent;
import amberware.events.impl.TickEvent;
import amberware.modules.module.ModuleStructure;
import amberware.modules.module.category.ModuleCategory;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;

public class CrystalOptimizer extends ModuleStructure {
    private EndCrystalEntity pending;

    public CrystalOptimizer() {
        super("CrystalOptimizer", "Removes crystals you hit right away so you can place again faster", ModuleCategory.HVH);
        setSection("Crystal");
    }

    @Override
    public void activate() {
        pending = null;
    }

    @Override
    public void deactivate() {
        pending = null;
    }

    @EventHandler
    public void onAttack(AttackEvent event) {
        if (mc.world == null) return;
        pending = event.getTarget() instanceof EndCrystalEntity crystal && crystal.isAlive() ? crystal : null;
    }

    @EventHandler
    public void onPacket(PacketEvent event) {
        if (!event.isSend() || pending == null || event.isCancelled()) return;
        if (!(event.getPacket() instanceof PlayerInteractEntityC2SPacket)) return;
        EndCrystalEntity crystal = pending;
        pending = null;
        if (mc.world != null && !crystal.isRemoved()) mc.world.removeEntity(crystal.getId(), Entity.RemovalReason.KILLED);
    }

    @EventHandler
    public void onTick(TickEvent event) {
        pending = null;
    }
}
