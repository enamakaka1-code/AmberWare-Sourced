package amberware.lb;

import amberware.Initialization;
import amberware.modules.module.ModuleRepository;
import amberware.modules.module.ModuleStructure;

public final class LbModules {
    private LbModules() {
    }

    public static <T extends ModuleStructure> T get(Class<T> type) {
        Initialization instance = Initialization.getInstance();
        if (instance == null || instance.getManager() == null) return null;
        ModuleRepository repository = instance.getManager().getModuleRepository();
        if (repository == null) return null;
        for (ModuleStructure module : repository.modules()) if (type.isInstance(module)) return type.cast(module);
        return null;
    }

    public static boolean isOn(Class<? extends ModuleStructure> type) {
        ModuleStructure module = get(type);
        return module != null && module.isState();
    }

    public static boolean isOn(String name) {
        Initialization instance = Initialization.getInstance();
        if (instance == null || instance.getManager() == null) return false;
        ModuleRepository repository = instance.getManager().getModuleRepository();
        if (repository == null) return false;
        for (ModuleStructure module : repository.modules()) if (module.getName().equalsIgnoreCase(name)) return module.isState();
        return false;
    }

    public static boolean scaffoldRunning() {
        return isOn(amberware.modules.impl.misc.Scaffold.class);
    }
}
