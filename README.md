# Flay_w Stream Minigames (Fabric · Minecraft 1.21.11)

Client-side Fabric mod for stream giveaways. Viewers type `!!theirname` (e.g. `!!Steve`) in Twitch or
YouTube chat. Their Minecraft names appear top right, then they compete as small animated Minecraft
characters (with their real skins) in a visual minigame. The winner appears in a popup on your screen
and in your own (local) chat. **One simple interface, one Start Giveaway button, everything else is automatic.**

## Installation

1. Install **Fabric Loader ≥ 0.18** for Minecraft **1.21.11** (https://fabricmc.net/use/installer/).
2. Put **Fabric API** for 1.21.11 into `%APPDATA%\.minecraft\mods`.
3. Put `flay-stream-minigames-2.1.0.jar` (from `build\libs\`) into `%APPDATA%\.minecraft\mods`.
4. Start Minecraft → press **G** (or type `/streamgames`) → the menu opens.

## Quick start while streaming

1. **Live chats** (top of the Minigames page): type your Twitch name → **Connect**. No login needed.
2. **1 Game mode**: pick a game (‹ › arrows, or *Choose game* for all games with icons and descriptions).
3. **2 Entry time**: 30s / 1m / 2m / 5m – how long viewers can join.
4. **3 Game length**: 1m / 3m / 5m / 10m – the game ends earlier when someone has already won.
5. **4 Prize**: type any prize or click 100M / 500M / 1B. **5 Winners**: how many people win.
6. Press **START GIVEAWAY**. Then everything happens by itself:
   joining opens → viewers type `!!theirname` → joining closes when the entry time is over →
   the game starts → winners are decided → the winner popup appears and the win is saved in *Winner History*.
7. Not enough players (*Minimum players*)? The giveaway stops with a short message instead of starting.
8. Hand out the prize yourself. **The mod never transfers money or items.**

Everybody can join: there are no subscriber / VIP / moderator restrictions and no player limit.

**Exact timing:** every game runs on one central game clock. The game length you pick is the game
length: the HUD countdown and the game always match, the game is over when the clock reaches 0:00,
and eliminations are spread evenly over the whole time (a finish a few seconds early only happens
when the winner is already decided, e.g. a race winner crossing the line).

**+30 SEC:** adds exactly 30 seconds to the running game, as often as you like, without a restart
(status page, fullscreen game view or a hotkey). It is switched off as soon as the game is over.

## Games (all visual simulations, fair random outcomes)

Races on straight tracks from left to right with a start and a finish line: Kart Race, Horse Race,
**UFO Space Race** (flight physics, asteroid field, speed gates, afterburners, following camera),
**Boat Race** (rocks in every lane), **Elytra Fly Race** (glide physics, rockets, fly through every
ring/checkpoint, loop back when you miss one).
Elimination games: **Knockback** (knock rivals off a floating island), Sumo, PvP Tournament, Late Game,
Hunt, Hide and Seek, Kill the Boss (final hit wins), TNT Run (3 floors), Block Party, 50/50 Doors,
Spleef, Last Man Standing, Red Light Green Light, Musical Chairs, Hot Potato, Glass Bridge, Parkour.
Chase games: **Zombie Apocalypse** (walkers, fast runners and big tanks hunt everyone at night) and
**Escape Police** (officers on foot and patrol cars in a city block). And the classic **Raffle**.

During every game the HUD shows live statistics: joined · alive · out (races show the number of racers),
and knocked-out players are crossed out in the list.

**Flay_W** is always the seeker (Hide and Seek) and the hunter (Hunt). Put the skin as
`src/main/resources/assets/flaystream/textures/skin/streamer.png` (64x64). Without that file the
public Mojang skin of the name is used.

Viewers appear with the public skin of the name they typed. Names without a skin get a **random built-in
Minecraft character** (no repeats until all were used); Settings can switch this on for everybody.
The mod never reads players, names or positions from the server.

## Tabs

* **Minigames** – numbered setup (game, entry time, length, prize, winners) + live status
* **Accounts** – Twitch, YouTube, TikTok with real connection status, disconnect, reconnect
* **HUD** – size (Normal, Small, Very small, own size), position, style, elements, own presets
* **Winner History** – every win as a card, newest first, saved permanently. There is no leaderboard.
* **Design** – 7 ready designs or your own: 9 colours, corners, opacity, button style, glow, animated background
* **Settings** – sound, game look, winner popup (time, size, position, animation), keys, backup

**Language:** the German and British flag in the bottom right corner of every Cloud menu switch at once.
Texts live in `assets/flaystream/i18n/en.json` and `de.json`.

**Files:** everything is saved in `config/flaystream`. API keys are stored encrypted (AES-256-GCM); the key for
that lies in your Windows user folder (`.cloud-mod`), so a copied config folder does not reveal them. This
does not protect against someone who can already use your Windows account.

## Twitch setup

Type your channel name → **Connect**. This uses Twitch's official chat interface with anonymous
read-only access, so no login, token or developer app is needed. Viewers do **not** need the mod.

## HUD

* **Move it:** HUD tab → *Move HUD* (or a hotkey you choose in Controls) → drag the box, the small game
  view and the notifications anywhere. It snaps to edges and centre, stays on screen and is saved.
  *Lock HUD position* stops accidental moves; *Reset* puts everything back.
* **HUD style:** 6 presets (Modern, Minimal, Neon, Dark, Clean, Premium), colours for background,
  accent, text and border, transparency, border width, rounded corners, font size, shadow, glow and an
  entrance animation. Changes show in a live preview first and are applied with *Apply*.
* **My HUD presets:** save the current HUD (look + position) and load it again later.

## YouTube setup

Accounts → YouTube → type your channel handle (e.g. `@Flay_W`) and paste a **free YouTube Data API key**
once → Connect. The mod finds your channel and your running livestream by itself (it keeps checking
until you go live) and reads the **public** live chat. No Google login, no password – only public data.

Get the key: https://console.cloud.google.com → enable *YouTube Data API v3* → Credentials → Create
credentials → API key. The chat is only read while joining is open, so the free daily quota is enough.
The key is stored encrypted. Members-only chats cannot be read this way (YouTube requires a login for those).

## TikTok (unofficial)

TikTok has no official interface for LIVE chat. The mod uses the open-source library *TikTokLiveJava*,
which is not approved by TikTok. It is off until you agree in a dialog. Use it at your own risk.

## Not implemented yet / limits

* Characters are animated, flat Minecraft-style figures with the real skins (walk, run, jump, fall,
  celebrate). Real 3D models are planned once the build can be tested against Minecraft 1.21.11.

## DonutSMP

See `DONUTSMP-REGELN.md` (what is allowed, adapted, removed). There is no official approval.

## Building

```
gradlew build
```
The JAR ends up in `build/libs/`. Gradle needs access to `maven.fabricmc.net`.
