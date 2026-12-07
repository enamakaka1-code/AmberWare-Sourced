package amberware.command.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import amberware.command.Command;
import amberware.command.CommandManager;
import amberware.command.helpers.Paginator;
import amberware.command.helpers.TabCompleteHelper;
import amberware.util.repository.friend.FriendUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static amberware.command.impl.HelpCommand.getLine;

public class FriendCommand extends Command {
    public FriendCommand() {
        super("friend", "Friend list management", "f", "friends");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();

        String arg = args.length > 0 ? args[0].toLowerCase(Locale.US) : "list";

        switch (arg) {
            case "add" -> {
                if (args.length < 2) {
                    logDirect("Usage: friend add <name>", Formatting.RED);
                    return;
                }
                String name = args[1];
                if (FriendUtils.isFriend(name)) {
                    logDirect(String.format("Player %s is already in friends list!", name), Formatting.RED);
                    return;
                }
                FriendUtils.addFriendAndSave(name);
                logDirect(String.format("Player %s added to friends!", name), Formatting.GREEN);
            }
            case "remove", "del", "delete" -> {
                if (args.length < 2) {
                    logDirect("Usage: friend remove <name>", Formatting.RED);
                    return;
                }
                String name = args[1];
                if (!FriendUtils.isFriend(name)) {
                    logDirect(String.format("Player %s not found in friends list!", name), Formatting.RED);
                    return;
                }
                FriendUtils.removeFriendAndSave(name);
                logDirect(String.format("Player %s removed from friends!", name), Formatting.GREEN);
            }
            case "clear" -> {
                int count = FriendUtils.size();
                FriendUtils.clearAndSave();
                logDirect(String.format("Friends list cleared! Removed: %d", count), Formatting.GREEN);
            }
            case "list" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                List<String> friends = FriendUtils.getFriendNames();

                if (friends.isEmpty()) {
                    logDirect("Friends list is empty!", Formatting.RED);
                    return;
                }

                Paginator<String> paginator = new Paginator<>(friends);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirect("§f§lFRIENDS LIST §7(" + friends.size() + ")");
                            logDirectRaw(Text.literal(getLine()));
                        },
                        friend -> {
                            MutableText nameComponent = Text.literal("  §a● §f" + friend);

                            MutableText hoverText = Text.literal("§7Click to remove §f" + friend + " §7from friends");
                            String removeCommand = manager.getPrefix() + "friend remove " + friend;

                            nameComponent.setStyle(nameComponent.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(hoverText))
                                    .withClickEvent(new ClickEvent.RunCommand(removeCommand)));

                            return nameComponent;
                        },
                        manager.getPrefix() + label + " list"
                );
            }
            default -> {
                logDirectRaw(Text.literal(getLine()));
                logDirect("§f§lFRIEND MANAGEMENT");
                logDirectRaw(Text.literal(getLine()));
                logDirect("§7> friend add <name> §8- §fAdd player to friends");
                logDirect("§7> friend remove <name> §8- §fRemove player from friends");
                logDirect("§7> friend list §8- §fShow friends list");
                logDirect("§7> friend clear §8- §fClear friends list");
                logDirectRaw(Text.literal(getLine()));
            }
        }
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("add", "remove", "list", "clear")
                    .sortAlphabetically()
                    .filterPrefix(args[0])
                    .stream();
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase();
            if (action.equals("add")) {
                return new TabCompleteHelper()
                        .append(getOnlinePlayers().toArray(new String[0]))
                        .filterPrefix(args[1])
                        .stream();
            }
            if (action.equals("remove") || action.equals("del") || action.equals("delete")) {
                return new TabCompleteHelper()
                        .append(FriendUtils.getFriendNames().toArray(new String[0]))
                        .filterPrefix(args[1])
                        .stream();
            }
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Friend list management";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Command for managing your friends list",
                "Usage:",
                "> friend add <name> - Add a player to friends",
                "> friend remove <name> - Remove a player from friends",
                "> friend list - Show friends list",
                "> friend clear - Clear friends list"
        );
    }

    private List<String> getOnlinePlayers() {
        List<String> players = new ArrayList<>();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() != null) {
            for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
                String name = entry.getProfile().name();
                if (!FriendUtils.isFriend(name)) {
                    players.add(name);
                }
            }
        }
        return players;
    }
}
