package amberware.util.sounds;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.FieldDefaults;
import lombok.experimental.UtilityClass;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import amberware.IMinecraft;
import amberware.util.string.PlayerInteractionHelper;

@Setter
@Getter
@UtilityClass
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SoundManager implements IMinecraft {
    public SoundEvent KOLOKOLNIA_KILL = SoundEvent.of(Identifier.of("amberware:kolokolnia_kill"));
    public SoundEvent MOAN1 = SoundEvent.of(Identifier.of("amberware:moan1"));
    public SoundEvent MOAN2 = SoundEvent.of(Identifier.of("amberware:moan2"));
    public SoundEvent MOAN3 = SoundEvent.of(Identifier.of("amberware:moan3"));
    public SoundEvent MOAN4 = SoundEvent.of(Identifier.of("amberware:moan4"));
    public SoundEvent MODULE_DISABLE = SoundEvent.of(Identifier.of("amberware:module_disable"));
    public SoundEvent MODULE_ENABLE = SoundEvent.of(Identifier.of("amberware:module_enable"));
    public SoundEvent OFF = SoundEvent.of(Identifier.of("amberware:off"));
    public SoundEvent ON = SoundEvent.of(Identifier.of("amberware:on"));
    public SoundEvent CRIME = SoundEvent.of(Identifier.of("amberware:crime"));
    public SoundEvent METALLIC = SoundEvent.of(Identifier.of("amberware:metallic"));
    public SoundEvent WELCOME = SoundEvent.of(Identifier.of("amberware:welcome"));
    public SoundEvent RETURN_BY_DEATH = SoundEvent.of(Identifier.of("amberware:return_by_death"));

    public void init() {
        Registry.register(Registries.SOUND_EVENT, KOLOKOLNIA_KILL.id(), KOLOKOLNIA_KILL);
        Registry.register(Registries.SOUND_EVENT, MOAN1.id(), MOAN1);
        Registry.register(Registries.SOUND_EVENT, MOAN2.id(), MOAN2);
        Registry.register(Registries.SOUND_EVENT, MOAN3.id(), MOAN3);
        Registry.register(Registries.SOUND_EVENT, MOAN4.id(), MOAN4);
        Registry.register(Registries.SOUND_EVENT, MODULE_DISABLE.id(), MODULE_DISABLE);
        Registry.register(Registries.SOUND_EVENT, MODULE_ENABLE.id(), MODULE_ENABLE);
        Registry.register(Registries.SOUND_EVENT, OFF.id(), OFF);
        Registry.register(Registries.SOUND_EVENT, ON.id(), ON);
        Registry.register(Registries.SOUND_EVENT, CRIME.id(), CRIME);
        Registry.register(Registries.SOUND_EVENT, METALLIC.id(), METALLIC);
        Registry.register(Registries.SOUND_EVENT, WELCOME.id(), WELCOME);
        Registry.register(Registries.SOUND_EVENT, RETURN_BY_DEATH.id(), RETURN_BY_DEATH);
    }

    public void playSound(SoundEvent sound) {
        playSound(sound, 1, 1);
    }

    public void playSound(SoundEvent sound, float volume, float pitch) {
        if (!PlayerInteractionHelper.nullCheck()) {
            mc.world.playSound(mc.player, mc.player.getBlockPos(), sound, SoundCategory.BLOCKS, volume, pitch);
        }
    }

    public void playSoundDirect(SoundEvent sound, float volume, float pitch) {
        mc.getSoundManager().play(PositionedSoundInstance.ui(sound, pitch, volume));
    }
}
