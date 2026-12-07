package amberware.command.impl;

import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import amberware.command.Command;
import amberware.command.CommandManager;
import amberware.util.config.impl.prefix.PrefixConfig;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static amberware.command.impl.HelpCommand.getLine;

public class PrefixCommand extends Command {
    public PrefixCommand() {
        super("prefix", "Change command prefix");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();

        if (args.length == 0) {
            logDirectRaw(Text.literal(getLine()));
            logDirect("§f§lCOMMAND PREFIX");
            logDirectRaw(Text.literal(getLine()));
            logDirect("§7Current prefix: §f" + manager.getPrefix());
            logDirect("§7> prefix set <symbol> §8- §fSet new prefix");
            logDirectRaw(Text.literal(getLine()));
            return;
        }

        String action = args[0].toLowerCase();

        if (action.equals("set")) {
            if (args.length < 2) {
                logDirect("Usage: prefix set <symbol>", Formatting.RED);
                return;
            }

            String newPrefix = args[1];

            if (newPrefix.length() > 3) {
                logDirect("Prefix cannot be longer than 3 characters!", Formatting.RED);
                return;
            }

            if (newPrefix.contains(" ")) {
                logDirect("Prefix cannot contain spaces!", Formatting.RED);
                return;
            }

            PrefixConfig.getInstance().setPrefixAndSave(newPrefix);
            logDirect(String.format("§aPrefix changed to: §f%s", newPrefix), Formatting.GREEN);
            logDirect(String.format("§7Commands are now entered as: §f%shelp", newPrefix), Formatting.GREEN);
        } else {
            logDirect("Usage: prefix set <symbol>", Formatting.RED);
        }
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            return Stream.of("set").filter(s -> s.startsWith(args[0].toLowerCase()));
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            return Stream.of(".", "!", "$", "#", "-", "/").filter(s -> s.startsWith(args[1]));
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Change command prefix";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Command to change the client command prefix",
                "Usage:",
                "> prefix - Show current prefix",
                "> prefix set <symbol> - Set new prefix"
        );
    }
}
