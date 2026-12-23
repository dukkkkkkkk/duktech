# DukTech

A Hackware plugin with everything from the Jelly plugin, plus **MusicChat**, which says what song
you're playing in chat every so often, and a font browser. The music and fonts are in their own
**DukTech** tab in the ClickGUI.

| What | Turn it on |
|---|---|
| **Music player and fonts** | ClickGUI → **DukTech** tab |
| **MusicChat**: "Listening to *song* by *artist*" in chat every few minutes | **DukTech** category → **MusicChat** |
| **JellyTheme**: see-through, wobbly jelly ClickGUI | **DukTech** category → **JellyTheme** |
| **Snowfall**: snowflakes falling over your screen | **DukTech** category → **Snowfall** |
| Jelly title screen | **MainMenu** module → shader **JELLY** |
| Jelly players/mobs and hands | **Shaders** module → **JELLY** |
| Jelly sky | **Ambience** module → sky **JELLY** |

Open `preview.html` in a browser to play with the shaders outside the game.

## The DukTech tab

**Music** shows whatever is playing (Spotify, a browser, any media app) with its cover, and has previous / play / next buttons. Under
that you can turn MusicChat on or off, change how often it posts, and post the song right now.

**Fonts** has about 1,900 Google Fonts, plus the ones on your PC. Point at a font to preview it, click
to download it, then click again to use it. If Hackware has more than one font setting, buttons at the
bottom choose which ones to change. **Default font** undoes it.

- The first time you use a font you just downloaded, DukTech reloads itself for a moment. Hackware only
  takes new fonts while a plugin is loading.
- Fonts are saved in `.minecraft/config/duktech/fonts`. Put your own `.ttf` or `.otf` files there and
  type `.reload duktech` to add them.

## MusicChat

Windows only. It reads the song from Windows itself (the same place the volume popup gets it), so
there's no Spotify login. Nothing is sent while the music is paused. The first message comes one full
interval after you turn it on.

| Setting | Default | |
|---|---|---|
| Interval | 5 | Minutes between messages |
| Prefix | `Listening to` | What to say before the song name |
| Artist | on | Adds "by *artist*" |
| Skip Repeats | off | Stay quiet if it's the same song as last time |
| Spotify Only | on | Only posts music from the Spotify app. Off also posts other apps, **including the titles of browser videos** |

- `.song` shows only you what it can see right now.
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
