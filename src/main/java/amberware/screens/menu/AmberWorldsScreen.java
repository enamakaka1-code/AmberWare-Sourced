package amberware.screens.menu;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.world.level.storage.LevelStorage;
import net.minecraft.world.level.storage.LevelSummary;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class AmberWorldsScreen extends AmberListScreen {
    private static final String[] ACTIONS = {"PLAY", "CREATE", "DELETE", "REFRESH", "BACK"};

    private List<LevelSummary> worlds = new ArrayList<>();
    private boolean loading = true;
    private int pendingDelete = -1;

    public AmberWorldsScreen(Screen parent) {
        super(parent, "Singleplayer");
    }

    @Override
    protected void init() {
        super.init();
        reload();
    }

    private void reload() {
        loading = true;
        pendingDelete = -1;
        CompletableFuture<List<LevelSummary>> future =
                client.getLevelStorage().loadSummaries(client.getLevelStorage().getLevelList());
        future.thenAcceptAsync(list -> {
            List<LevelSummary> sorted = new ArrayList<>(list);
            sorted.sort(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed());
            worlds = sorted;
            loading = false;
            clearSelection();
        }, client);
    }

    @Override
    protected String titleText() {
        return "SINGLEPLAYER";
    }

    @Override
    protected String titleNote() {
        if (loading) return "loading";
        return worlds.size() + (worlds.size() == 1 ? " world" : " worlds");
    }

    @Override
    protected int rowCount() {
        return worlds.size();
    }

    @Override
    protected String rowName(int index) {
        return worlds.get(index).getDisplayName();
    }

    @Override
    protected String rowDetail(int index) {
        LevelSummary s = worlds.get(index);
        if (index == pendingDelete) return "click delete again to confirm";
        String mode = s.getGameMode().getSimpleTranslatableName().getString();
        return s.getName() + "  ·  " + mode + (s.isLocked() ? "  ·  in use" : "");
    }

    @Override
    protected String rowStatus(int index) {
        long played = worlds.get(index).getLastPlayed();
        if (played <= 0L) return null;
        long days = (System.currentTimeMillis() - played) / 86_400_000L;
        if (days <= 0) return "today";
        if (days == 1) return "yesterday";
        if (days < 30) return days + "d ago";
        return (days / 30) + "mo ago";
    }

    @Override
    protected net.minecraft.util.Identifier rowIcon(int index) {
        LevelSummary s = worlds.get(index);
        return MenuIcons.world(s.getName(), s.getIconPath());
    }

    @Override
    protected String[] actions() {
        return ACTIONS;
    }

    @Override
    protected boolean actionIsDanger(int index) {
        return index == 2;
    }

    @Override
    protected String emptyText() {
        return loading ? "Reading your saves..." : "No worlds yet - press CREATE";
    }

    @Override
    protected void onAction(int index) {
        switch (index) {
            case 0 -> {
                if (selectedRow >= 0 && selectedRow < worlds.size()) onActivate(selectedRow);
            }
            case 1 -> CreateWorldScreen.show(client, () -> client.setScreen(this));
            case 2 -> {
                if (selectedRow < 0 || selectedRow >= worlds.size()) return;
                if (pendingDelete != selectedRow) {
                    pendingDelete = selectedRow;
                    return;
                }
                deleteWorld(worlds.get(selectedRow).getName());
                pendingDelete = -1;
            }
            case 3 -> reload();
            default -> client.setScreen(parent);
        }
    }

    @Override
    protected void onActivate(int index) {
        if (index < 0 || index >= worlds.size()) return;
        LevelSummary summary = worlds.get(index);
        if (summary.isLocked()) return;
        client.createIntegratedServerLoader().start(summary.getName(), () -> client.setScreen(this));
    }

    private void deleteWorld(String name) {
        try (LevelStorage.Session session = client.getLevelStorage().createSession(name)) {
            session.deleteSessionLock();
        } catch (Exception e) {
            System.err.println("[AmberWare] Could not delete world " + name + ": " + e);
        }
        reload();
    }
}
