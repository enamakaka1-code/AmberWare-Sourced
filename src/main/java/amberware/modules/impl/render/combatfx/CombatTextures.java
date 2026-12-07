package amberware.modules.impl.render.combatfx;

import net.minecraft.util.Identifier;

public final class CombatTextures {
    private CombatTextures() {}

    public static final Identifier GLOW_SOFT = tex("glow_soft");
    public static final Identifier GLOW_RING = tex("glow_ring");
    public static final Identifier GLOW_DOT = tex("glow_dot");
    public static final Identifier GLOW_ROUND = tex("glow_round");
    public static final Identifier MARKER = tex("marker");
    public static final Identifier ARROW = tex("arrow");
    public static final Identifier HALO = tex("halo");
    public static final Identifier SKULL = tex("skull");
    public static final Identifier WHITE = tex("white");

    private static Identifier tex(String name) {
        return Identifier.of("amberware", "textures/fx/combat/" + name + ".png");
    }
}
