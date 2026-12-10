# CCNep UE (Commands & Colors: Neptune Ultimate Edition): working notes for Claude

The fully rules-enforced VASSAL module `CCNeptuneUltimate.vmod` for Neptune, Mark McGilchrist's galley-battle variant of Commands & Colors: Ancients. Owner: Mark Benson. Private repo; art is never committed. Forked from `ccancients-ue` 0.1.18. Layout, build and tests: `README.md`; design notes and status: `docs/handover.md`. **Rules authority:** the project doc `claude/neptune-ue-rules-spec.md` (Mark's rulings in its section 17 override everything else in it); cite rule IDs (`NEP.R.x`, `NEP.Qn`, `NEP.Un`) in code and tests. Never guess a rule: ask Mark.

<!-- >>> cc-ue-core core section (synced by cc-ue-core tools/align-repo.sh; edit in core, not here) -->
## Core (cc-ue-core): read at the start of every session
This game shares a core with the other UE modules (`RiverWanderer-Vassal/cc-ue-core`, private). Before other work:
1. Attach `cc-ue-core` to the session, clone it beside this repo, and read its `CLAUDE.md`, `docs/CHANGES.md` and the working rule at the top of `docs/standards.md`.
2. **Pin and bump:** this game uses core only from `core/`, copied at a release tag by `tools/sync-core.sh <tag>` (`core/SYNCED_FROM.txt` names it), never core's `main`. If core has a newer tag, bump first: run `tools/sync-core.sh <newer tag>`, apply what `docs/CHANGES.md` asks of games, and run this game's full tests (ScriptedRules/Soak/harness, or EngineTest and the rest for CCN) before anything else.
3. **Working rule:** for every design decision ask "core, possibly core, or game-only?". Possibly core: build it here behind a seam with this game's types kept out of it, and add it to core's `docs/seeding.md` candidates (by PR on core). Never put this game's rules in core.
4. **Shared services follow core's rules:** secure dice in `docs/fair-play.md` (core's `Fair`/`DiceService`, this module's label in `Fair.SERVICE_MODULE`); bug reports in `docs/reporting.md` (to `cc-ue-issues` only, Help › "Report an issue (GitHub)…", `IssueReporter` with its `Host`).
5. **Workflow:** every change goes through a branch and pull request as set out in core's `docs/workflow.md`. **Claude merges its own pull requests** once their tests pass and GitHub reports no conflict; never another thread's, and never pushes to a branch after its PR is merged (workflow.md, "Who merges"). A release PR's description carries a line `Release: vX.Y.Z`, and the merge tags it (Claude cannot push tags); repo layout and names follow core's `docs/repo-standard.md`.
6. **Epic and multiplayer formats stay in this game;** core supplies only `SeatControl`, `TableNotes` and `GuideWindow`.
The core thread checks every game repo with `tools/game-pulse.sh`, so changes to shared files here are picked up there; say in the commit message when a change touches a shared or candidate file.
<!-- <<< cc-ue-core core section -->
