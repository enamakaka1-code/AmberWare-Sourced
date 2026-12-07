package amberware.events.impl;

import lombok.AllArgsConstructor;
import lombok.Getter;
import amberware.events.api.events.Event;
import amberware.modules.module.ModuleStructure;

@Getter
@AllArgsConstructor
public class ModuleToggleEvent implements Event {
    private final ModuleStructure module;
    private final boolean enabled;
}
