package amberware.modules.module.category;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Getter
public enum ModuleCategory {
    COMBAT("Combat"),
    MOVEMENT("Movement"),
    RENDER("Render"),
    PLAYER("Player"),
    MISC("Misc"),
    HVH("HvH"),
    CONFIGS("Configs");

    final String readableName;

    public static final java.util.List<String> HVH_SECTIONS = java.util.List.of("Melee", "Crystal", "Kills", "Defence", "Movement", "Flight", "Bridging", "Player", "Misc");

    public static int sectionRank(String section) {
        int i = HVH_SECTIONS.indexOf(section);
        return i >= 0 ? i : HVH_SECTIONS.size();
    }
}
