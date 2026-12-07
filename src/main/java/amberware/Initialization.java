package amberware;

import lombok.Getter;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.SharedConstants;
import amberware.license.License;
import amberware.manager.Manager;
import amberware.util.mods.config.wave.HeartbeatManager;
import antidaunleak.api.UserProfile;
import antidaunleak.api.annotation.Native;

public class Initialization implements ClientModInitializer {
    @Getter
    private static Initialization instance;

    @Getter
    private Manager manager;

    @Override
    public void onInitializeClient() {
        SharedConstants.isDevelopment = false;
    }

    public void init() {
        License.check();
        instance = this;
        manager = new Manager();
        manager.init();
    }
}
