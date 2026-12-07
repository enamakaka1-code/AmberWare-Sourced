package amberware.screens.menu;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.AddServerScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.DirectConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.network.MultiplayerServerListPinger;
import net.minecraft.client.option.ServerList;
import net.minecraft.text.Text;
import net.minecraft.network.NetworkingBackend;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AmberServersScreen extends AmberListScreen {
    private static final String[] ACTIONS = {"JOIN", "ADD", "DIRECT", "DELETE", "REFRESH", "BACK"};

    private ExecutorService resolver = newResolver();

    private static ExecutorService newResolver() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "AmberWare-ServerPinger");
            t.setDaemon(true);
            return t;
        });
    }
    private volatile int pingGeneration;
    private boolean nativeTransport = true;
    private ServerList serverList;
    private final List<ServerInfo> servers = new ArrayList<>();
    private int pendingDelete = -1;

    public AmberServersScreen(Screen parent) {
        super(parent, "Multiplayer");
    }

    @Override
    protected void init() {
        super.init();
        serverList = new ServerList(client);
        serverList.loadFile();
        nativeTransport = client.options.shouldUseNativeTransport();
        reload();
    }

    private void reload() {
        pendingDelete = -1;
        servers.clear();
        for (int i = 0; i < serverList.size(); i++) {
            servers.add(serverList.get(i));
        }
        clearSelection();
        pingAll();
    }

    private void pingAll() {
        final int generation = ++pingGeneration;
        final List<ServerInfo> targets = new ArrayList<>(servers);
        for (ServerInfo info : targets) {
            info.label = Text.literal("Pinging...");
            info.ping = -1L;
        }

        if (resolver.isShutdown()) resolver = newResolver();
        resolver.execute(() -> {
            MultiplayerServerListPinger localPinger = new MultiplayerServerListPinger();
            try {
                for (ServerInfo info : targets) {
                    if (generation != pingGeneration) return;
                    if (info.address == null || info.address.isBlank()) {
                        info.label = Text.literal("No address");
                        continue;
                    }
                    try {
                        localPinger.add(info, () -> {
                        }, () -> {
                        }, NetworkingBackend.remote(nativeTransport));
                    } catch (Exception e) {
                        info.label = Text.literal("Unreachable");
                    }
                }

                long deadline = System.currentTimeMillis() + 15_000L;
                while (generation == pingGeneration && System.currentTimeMillis() < deadline) {
                    localPinger.tick();
                    Thread.sleep(50L);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                System.err.println("[AmberWare] Server ping failed: " + e);
            } finally {
                try {
                    localPinger.cancel();
                } catch (Exception ignored) {
                }
            }
        });
    }

    @Override
    public void removed() {
        super.removed();
        pingGeneration++;
        resolver.shutdownNow();
    }

    @Override
    protected String titleText() {
        return "MULTIPLAYER";
    }

    @Override
    protected String titleNote() {
        return servers.size() + (servers.size() == 1 ? " server" : " servers");
    }

    @Override
    protected int rowCount() {
        return servers.size();
    }

    @Override
    protected String rowName(int index) {
        return servers.get(index).name;
    }

    @Override
    protected String rowDetail(int index) {
        if (index == pendingDelete) return "click delete again to confirm";
        ServerInfo info = servers.get(index);
        String motd = info.label == null ? "" : info.label.getString().replace('\n', ' ').trim();
        if (motd.isEmpty()) return info.address;
        return info.address + "  ·  " + (motd.length() > 72 ? motd.substring(0, 71) + "…" : motd);
    }

    @Override
    protected String rowStatus(int index) {
        ServerInfo info = servers.get(index);
        if (info.ping < 0L) return null;
        String players = info.playerCountLabel == null ? "" : info.playerCountLabel.getString();
        return (players.isEmpty() ? "" : players + "   ") + info.ping + "ms";
    }

    @Override
    protected net.minecraft.util.Identifier rowIcon(int index) {
        ServerInfo info = servers.get(index);
        return MenuIcons.server(info.address == null ? info.name : info.address, info.getFavicon());
    }

    @Override
    protected String[] actions() {
        return ACTIONS;
    }

    @Override
    protected boolean actionIsDanger(int index) {
        return index == 3;
    }

    @Override
    protected String emptyText() {
        return "No servers saved - press ADD";
    }

    @Override
    protected void onAction(int index) {
        switch (index) {
            case 0 -> {
                if (selectedRow >= 0 && selectedRow < servers.size()) onActivate(selectedRow);
            }
            case 1 -> {
                ServerInfo fresh = new ServerInfo("Minecraft Server", "", ServerInfo.ServerType.OTHER);
                client.setScreen(new AddServerScreen(this, Text.translatable("addServer.title"), added -> {
                    if (added) {
                        serverList.add(fresh, false);
                        serverList.saveFile();
                        reload();
                    }
                    client.setScreen(this);
                }, fresh));
            }
            case 2 -> {
                ServerInfo direct = new ServerInfo("Direct Connect", "", ServerInfo.ServerType.OTHER);
                client.setScreen(new DirectConnectScreen(this, connect -> {
                    if (connect) {
                        connect(direct);
                    } else {
                        client.setScreen(this);
                    }
                }, direct));
            }
            case 3 -> {
                if (selectedRow < 0 || selectedRow >= servers.size()) return;
                if (pendingDelete != selectedRow) {
                    pendingDelete = selectedRow;
                    return;
                }
                serverList.remove(servers.get(selectedRow));
                serverList.saveFile();
                pendingDelete = -1;
                reload();
            }
            case 4 -> reload();
            default -> client.setScreen(parent);
        }
    }

    @Override
    protected void onActivate(int index) {
        if (index < 0 || index >= servers.size()) return;
        connect(servers.get(index));
    }

    private void connect(ServerInfo info) {
        if (info.address == null || info.address.isBlank()) return;
        ConnectScreen.connect(this, client, ServerAddress.parse(info.address), info, false, null);
    }
}
