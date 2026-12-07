package amberware.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.Identifier;
import amberware.util.ColorUtil;
import amberware.util.render.Render2D;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class Staff extends ListElement {
    private static final Pattern NAME_PATTERN = Pattern.compile("^\\w{3,16}$");
    private static final Pattern DIGIT_ONLY_PATTERN = Pattern.compile("^\\d{1,4}$");
    private static final Identifier STEVE_SKIN = Identifier.of("amberware", "textures/entity/player/wide/steve.png");
    private static final float FACE = 8.5f;

    private final Map<String, Identifier> skins = new HashMap<>();
    private List<String> active = new ArrayList<>();
    private Identifier exampleSkin;

    public Staff() {
        super("Staff", 300, 160);
    }

    @Override
    public void tick() {
        if (mc.player == null || mc.world == null) {
            active = new ArrayList<>();
            skins.clear();
            exampleSkin = null;
            stopAnimation();
            return;
        }

        String me = mc.player.getName().getString();
        Set<String> online = new HashSet<>();
        for (PlayerListEntry entry : mc.player.networkHandler.getPlayerList()) {
            if (entry.getProfile() != null && entry.getProfile().name() != null) online.add(entry.getProfile().name());
        }

        Scoreboard scoreboard = mc.world.getScoreboard();
        List<Team> teams = new ArrayList<>(scoreboard.getTeams());
        teams.sort(Comparator.comparing(Team::getName));

        List<String> next = new ArrayList<>();
        for (Team team : teams) {
            Collection<String> members = team.getPlayerList();
            if (members.size() != 1) continue;
            String name = members.iterator().next();
            if (!NAME_PATTERN.matcher(name).matches() || name.equals(me) || DIGIT_ONLY_PATTERN.matcher(name).matches()) continue;
            if (online.contains(name)) continue;
            next.add(name);
            skins.computeIfAbsent(name, n -> randomSkin());
        }
        active = next;

        if (!active.isEmpty() || isChat(mc.currentScreen) || hasRows()) startAnimation();
        else stopAnimation();
    }

    private Identifier randomSkin() {
        if (mc.player == null || mc.player.networkHandler == null) return STEVE_SKIN;
        List<PlayerListEntry> players = new ArrayList<>(mc.player.networkHandler.getPlayerList());
        Collections.shuffle(players);
        for (PlayerListEntry entry : players) {
            try {
                SkinTextures textures = entry.getSkinTextures();
                if (textures != null && textures.body() != null && textures.body().texturePath() != null) {
                    return textures.body().texturePath();
                }
            } catch (Exception ignored) {
            }
        }
        return STEVE_SKIN;
    }

    @Override
    protected List<String> rows() {
        return active;
    }

    @Override
    protected String title() {
        return "Staff";
    }

    private String name(String id) {
        return id.equals(EXAMPLE) ? "ExampleStaff" : id;
    }

    private Identifier skin(String id) {
        if (id.equals(EXAMPLE)) {
            if (exampleSkin == null || exampleSkin.equals(STEVE_SKIN)) exampleSkin = randomSkin();
            return exampleSkin;
        }
        return skins.getOrDefault(id, STEVE_SKIN);
    }

    @Override
    protected float rowWidth(String id) {
        return 13f + HudKit.width(name(id), HudKit.TEXT) + 14f + HudKit.width("vanished", HudKit.SMALL);
    }

    @Override
    protected void drawRow(DrawContext context, String id, float x, float cy, float w, float a) {
        Identifier skin = skin(id);
        float fy = cy - FACE / 2f;
        float rad = Math.min(2f, HudKit.hud().pillRadius(FACE));
        int face = ColorUtil.rgba(255, 255, 255, (int) (255 * a));
        Render2D.texture(skin, x, fy, FACE, FACE, 8f / 64f, 8f / 64f, 16f / 64f, 16f / 64f, face, 1f, rad);
        Render2D.texture(skin, x - 0.4f, fy - 0.4f, FACE + 0.8f, FACE + 0.8f, 40f / 64f, 8f / 64f, 48f / 64f, 16f / 64f, face, 1f, rad);

        HudKit.draw(name(id), x + 13f, HudKit.ty(cy, HudKit.TEXT), HudKit.TEXT, HudKit.text(a));
        HudKit.drawRight("vanished", x + w, HudKit.ty(cy, HudKit.SMALL), HudKit.SMALL, ColorUtil.rgba(248, 113, 113, (int) (220 * a)));
    }
}
