# AmberWare

Fabric client for Minecraft 1.21.11.

Started as a way to test my own anticheat. Then the render tab happened and now it's 180 modules.

## What's in it

| Tab | Modules | Some of them |
|---|---|---|
| Combat | 21 | Aura, AutoCrystal, AutoAnchor, TriggerBot, Velocity, PvPBot, MaceBot |
| HvH | 67 | CrystalAura, Surround, AutoTrap, Offhand, SwordGap, ShieldBreaker, TPAura |
| Movement | 14 | Speed, Fly, Step, Spider, NoSlow, LongJump |
| Render | 73 | ShaderESP, Reflections, RealisticSkies, RealisticWater, Rain, MotionBlur, Capes, WorldLyrics |
| Player | 3 | FreeCam, HotKeyPearl, HotKeyHealing |
| Misc | 3 | Scaffold, XRay, FakeLag |

The HvH tab is split into sections (Combat, Crystal, Movement, Player, Misc), because 67 modules in one list is a crime.

Stuff that isn't a module: alt manager with Microsoft login, skin changer, music player with lyrics, configs, and a custom main menu and loading screen.

## Build

You need Java 21.

```
./gradlew build
```

The jar lands in `build/libs/`. Put it in your mods folder next to Fabric API. Sodium works fine with it.

## Use

Right Shift opens the ClickGUI.

## Heads up

This is for anticheat testing and for servers that allow hacked clients. Use it anywhere else and you'll get banned. That one's on you.

## License

MIT. Made by xzr.
