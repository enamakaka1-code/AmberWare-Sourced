package amberware.manager;

import lombok.Getter;
import amberware.client.draggables.HudManager;
import amberware.command.CommandManager;
import amberware.events.api.EventManager;
import amberware.modules.impl.combat.aura.attack.StrikerConstructor;
import amberware.modules.module.*;
import amberware.screens.clickgui.ClickGui;
import amberware.util.config.ConfigSystem;
import amberware.util.config.impl.bind.BindConfig;
import amberware.util.config.impl.blockesp.BlockESPConfig;
import amberware.util.config.impl.drag.DragConfig;
import amberware.util.config.impl.friend.FriendConfig;
import amberware.util.config.impl.prefix.PrefixConfig;
import amberware.util.config.impl.proxy.ProxyConfig;
import amberware.util.config.impl.staff.StaffConfig;
import amberware.util.modules.ModuleProvider;
import amberware.util.modules.ModuleSwitcher;
import amberware.util.render.shader.RenderCore;
import amberware.util.render.shader.Scissor;
import amberware.util.render.font.FontInitializer;
import amberware.util.repository.macro.MacroRepository;
import amberware.util.repository.way.WayRepository;
import amberware.util.tps.TPSCalculate;

@Getter
public class Manager {
    public StrikerConstructor attackPerpetrator = new StrikerConstructor();
    private EventManager eventManager;
    private RenderCore renderCore;
    private Scissor scissor;
    private ModuleProvider moduleProvider;
    private ModuleRepository moduleRepository;
    private ModuleSwitcher moduleSwitcher;
    private ClickGui clickgui;
    private ConfigSystem configSystem;
    private CommandManager commandManager;
    private TPSCalculate tpsCalculate;
    private HudManager hudManager = new HudManager();

    public void init() {
        MacroRepository.getInstance().init();
        WayRepository.getInstance().init();
        BlockESPConfig.getInstance().load();
        FriendConfig.getInstance().load();
        PrefixConfig.getInstance().load();
        StaffConfig.getInstance().load();
        ProxyConfig.getInstance().load();
        DragConfig.getInstance().load();
        BindConfig.getInstance();

        FontInitializer.register();

        tpsCalculate = new TPSCalculate();

        clickgui = ClickGui.INSTANCE;
        eventManager = new EventManager();
        renderCore = new RenderCore();
        scissor = new Scissor();
        hudManager = new HudManager();
        hudManager.initElements();
        moduleRepository = new ModuleRepository();
        moduleRepository.setup();
        moduleProvider = new ModuleProvider(moduleRepository.modules());
        moduleSwitcher = new ModuleSwitcher(moduleRepository.modules(), eventManager);
        configSystem = new ConfigSystem();
        configSystem.init();
        commandManager = new CommandManager();
        commandManager.init();
    }
}
