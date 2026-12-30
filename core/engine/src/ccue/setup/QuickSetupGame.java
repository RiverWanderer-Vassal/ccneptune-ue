package ccue.setup;

/**
 * What a game supplies to the Quick setup (docs/quick-setup.md): its current settings read back as a profile, and the
 * profile turned into its own preferences. Core asks only what the game can do; a game answers false for a choice it
 * does not have yet, and the page leaves that answer out.
 */
public interface QuickSetupGame {
  /** The player's settings now, as levels (the stored answers, or the game's preferences read back). */
  Profile current();
  /** Set the game's preferences from the profile. Called on the event thread; must be quick (set values only).
   *  Never touch VASSAL's global settings (mute, hover delay) or the log pointer flashes (core standard). */
  void apply(Profile p);
  /** Whether the game offers this way of drawing units (CCA has no Labels yet). */
  default boolean offers(Profile.Units u) { return true; }
  /** Whether the game has a Key moments sound level yet (until then the answer is left out). */
  default boolean offersKeyMoments() { return false; }
  /** False in the Guest build: there is no Start, so no Usual opponent page. */
  default boolean offersOpponent() { return true; }
  /** Whether the game has this solo system (CCN has no CDG Solo System yet; Normal is always there). */
  default boolean offers(Profile.SoloMode m) { return m == Profile.SoloMode.NORMAL; }
  /** The game's name for its earlier VASSAL module of this kind, as it reads after "I've played" (CCN: RULES_FREE "the
   *  v4 module", ASSISTED "the v5 module"); null when it has none. The play style page says which each style is closest
   *  to (TABLE: RULES_FREE; ADMIN: ASSISTED). */
  default String earlierModule(Profile.Earlier e) { return null; }
  /** Whether "Like the v4 module" starts chosen on the How would you like to play? page (Mark, 19 Dec 2026: "default to
   *  v4 if v4 standard module is found but no standard v5 module, but keep the recommendation on UE"). Asked only for a
   *  player who has not set the look before. The v4 answer is offered only when the game names its RULES_FREE module. */
  default boolean prefersV4Look() { return false; }
  /** Whether the game keeps a layout for each screen arrangement (ccue.ui.ScreenLayouts) and so asks Laptop or desktop. */
  default boolean offersScreen() { return false; }
  /** Whether the computer player is in this build (the Varrobot answer). */
  default boolean offersComputer() { return true; }
  /** Whether game results are sent yet (the tick shows only once the service runs). */
  default boolean offersResults() { return false; }
  /** The game's GMT boxes, the base game first, then the expansions, each by its name in the player's language; its
   *  index is the box's number in {@link Profile#owned}. Empty (the default): the boxes question is not asked. */
  default java.util.List<String> boxes() { return java.util.Collections.emptyList(); }
  /** The player's Discord account name when signed in (it is then the name shown in games, and the page shows it
   *  greyed instead of the name field); null when not signed in. */
  default String accountName() { return null; }
  /** Another UE module's Quick setup answers on this computer (Mark, 29 Dec 2026), with {@link Profile#sharedFrom} its
   *  name and {@link Profile#startFrom} whether this module's setup starts from them; null when there are none.
   *  {@code ccue.vassal.QuickSetupLink} answers it: a game need not. */
  default Profile suggested() { return null; }
  /** Whether the module has lessons (core v0.167.0; the 30 Dec 2026 review: Medieval and Samurai Battles promised "a
   *  short lesson before your first battle" with none to give). False: the setup's words point to Start here's first
   *  battle instead ({@code setup.experience.NEW.textNoLessons}, {@code setup.boxes.noteNoLessons}). */
  default boolean hasLessons() { return true; }
}
