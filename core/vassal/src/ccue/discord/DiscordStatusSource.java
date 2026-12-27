package ccue.discord;

/**
 * Works out what the player's Discord status should say, for one of the preference levels ("nothing", "game",
 * "battle", "everything"; never asked for "nothing"). The seam that keeps the transport generic: core's UE glue
 * ({@code ccue.vassal.UeDiscordStatus}) is one source, and the engine's generic status can be another, so a module can
 * later hand Vassal its own (handover from the Vassal project, 27 Nov 2026, "Keeping it portable to core Vassal").
 */
@FunctionalInterface
public interface DiscordStatusSource {
  /** @return the status to show at this level (never null) */
  DiscordActivity current(String level);
}
