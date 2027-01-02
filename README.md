# Commands & Colors: Neptune - Ultimate Edition

A fully rules-enforced VASSAL 3.8 module ("CCNep UE") for **Neptune**, Mark McGilchrist's galley-battle variant of Commands & Colors: Ancients. Forked from CCA UE 0.1.18; core from `cc-ue-core` (pinned in `core/SYNCED_FROM.txt`). Current build: `module/CHANGELOG.txt`. Rules: project doc `claude/neptune-ue-rules-spec.md` (section 17: Mark's rulings). Status and next steps: `docs/handover.md`.

## Layout
- `engine/` - `ccnepue.engine`: pure-Java 11 rules engine. A game = scenario + actions with their own dice and draws; saves, logs, online play and undo are replay.
  - `Types` (ships, die faces), `Card` (the 65-card deck), `Board` (sea terrain: HILL = island, SEACOAST = coast, BROKEN = shoal), `Moves`, `Orders`, `Combat`, `Game`.
  - The CCA Epic, Solo and AI code is inherited and dormant.
- `engine/src/ccnepue/scenarios/` - N01-N05 and `catalogue.tsv`, converted from the Neptune v5 module by `tools/scen/v5_to_ue.py`. They are Mark McGilchrist's and are not in this repository: `tools/get-scenarios.sh` fetches them from the private art repo (`module.json`, `tools/get-art.sh`) into this git-ignored folder, and the build and tests do that themselves when it is empty.
- `engine/test/` - `ScriptedRules` (Neptune rule checks with rule IDs) `Soak` (random games, invariants, replay must match; `-Dall=1` to include scenarios with TODOs) and `HiddenHandsTest` (hidden hands: two computers and a stand-in dealer must always agree).
- `vassal/` - `ccnepue.ui` (Swing view) and `ccnepue.vassal` (VASSAL integration).
- `harness/` - `CCNepHarness` (real VASSAL 3.8.1 under Xvfb (`tools/vassal-lib.sh`)).
- `tools/` - `build_art.py` (art/ from the v5 module, copied unchanged), `dev_build.sh`, `package.sh`, `scen/v5_to_ue.py`.
- `core/` - cc-ue-core at the pinned release; never edited here.
- `module/` - buildFile, moduledata, CHANGELOG, CREDITS, LICENSE.

## Build and test
```
python3 -I tools/build_art.py <unpacked CC_Neptune_v5.vmod> art
tools/dev_build.sh
javac --release 11 -cp "build/mod:$V/*" -d build/test $(find engine/test -name '*.java')
java -cp build/mod:build/test ccnepue.engine.ScriptedRules
java -Dall=1 -cp build/mod:build/test ccnepue.engine.Soak 200 engine/src/ccnepue/scenarios/N0*.txt
java -cp build/mod:build/test ccnepue.engine.HiddenHandsTest 10 3000 engine/src/ccnepue/scenarios/N0*.txt
tools/package.sh 0.0.x
```

## Rights
See `module/LICENSE.txt`: Neptune is (c) Mark McGilchrist; the CCA system and any GMT material (c) GMT Games, used under GMT's terms; the code is under two licences (see Licence below). Art is never stored in this repository.

## Licence
The code is under two licences ([LICENSE](LICENSE) says which files each covers):
- **The game's own code and data** (rules engine, computer opponent, Vassal interface, tests, build and tools; package `ccnepue`): the [Fan Module Source Licence 1.0](LICENSE-FAN-MODULE.md). Source-available, not open source: use, study and modify it only to play Neptune in Vassal or CyberBoard, free of charge; no ports to other platforms (by AI or otherwise), no reuse for other games, no commercial use. These files carry `SPDX-License-Identifier: LicenseRef-Fan-Module-1.0`. Versions published before 2 January 2027 were under the GNU LGPL 2.1 alone, and copies taken then keep that licence.
- **The shared UE core** (`core/`, packages `ccue.*`, and the other files in [core-files.txt](core-files.txt)): the GNU Lesser General Public License 2.1 ([LICENSE-LGPL-2.1.txt](LICENSE-LGPL-2.1.txt)), as Vassal itself.

Neither licence covers the art, Neptune's rules, cards and scenarios (Mark McGilchrist's), or any GMT Games material: they belong to their owners (see `module/LICENSE.txt`), and the art is not in this repository.

<!-- >>> cc-ue-core workflow (synced by cc-ue-core tools/align-repo.sh) -->
## Workflow
This repo follows the UE git workflow in `RiverWanderer-Vassal/cc-ue-core` `docs/workflow.md` (a branch and pull request per build or fix, squash-merged; tag `vX.Y.Z` and a GitHub Release per build) and the repo standard in `docs/repo-standard.md` there. Shared services: Fair Play (`docs/fair-play.md`), issue reporting (`docs/reporting.md`).
<!-- <<< cc-ue-core workflow -->
