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
import amberware.util.repository.staff.StaffUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static amberware.command.impl.HelpCommand.getLine;

public class StaffCommand extends Command {
    public StaffCommand() {
        super("staff", "Staff list management");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();

        String action = args.length > 0 ? args[0].toLowerCase(Locale.US) : "list";

        switch (action) {
            case "add" -> {
                if (args.length < 2) {
                    logDirect("Usage: staff add <name>", Formatting.RED);
                    return;
                }
                String name = args[1];
                if (StaffUtils.isStaff(name)) {
                    logDirect(String.format("Player %s is already in staff list!", name), Formatting.RED);
                    return;
                }
                StaffUtils.addStaffAndSave(name);
                logDirect(String.format("Player %s added to staff!", name), Formatting.GREEN);
            }
            case "remove", "del", "delete" -> {
                if (args.length < 2) {
                    logDirect("Usage: staff remove <name>", Formatting.RED);
                    return;
                }
                String name = args[1];
                if (!StaffUtils.isStaff(name)) {
                    logDirect(String.format("Player %s not found in staff list!", name), Formatting.RED);
                    return;
                }
                StaffUtils.removeStaffAndSave(name);
                logDirect(String.format("Player %s removed from staff!", name), Formatting.GREEN);
            }
            case "clear" -> {
                int count = StaffUtils.size();
                StaffUtils.clearAndSave();
                logDirect(String.format("Staff list cleared! Removed: %d", count), Formatting.GREEN);
            }
            case "list" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                List<String> staff = StaffUtils.getStaffNames();

                if (staff.isEmpty()) {
                    logDirect("Staff list is empty!", Formatting.RED);
                    return;
                }

                Paginator<String> paginator = new Paginator<>(staff);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirect("§f§lSTAFF LIST §7(" + staff.size() + ")");
                            logDirectRaw(Text.literal(getLine()));
                        },
                        staffName -> {
                            MutableText nameComponent = Text.literal("  §c● §f" + staffName);

                            MutableText hoverText = Text.literal("§7Click to remove §f" + staffName + " §7from staff");
                            String removeCommand = manager.getPrefix() + "staff remove " + staffName;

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
                logDirect("§f§lSTAFF MANAGEMENT");
                logDirectRaw(Text.literal(getLine()));
                logDirect("§7> staff add <name> §8- §fAdd player to staff");
                logDirect("§7> staff remove <name> §8- §fRemove player from staff");
                logDirect("§7> staff list §8- §fShow staff list");
                logDirect("§7> staff clear §8- §fClear staff list");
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
                        .append(StaffUtils.getStaffNames().toArray(new String[0]))
                        .filterPrefix(args[1])
                        .stream();
            }
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Staff list management";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Command for managing server staff list",
                "Usage:",
                "> staff add <name> - Add player to staff",
                "> staff remove <name> - Remove player from staff",
                "> staff list - Show staff list",
                "> staff clear - Clear staff list"
        );
    }

    private List<String> getOnlinePlayers() {
        List<String> players = new ArrayList<>();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() != null) {
            for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
                String name = entry.getProfile().name();
                if (!StaffUtils.isStaff(name)) {
                    players.add(name);
                }
            }
        }
        return players;
    }
}
