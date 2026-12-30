# Now Playing

Control Minecraft music from your inventory. Pause a track, skip it, drag the seek bar or change the music volume without leaving your world.

**[Download for Fabric 1.21.11](https://github.com/why-sky17/Now-Playing/releases/latest)** · [Website](https://why-sky17.github.io/Now-Playing/) · [Report a bug](https://github.com/why-sky17/Now-Playing/issues)

![Lakeside, one of the 17 original backgrounds](docs/lakeside.png)

## Install

1. Use Minecraft Java **1.21.11** with Java 21 and [Fabric Loader](https://fabricmc.net/use/installer/) 0.18.5 or newer.
2. Put [Fabric API for 1.21.11](https://modrinth.com/mod/fabric-api/versions?g=1.21.11) and the Now Playing JAR in your instance’s `mods` folder. Remove older Now Playing JARs first.
3. Restart Minecraft, enter a world and open your inventory. Look for the player on the right. If it doesn’t fit, close the recipe book or lower GUI Scale.

Only the client needs the mod. It runs locally without a browser extension, account or audio converter.

## Make a playlist

Click the **list icon** on the player to open Music. Browse the soundtrack and music discs, or search for a track. Click a row to play it, star a favourite or drag tracks onto a playlist. Drag rows to reorder them. Choose shuffle, loop all or repeat one.

To bring your own music, select **Add your own song**, drop an **Ogg Vorbis** (`.ogg`) file into the window, then choose **Save & play**. You can edit the title, artist, disc and background. MP3 and Opus files need conversion before import.

The download contains no recordings or personal library. Imported audio stays in `nowplaying/custom/` under your game folder. Back up that folder alongside `config/nowplaying-custom.json`, `config/nowplaying-playlists.json` and `config/nowplaying.properties` to move your library.

## Build

Use a JDK 21 installation and run `./gradlew build` on macOS or Linux, or `gradlew.bat build` on Windows. The remapped JAR is in `build/libs/`. The original backgrounds are included. To regenerate them, run `java tools/Landscapes.java` before building.

[MIT license](LICENSE). Unofficial Minecraft mod. Not affiliated with Mojang or Microsoft.
