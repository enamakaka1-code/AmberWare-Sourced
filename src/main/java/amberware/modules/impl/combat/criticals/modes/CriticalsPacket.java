package amberware.modules.impl.combat.criticals.modes;

import amberware.events.api.EventHandler;
import amberware.lb.LbNet;
import amberware.lb.LbRotations;
import amberware.lb.Mode;
import amberware.lb.ModeGroup;
import amberware.lb.event.LbAttackEntityEvent;
import amberware.modules.impl.combat.criticals.Criticals;
import amberware.modules.module.setting.implement.SelectSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;

public class CriticalsPacket extends Mode {
    private final Criticals criticals;

    private final SelectSetting mode = setting(new SelectSetting("Packet Mode", "Which pattern of fake hop packets to send")
            .value("Vanilla", "NoCheatPlus", "Falling", "Low", "Down", "Grim", "BlocksMC").selected("NoCheatPlus"));
    private final SelectSetting packetType = setting(new SelectSetting("Packet Type", "Which kind of movement packet carries the fake hop")
            .value("OnGroundOnly", "PositionAndOnGround", "LookAndOnGround", "Full").selected("Full"));

    public CriticalsPacket(Criticals module, ModeGroup group) {
        super(group, "Packet");
        this.criticals = module;
    }

    @EventHandler
    public void onAttack(LbAttackEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity)) {
            return;
        }

        boolean ignoreSprinting = criticals.whenSprinting.shouldAttemptCritWhileSprinting();

        if (!criticals.canDoCriticalHit(true, ignoreSprinting)) {
            return;
        }

        switch (mode.getSelected()) {
            case "Vanilla" -> {
                p(0.2);
                p(0.01);
                criticals.visuals.showCriticals(event.getEntity());
            }
            case "NoCheatPlus" -> {
                p(0.11);
                p(0.1100013579);
                p(0.0000013579);
                criticals.visuals.showCriticals(event.getEntity());
            }
            case "Falling" -> {
                p(0.0625);
                p(0.0625013579);
                p(0.0000013579);
                criticals.visuals.showCriticals(event.getEntity());
            }
            case "Low" -> {
                p(1e-9);
                p(0.0);
                criticals.visuals.showCriticals(event.getEntity());
            }
            case "Down" -> {
                p(-1e-9);
                criticals.visuals.showCriticals(event.getEntity());
            }
            case "Grim" -> {
                if (!mc.player.isOnGround()) {
                    p(-0.000001);

                    criticals.visuals.showCriticals(event.getEntity());
                }
            }
            case "BlocksMC" -> {
                if (mc.player.age % 4 == 0) {
                    p(0.0011, true);
                    p(0.0);
                    criticals.visuals.showCriticals(event.getEntity());
                }
            }
            default -> {
            }
        }
    }

    private void p(double mod) {
        p(mod, false);
    }

    private void p(double mod, boolean onGround) {
        ClientPlayerEntity player = mc.player;
        LbNet.send(type().generate(player.getX(), player.getY() + mod, player.getZ(),
                LbRotations.serverYaw(), LbRotations.serverPitch(), onGround));
    }

    private LbNet.MovePacketType type() {
        return switch (packetType.getSelected()) {
            case "OnGroundOnly" -> LbNet.MovePacketType.ON_GROUND_ONLY;
            case "PositionAndOnGround" -> LbNet.MovePacketType.POSITION_AND_ON_GROUND;
            case "LookAndOnGround" -> LbNet.MovePacketType.LOOK_AND_ON_GROUND;
            default -> LbNet.MovePacketType.FULL;
        };
    }
}
