package amberware.command.impl;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import amberware.Initialization;
import amberware.command.Command;
import amberware.command.CommandManager;
import amberware.command.helpers.Paginator;
import amberware.command.helpers.TabCompleteHelper;
import amberware.modules.impl.render.BlockESP;
import amberware.util.config.impl.blockesp.BlockESPConfig;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static amberware.command.impl.HelpCommand.getLine;

public class BlockESPCommand extends Command {
    public BlockESPCommand() {
        super("blockesp", "Block management for BlockESP", "besp");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();
        BlockESPConfig config = BlockESPConfig.getInstance();

        String action = args.length > 0 ? args[0].toLowerCase(Locale.US) : "help";

        switch (action) {
            case "add" -> {
                if (args.length < 2) {
                    logDirect("Usage: blockesp add <block>", Formatting.RED);
                    logDirect("Example: blockesp add minecraft:diamond_ore", Formatting.RED);
                    return;
                }

                String blockId = args[1].toLowerCase();
                if (!blockId.contains(":")) {
                    blockId = "minecraft:" + blockId;
                }

                Block block = Registries.BLOCK.get(Identifier.tryParse(blockId));
                if (block == null || block == Blocks.AIR) {
                    logDirect(String.format("Block %s not found!", args[1]), Formatting.RED);
                    return;
                }

                String registryName = Registries.BLOCK.getId(block).toString();

                if (config.hasBlock(registryName)) {
                    logDirect(String.format("Block %s already in list!", registryName), Formatting.RED);
                    return;
                }

                config.addBlockAndSave(registryName);
                syncWithModule();
                logDirect(String.format("§aBlock §f%s §aadded to BlockESP!", registryName), Formatting.GREEN);
            }
            case "remove", "del", "delete" -> {
                if (args.length < 2) {
                    logDirect("Usage: blockesp remove <block>", Formatting.RED);
                    return;
                }

                String blockId = args[1].toLowerCase();
                if (!blockId.contains(":")) {
                    blockId = "minecraft:" + blockId;
                }

                Block block = Registries.BLOCK.get(Identifier.tryParse(blockId));
                String registryName = block != null ? Registries.BLOCK.getId(block).toString() : blockId;

                if (!config.hasBlock(registryName)) {
                    logDirect(String.format("Block %s not found in list!", registryName), Formatting.RED);
                    return;
                }

                config.removeBlockAndSave(registryName);
                syncWithModule();
                logDirect(String.format("Block %s removed from BlockESP!", registryName), Formatting.GREEN);
            }
            case "clear" -> {
                int count = config.size();
                config.clearAndSave();
                syncWithModule();
                logDirect(String.format("BlockESP list cleared! Removed: %d", count), Formatting.GREEN);
            }
            case "list" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                List<String> blocks = config.getBlockList();

                if (blocks.isEmpty()) {
                    logDirect("BlockESP list is empty!", Formatting.RED);
                    return;
                }

                Paginator<String> paginator = new Paginator<>(blocks);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirect("§f§lBLOCKESP BLOCKS §7(" + blocks.size() + ")");
                            logDirectRaw(Text.literal(getLine()));
                        },
                        blockName -> {
                            String shortName = blockName.replace("minecraft:", "");

                            MutableText component = Text.literal("  §6● §f" + shortName)
                                    .append(Text.literal(" §8(" + blockName + ")"));

                            MutableText hoverText = Text.literal("§7Click to remove §f" + shortName);
                            String removeCommand = manager.getPrefix() + "blockesp remove " + blockName;

                            component.setStyle(component.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(hoverText))
                                    .withClickEvent(new ClickEvent.RunCommand(removeCommand)));

                            return component;
                        },
                        manager.getPrefix() + label + " list"
                );
            }
            case "blocks", "allblocks" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                List<String> allBlocks = Registries.BLOCK.getIds().stream()
                        .map(Identifier::toString)
                        .sorted()
                        .toList();

                Paginator<String> paginator = new Paginator<>(allBlocks, 15);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirect("§f§lALL BLOCKS §7(" + allBlocks.size() + ")");
                            logDirectRaw(Text.literal(getLine()));
                        },
                        blockName -> {
                            boolean inList = config.hasBlock(blockName);
                            String prefix = inList ? "§a✓" : "§8○";

                            MutableText component = Text.literal("  " + prefix + " §f" + blockName.replace("minecraft:", ""));

                            String command = inList
                                    ? manager.getPrefix() + "blockesp remove " + blockName
                                    : manager.getPrefix() + "blockesp add " + blockName;

                            MutableText hoverText = Text.literal(inList
                                    ? "§7Click to remove"
                                    : "§7Click to add");

                            component.setStyle(component.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(hoverText))
                                    .withClickEvent(new ClickEvent.RunCommand(command)));

                            return component;
                        },
                        manager.getPrefix() + label + " blocks"
                );
            }
            default -> {
                logDirectRaw(Text.literal(getLine()));
                logDirect("§f§lBLOCKESP");
                logDirectRaw(Text.literal(getLine()));
                logDirect("§7> blockesp add <block> §8- §fAdd block");
                logDirect("§7> blockesp remove <block> §8- §fRemove block");
                logDirect("§7> blockesp list §8- §fShow added blocks");
                logDirect("§7> blockesp clear §8- §fClear list");
                logDirect("§7> blockesp blocks §8- §fShow all game blocks");
                logDirectRaw(Text.literal(getLine()));
                logDirect("§7Examples:");
                logDirect("§8> §fblockesp add diamond_ore");
                logDirect("§8> §fblockesp add minecraft:ancient_debris");
                logDirectRaw(Text.literal(getLine()));
            }
        }
    }

    private void syncWithModule() {
        BlockESP module = getBlockESPModule();
        if (module != null) {
            module.getBlocksToHighlight().clear();
            module.getBlocksToHighlight().addAll(BlockESPConfig.getInstance().getBlocks());
        }
    }

    private BlockESP getBlockESPModule() {
        if (Initialization.getInstance() == null || Initialization.getInstance().getManager() == null) {
            return null;
        }
        return Initialization.getInstance().getManager().getModuleRepository().modules().stream()
                .filter(m -> m instanceof BlockESP)
                .map(m -> (BlockESP) m)
                .findFirst()
                .orElse(null);
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("add", "remove", "list", "clear", "blocks")
                    .sortAlphabetically()
                    .filterPrefix(args[0])
                    .stream();
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase();
            if (action.equals("add")) {
                return Registries.BLOCK.getIds().stream()
                        .map(Identifier::toString)
                        .filter(name -> name.toLowerCase().contains(args[1].toLowerCase()))
                        .limit(50);
            }
            if (action.equals("remove") || action.equals("del") || action.equals("delete")) {
                return new TabCompleteHelper()
                        .append(BlockESPConfig.getInstance().getBlockList().toArray(new String[0]))
                        .filterPrefix(args[1])
                        .stream();
            }
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Block management for BlockESP";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "Command to manage BlockESP block list",
                "Usage:",
                "> blockesp add <block> - Add block to list",
                "> blockesp remove <block> - Remove block from list",
                "> blockesp list - Show added blocks",
                "> blockesp clear - Clear list",
                "> blockesp blocks - Show all game blocks"
        );
    }
}
