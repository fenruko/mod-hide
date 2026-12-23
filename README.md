# Mod Hide

A client mod for Minecraft Java 26.3 (Fabric) that hides itself and the mods you choose from:

- **latest.log**: the list of loaded mods, everything that mentions a hidden mod, and everything a hidden mod logs
- **the mod list**: Mod Menu's list, search and mod counts
- **servers**: channels, login queries, data packs, mod protocols, synced attachments, custom ingredients and packets

## Usage

1. Put the jar into your `mods` folder, together with [Fabric API](https://modrinth.com/mod/fabric-api) and [Mod Menu](https://modrinth.com/mod/modmenu).
2. Open Mod Menu and type `modhide` into its **search box**. The mod hides itself, so this is the way to its settings. You can change the phrase there.
3. Click the mods you want to hide. Changes are saved right away.
4. Restart the game once, so that everything the mods log is covered from the start.

If you forget the phrase, look up `unlockPhrase` in `config/modhide.properties`.

## Limits

- Hidden mods that need the server, such as voice chat, do not work on servers while **Servers** is on. They keep working in singleplayer.
- Servers still see that you use Fabric (the client brand).
- If you hide Fabric API as well, servers with mods often reject you.
- Not covered: crash reports, the console window of your launcher (Fabric Loader prints the mod list there before any mod can run), older logs (`logs/*.log.gz`), the `mods` folder itself, and what a hidden mod does in the game.
- Lines that hidden mods cause are gone for good. Turn **Log** off before you report a bug.
- Some servers do not allow hiding mods. Follow their rules.

## Development

- `./gradlew build` builds the mod and runs the unit tests.
- `./gradlew e2eTest` starts the real game twice with a decoy mod that gives itself away in every way it can, and checks what the log, the mod list and a server see. Needs a display or `CI=true` and Xvfb.
- `./gradlew compatTest` does the same with real mods, see `.github/workflows/compat.yml`.
