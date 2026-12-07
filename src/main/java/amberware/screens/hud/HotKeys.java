package amberware.screens.hud;

import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;
import amberware.Initialization;
import amberware.modules.module.ModuleStructure;
import amberware.util.string.KeyHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HotKeys extends ListElement {
    private static final String[] EXAMPLE_KEYS = {"R", "V", "F", "X", "C", "M4"};

    private final Map<String, String> keys = new HashMap<>();
    private List<String> active = new ArrayList<>();
    private int exampleKey;
    private long exampleChanged;

    public HotKeys() {
        super("HotKeys", 300, 40);
    }

    @Override
    public void tick() {
        if (Initialization.getInstance() == null || Initialization.getInstance().getManager() == null
                || Initialization.getInstance().getManager().getModuleProvider() == null) {
            return;
        }
        List<String> next = new ArrayList<>();
        for (ModuleStructure module : Initialization.getInstance().getManager().getModuleProvider().getModuleStructures()) {
            if (module.isState() && module.getKey() != GLFW.GLFW_KEY_UNKNOWN) {
                next.add(module.getName());
                keys.put(module.getName(), KeyHelper.getKeyName(module.getKey()));
            }
        }
        active = next;

        if (!active.isEmpty() || isChat(mc.currentScreen) || hasRows()) startAnimation();
        else stopAnimation();

        long now = System.currentTimeMillis();
        if (active.isEmpty() && now - exampleChanged > 1200) {
            exampleKey = (exampleKey + 1) % EXAMPLE_KEYS.length;
            exampleChanged = now;
        }
    }

    @Override
    protected List<String> rows() {
        return active;
    }

    @Override
    protected String title() {
        return "Binds";
    }

    private String name(String id) {
        return id.equals(EXAMPLE) ? "Example Module" : id;
    }

    private String key(String id) {
        return id.equals(EXAMPLE) ? EXAMPLE_KEYS[exampleKey] : keys.getOrDefault(id, "?");
    }

    @Override
    protected float rowWidth(String id) {
        return HudKit.width(name(id), HudKit.TEXT) + 14f + HudKit.width(key(id), HudKit.SMALL);
    }

    @Override
    protected void drawRow(DrawContext context, String id, float x, float cy, float w, float a) {
        HudKit.draw(name(id), x, HudKit.ty(cy, HudKit.TEXT), HudKit.TEXT, HudKit.text(a));
        HudKit.drawRight(key(id), x + w, HudKit.ty(cy, HudKit.SMALL), HudKit.SMALL, HudKit.primary(a));
    }
}
