package amberware.command.impl;

import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;
import amberware.Initialization;
import amberware.command.Command;
import amberware.command.CommandManager;
import amberware.command.helpers.Paginator;
import amberware.command.helpers.TabCompleteHelper;
import amberware.modules.module.ModuleRepository;
import amberware.modules.module.ModuleStructure;
import amberware.util.config.ConfigSystem;
import amberware.util.config.impl.bind.BindConfig;
import amberware.util.string.KeyHelper;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static amberware.command.impl.HelpCommand.getLine;

public class BindCommand extends Command {
    public BindCommand() {
        super("bind", "Module keybind management", "b");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();
        ModuleRepository repository = getModuleRepository();

        if (repository == null) {
            logDirect("Module repository not found!", Formatting.RED);
            return;
        }

        String action = args.length > 0 ? args[0].toLowerCase(Locale.US) : "list";

        switch (action) {
            case "add" -> {
                if (args.length < 3) {
                    logDirect("Usage: bind add <module> <key>", Formatting.RED);
                    return;
                }

                String moduleName = args[1];
                String keyName = args[2];

                ModuleStructure module = findModule(repository, moduleName);
                if (module == null) {
                    logDirect(String.format("Module %s not found!", moduleName), Formatting.RED);
                    return;
                }

                int key = KeyHelper.getKeyCode(keyName);
                if (key == -1) {
                    logDirect(String.format("Unknown key: %s", keyName), Formatting.RED);
                    return;
                }

                module.setKey(key);
                ConfigSystem.getInstance().save();

                logDirect(String.format("§aModule §f%s §abound to key §f%s",
                        module.getName(), KeyHelper.getKeyName(key).toLowerCase()), Formatting.GREEN);
            }
            case "remove", "del", "delete" -> {
                if (args.length < 2) {
                    logDirect("Usage: bind remove <module>", Formatting.RED);
                    return;
                }

                String moduleName = args[1];
                ModuleStructure module = findModule(repository, moduleName);

                if (module == null) {
                    logDirect(String.format("Module %s not found!", moduleName), Formatting.RED);
                    return;
                }

                module.setKey(GLFW.GLFW_KEY_UNKNOWN);
                ConfigSystem.getInstance().save();

                logDirect(String.format("Bind for module %s removed!", module.getName()), Formatting.GREEN);
            }
            case "clear" -> {
                int count = 0;
                for (ModuleStructure module : repository.modules()) {
                    if (module.getKey() != GLFW.GLFW_KEY_UNKNOWN) {
                        module.setKey(GLFW.GLFW_KEY_UNKNOWN);
                        count++;
                    }
                }
                ConfigSystem.getInstance().save();
                logDirect(String.format("All module binds removed! Removed: %d", count), Formatting.GREEN);
            }
            case "set" -> {
                if (args.length < 3) {
                    logDirect("Usage: bind set <target> <key>", Formatting.RED);
                    logDirect("Available targets: Bind", Formatting.RED);
                    return;
                }

                String target = args[1].toLowerCase(Locale.US);
                String keyName = args[2];

                int key = KeyHelper.getKeyCode(keyName);
                if (key == -1) {
                    logDirect(String.format("Unknown key: %s", keyName), Formatting.RED);
                    return;
                }

                if (target.equals("Bind")) {
                    BindConfig.getInstance().setKeyAndSave(key);
                    logDirect(String.format("§aBind key changed to: §f%s",
                            KeyHelper.getKeyName(key).toLowerCase()), Formatting.GREEN);
                } else {
                    logDirect(String.format("Unknown target: %s", target), Formatting.RED);
                }
            }
            case "list" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                List<ModuleStructure> boundModules = repository.modules().stream()
                        .filter(m -> m.getKey() != GLFW.GLFW_KEY_UNKNOWN && m.getKey() != -1)
                        .collect(Collectors.toList());

                if (boundModules.isEmpty()) {
                    logDirect("No modules with binds!", Formatting.RED);
                    return;
                }

                Paginator<ModuleStructure> paginator = new Paginator<>(boundModules);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirect("§f§lBIND LIST §7(" + boundModules.size() + ")");
                            logDirectRaw(Text.literal(getLine()));
                        },
                        module -> {
                            String name = module.getName();
                            String keyName = KeyHelper.getKeyName(module.getKey()).toLowerCase();

                            MutableText component = Text.literal("  §b● §f" + name)
                                    .append(Text.literal(" §8[§7" + keyName + "§8]"));

                            MutableText hoverText = Text.literal("§7Click to remove bind for §f" + name);
                            String removeCommand = manager.getPrefix() + "bind remove " + name;

                            component.setStyle(component.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(hoverText))
                                    .withClickEvent(new ClickEvent.RunCommand(removeCommand)));

                            return component;
                        },
                        manager.getPrefix() + label + " list"
                );
            }
            default -> {
                logDirectRaw(Text.literal(getLine()));
                logDirect("§f§lBIND MANAGEMENT");
                logDirectRaw(Text.literal(getLine()));
                logDirect("§7> bind add <module> <key> §8- §fBind module to key");
                logDirect("§7> bind remove <module> §8- §fRemove module bind");
                logDirect("§7> bind list §8- §fShow bind list");
                logDirect("§7> bind clear §8- §fRemove all binds");
                logDirect("§7> bind set Bind <key> §8- §fChange Bind key");
                logDirectRaw(Text.literal(getLine()));
            }
        }
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        ModuleRepository repository = getModuleRepository();

        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("add", "remove", "list", "clear", "set")
                    .sortAlphabetically()
                    .filterPrefix(args[0])
                    .stream();
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase();
            if (action.equals("add")) {
                return new TabCompleteHelper()
                        .append(getModuleNames(repository))
                        .filterPrefix(args[1])
                        .stream();
            }
            if (action.equals("remove") || action.equals("del") || action.equals("delete")) {
                return new TabCompleteHelper()
                        .append(getBoundModuleNames(repository))
                        .filterPrefix(args[1])
                        .stream();
            }
            if (action.equals("set")) {
                return new TabCompleteHelper()
                        .append("Bind")
                        .filterPrefix(args[1])
                        .stream();
            }
        }
        if (args.length == 3) {
            String action = args[0].toLowerCase();
            if (action.equals("add") || action.equals("set")) {
                return new TabCompleteHelper()
                        .append(KeyHelper.getAllKeyNames())
                        .filterPrefix(args[2])
                        .stream();
            }
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Module keybind management";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Command to manage module and GUI binds",
                "Usage:",
                "> bind add <module> <key> - Bind module to key",
                "> bind remove <module> - Remove module bind",
                "> bind list - Show bind list",
                "> bind clear - Remove all binds",
                "> bind set Bind <key> - Change Bind key"
        );
    }

    private ModuleRepository getModuleRepository() {
        Initialization instance = Initialization.getInstance();
        if (instance != null && instance.getManager() != null) {
            return instance.getManager().getModuleRepository();
        }
        return null;
    }

    private ModuleStructure findModule(ModuleRepository repository, String name) {
        return repository.modules().stream()
                .filter(m -> m.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }

    private String[] getModuleNames(ModuleRepository repository) {
        if (repository == null) return new String[0];
        return repository.modules().stream()
                .map(ModuleStructure::getName)
                .toArray(String[]::new);
    }

    private String[] getBoundModuleNames(ModuleRepository repository) {
        if (repository == null) return new String[0];
        return repository.modules().stream()
                .filter(m -> m.getKey() != GLFW.GLFW_KEY_UNKNOWN && m.getKey() != -1)
                .map(ModuleStructure::getName)
                .toArray(String[]::new);
    }
}
