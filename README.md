# DukTech

A Hackware plugin with everything from the Jelly plugin, plus **MusicChat**, which says what song
you're playing in chat every so often.

| What | Turn it on |
|---|---|
| **MusicChat**: "Listening to *song* by *artist*" in chat every few minutes | **DukTech** category → **MusicChat** |
| **JellyTheme**: see-through, wobbly jelly ClickGUI | **DukTech** category → **JellyTheme** |
| **Snowfall**: snowflakes falling over your screen | **DukTech** category → **Snowfall** |
| Jelly title screen | **MainMenu** module → shader **JELLY** |
| Jelly players/mobs and hands | **Shaders** module → **JELLY** |
| Jelly sky | **Ambience** module → sky **JELLY** |

Open `preview.html` in a browser to play with the shaders outside the game.

## MusicChat

Windows only. It reads the song from Windows itself (the same place the volume popup gets it), so
there's no Spotify login. Nothing is sent while the music is paused.

| Setting | Default | |
|---|---|---|
| Interval | 5 | Minutes between messages |
| Prefix | `Listening to` | What to say before the song name |
| Artist | on | Adds "by *artist*" |
| Skip Repeats | off | Stay quiet if it's the same song as last time |
| Spotify Only | on | Off also announces other media apps, **including the titles of browser videos** |

- `.song` shows only you what it can see right now. Use this to check it works.
- `.song say` sends it to chat straight away.

## Install

1. If you have the old `jelly-hackware` jar, **remove it**. DukTech includes it, and they would clash.
2. Copy `duktech-1.0.0.jar` into `.minecraft/hackware/plugins/`.
3. In game type `.reload` (or restart), then `.plugins duktech` to check it loaded.

## Build

You need Java 21. Download the
[Hackware SDK](https://www.hackware.me/api/client/sdk/download/latest/Hackware.SDK.jar) to
`libs/Hackware.SDK.jar`, then run `./gradlew build` (`gradlew.bat build` on Windows). The plugin is
`build/libs/duktech-1.0.0.jar`, not the `-dev` or `-sources` jar.

GitHub also builds it on every push: open the run under **Actions** and download it from **Artifacts**.

## If something goes wrong

- **Failed to load:** search `logs/latest.log` for `DukTech`. An `apiVersion` mismatch means Hackware
  is newer than this plugin; bump `apiVersion` in `src/main/resources/hackware.plugin.yml`.
- **Shader error about `u_JellyColor` "redefinition":** delete the `uniform ...` lines at the top of
  the `.glsl` files in `src/main/resources/jelly/shaders/` and rebuild.
- **JellyTheme:** `.jelly` prints debug info and `.jelly boing` makes it wobble.
