# Reuse guide: core part

<!-- Part 2 of every UE release guide. Kept in cc-ue-core templates/repo/tools/release_guide_core.md and synced into each game by tools/align-repo.sh: edit it there. Everything after Part 2 is generated from the source. -->

### Who may reuse what
- **Mark's own work** (code, module design, interface text, translations, icons, docs, the tools) is **all rights reserved** in the UE tier. Reuse means reuse by Mark, or by someone working for him or with his written permission, in another of his modules. It is not an open licence. (cc-ue-core `docs/copyright.md`.)
- **GMT material** (rules, card text, scenario set-ups, board, terrain, unit and leader labels, cards, box art, figures cut from labels) stays © GMT Games, LLC and is used under GMT's Vassal terms. It may go into another C&C Vassal module only from that game's own GMT sources, never moved between games.
- **Everything else** (sounds, portraits, fonts, Community scenarios) keeps the terms in the module's `CREDITS.txt` and `SOUND_CREDITS.txt`.
- The source code is not in the `.vmod`. It is in the private git bundle that ships beside it (`src/<pkg>-src.bundle`; `git clone <bundle> <dir>` restores the whole history).

### The approach in one page
1. **The game is its action log.** A game is a scenario plus a list of encoded actions, each carrying its own dice and card draws. Saving, loading, logs, online play, undo, the computer player's lookahead, replays and videos are all the same thing: replaying that list. Nothing else is saved.
2. **Three layers, each usable without the next:** `engine` (rules, plain Java 11, no Vassal and no Swing; runs headless in tests and soaks), `ui` (Swing view, also runnable stand-alone without Vassal), `vassal` (the module class, a `GameComponent` plus `CommandEncoder` that sends the actions through Vassal, auto-log, dice service, reports).
3. **Core plus game.** `ccue.*` is shared by every UE module and never holds a game rule; game specifics reach it through hooks, interfaces or supplied text. Each design decision asks once: core, possibly core, or game-only? A "possibly core" piece is built game-side behind a seam with no game types in it, and moves to core when a second game needs it.
4. **Rules enforced, sourced and tested.** Every rule cites its rule-book section or ruling; `ScriptedRules`-style tests force the dice and check each rule; soaks play thousands of random games, check invariants after every action and require the replay to match.
5. **Old games replay as they were.** A change to how the rules play is a new-games option recorded at the start, so saved games and logs keep playing the way they were played.
6. **Fair play.** Dice and draws can come from the signed fairplay service; the engine never calls it, it only takes a seed. Local, forced and service dice are interchangeable.
7. **Nothing slow on the UI thread.** Replays, the computer player and video work run on workers; batch work uses all cores at low priority with a memory cap.
8. **No quality loss.** Images are only ever repacked losslessly (every pixel checked); sounds are never re-encoded without Mark's review.
9. **Every build is checked as a player gets it:** no source in the module, no JDK internals, every compiled class present, and the `.vmod` loaded under Vassal's own class loader with its front page and About opened.

### Reusing it in another C&C module (CCM, CCSB, Neptune, a new game)
1. Create the repo by the UE repo standard (cc-ue-core `docs/repo-standard.md`): `engine/src/<pkg>`, `engine/test`, `vassal/src/<pkg>/{ui,vassal}`, `harness/`, `tools/`, `module/`. Run cc-ue-core `tools/align-repo.sh` on it, then `tools/sync-core.sh <latest core tag>` to fill `core/`.
2. Start from the closest game's source (bundle beside its module): CCA for block wargames with ranged/close combat and Epic, CCN for formations, national rules, Tactician cards and Grand Battles. Rename the package and keep the structure.
3. Replace the game layer: the rules engine (`Game`, `Combat`, `Orders`, cards, scenario parser), using the core seams listed in "Where the game plugs into core" below.
4. Convert the scenarios from the game's existing Vassal module with a `tools/scen/` converter (both games have one: copy and adapt), and build `art/` from that module's images with `tools/build_art.py` (files copied unchanged; never committed).
5. Copy `tools/package.sh` and keep its checks; set the module name ("Commands & Colors: <Game> Ultimate Edition"), the Guest rules, and the Fair Play label (`Fair.SERVICE_MODULE`).
6. Port the tests first (`ScriptedRules`, `Soak`, `LoadCheck`): they are the specification a new rules engine has to meet.
7. Add the standards in order: core `docs/standards.md` lists them with the game that built each first.

### Reusing it in Vassal modules generally
The patterns below need nothing from Commands & Colors:
- **A whole game engine inside a Vassal module:** one custom `GameComponent` and `CommandEncoder` that carries the game as an action log (see the game's `vassal` package and core `ccue.vassal`), with Vassal's own save, log and server doing the transport.
- **Generic core services** (`ccue.vassal`, `ccue.ui`): issue and feedback reporting through a relay (`IssueReporter`, `ReportRelay`, `Feedback`, `TestReport`), the module-replaced warning (`ModuleReplaced`), signed dice (`DiceService` with `ccue.engine.Fair`), chat and log naming (`ChatLog`, `LogNames`), where the chat sits (`ChatPlace`, `ChatPlaceLink`: below, beside, its own window or the typing line only), a layout for each set of screens (`ScreenLayouts`: switched when a monitor is plugged in or unplugged), the games' folders in Documents (`LogFolders`: `C&C Ultimate Edition for Vassal/<game>`, moving the old per-module folder in), the password-leak scrub (`RosterScrub`), the log written in the background (`LogSaver`), the player's Discord status (`UeDiscordStatus` over `ccue.discord`: one shared "Vassal" Discord application, silent when Discord is absent), Quick setup and the privacy notice, the computer's own file chooser (`FilePicker`: the Mac's panel on a Mac), the hover magnifier, tours and window rules, and the thrown dice (`Dice3D`: true to size, the game's faces and art).
- **Cause before effect** (`ccue.show`): one queue for every step a game takes in, each applied only once the board has shown the one before (`StepQueue`), one "shown" signal for whatever waits on the board (`Shown.whenShown`), the beat recorder a game's check uses to find an effect shown before its cause (`Beats`), and the film clock (`Clock`).
- **Build and release tools:** `package.sh`'s checks (no source, no JDK internals via `jdk-check.sh`, class completeness, `LoadCheck` under Vassal's loader), `tools/images/lossless.py`, the delivery steps (write beside, check md5, rename over; keep the previous build), and this guide generator.
- **Data formats:** plain-text scenarios with a catalogue TSV, `.properties` translations, the results summary format (core `docs/results-format.md`), legacy `.vlog` writing (core `ccue.vlog`).

### For an AI picking this up
Read, in order: this guide; the game's `README.md`, `CLAUDE.md` and `docs/handover.md`; cc-ue-core `README.md`, `CLAUDE.md`, `docs/standards.md`, `docs/repo-standard.md`, `docs/workflow.md` and `docs/copyright.md`; then the class tables below to find the code. Build with `tools/dev_build.sh`, test with the classes under "Tests and harnesses", package with `tools/package.sh <version>`.
