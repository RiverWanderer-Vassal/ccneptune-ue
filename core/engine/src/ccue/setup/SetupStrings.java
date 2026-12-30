package ccue.setup;

import java.text.MessageFormat;
import java.util.*;
import java.util.function.BiFunction;

/**
 * The Quick setup's words in English: every key its pages use. A game copies them into its own translations
 * (tools/i18n), and {@link #t} falls back to these when the game has no text for a key yet (as ccue.table.TableStrings).
 */
public final class SetupStrings {
  private SetupStrings() {}
  public static final Map<String, String> EN;
  static {
    String[][] s = {
      { "setup.title", "Quick setup" },
      { "setup.welcome.step", "Welcome" },
      { "setup.welcome.head", "Let''s set the module up the way you like to play" },
      { "setup.welcome.text", "{0} short questions, about two minutes. Every answer can be changed later in " + Settings.name() + ", or by running Quick setup again from the Start Screen." },
      { "setup.welcome.skipNote", "Skip setup keeps the usual settings and goes to the Start Screen." },
      { "setup.welcome.shared", "Your answers from {0} are filled in where they fit this game. Check them as you go, or change any of them." },
      { "setup.welcome.useShared", "Use my answers from {0}" },
      { "setup.welcome.useShared.text", "Fills in the answers that mean the same in this game: how you like to play, what you see and hear, your names and your usual opponent." },
      { "setup.step", "Question {0} of {1}" },
      { "setup.back", "Back" }, { "setup.next", "Next" }, { "setup.start", "Start" }, { "setup.skip", "Skip setup" }, { "setup.apply", "Apply" },
      { "setup.aboutButton", "Quick setup…" },
      { "setup.aboutTip", "Answer a few questions to set the module up the way you like to play" },
      { "setup.default", "{0} ★" },

      { "setup.me.head", "Who are you?" },
      { "setup.me.name", "Name to show in games" },
      { "setup.me.nameNote", "From your Vassal name; Vassal''s own setting is not changed." },
      { "setup.me.nameFromDiscord", "From your Discord sign-in, the same on every computer. Sign out to use a name of your own." },
      { "setup.me.more", "Add my other names (optional)…" },
      { "setup.me.less", "Hide my other names" },
      { "setup.me.ccnNet", "commandsandcolors.net name" },
      { "setup.me.bgg", "BoardGameGeek name" },
      { "setup.me.vassalForum", "Vassal forum name" },
      { "setup.me.discord", "Discord name" },
      { "setup.me.idsNote", "Kept on this computer, also in " + Settings.name() + " › Game System. Sent only with a result or report you choose to send." },

      { "setup.experience.head", "Have you played Commands & Colors before?" },
      { "setup.experience.NEW", "New to it" }, { "setup.experience.NEW.text", "The Start Screen offers Learn first: a short lesson before your first battle." },
      { "setup.experience.NEW.textNoLessons", "The Start Screen offers Start here: a first battle against the computer, with a hint for each step." },
      { "setup.experience.BOARD_GAME", "I know the board game" }, { "setup.experience.BOARD_GAME.text", "Straight to the scenarios." },
      { "setup.experience.VASSAL", "I''ve played it on Vassal" }, { "setup.experience.VASSAL.text", "Straight to the scenarios; the Start Screen can be skipped at start-up." },
      { "setup.experience.RULES_FREE", "I''ve played on Vassal and prefer {0}" }, { "setup.experience.RULES_FREE.text", "Played both? Choose the one you like playing. The next pages start at the most hands-on level, with unit labels where the game has them." },
      { "setup.experience.ASSISTED", "I''ve played on Vassal and prefer {0}" }, { "setup.experience.ASSISTED.text", "Played both? Choose the one you like playing. The next pages start at the most hands-on level, where you click through each step the module works out." },

      { "setup.look.head", "How would you like to play?" },
      { "setup.look.UE", "Ultimate Edition" }, { "setup.look.UE.text", "The module does the admin: dice, hits and retreats worked out, full help on the board, dice thrown on the table, units as blocks." },
      { "setup.look.V4", "Like {0}" }, { "setup.look.V4.text", "At the board game's pace: you drag the pieces and give each command, a clean board, dice in the tray, units as counters, in the classic Vassal layout. The rules are still checked." },
      { "setup.look.CUSTOM", "Customise…" }, { "setup.look.CUSTOM.text", "Choose each part yourself on the next pages: play style, automation, board help, show and sound, and how the units are drawn." },
      { "setup.look.UE.slow", "The module does the admin: dice, hits and retreats worked out, full help on the board, units as blocks. Kept light for this computer: dice in the tray, no animation." },
      { "setup.field.look", "How to play" },
      { "setup.style.head", "How do you like to play?" },
      { "setup.style.ADMIN", "Let the module do the admin" }, { "setup.style.ADMIN.text", "It works out dice, hits, retreats and the bookkeeping, quickly and completely, and asks only for your decisions." },
      { "setup.style.TABLE", "At the board game''s pace" }, { "setup.style.TABLE.text", "You drag the pieces, give each command and do the sums, and talk it through in chat, as round a table. The rules are still checked." },
      { "setup.style.closest", "Closest to {0}." },

      { "setup.automation.head", "How much should the module do for you?" },
      { "setup.automation.HANDS_ON", "Hands on" }, { "setup.automation.HANDS_ON.text", "The rules are checked, but you take every discard and phase step yourself." },
      { "setup.automation.STANDARD", "Standard" }, { "setup.automation.STANDARD.text", "The usual: the steps with only one answer are taken for you, and you are asked when a step would waste orders." },
      { "setup.automation.FULL", "Full auto" }, { "setup.automation.FULL.text", "As Standard, and a phase ends by itself when nothing is left to do; double-click asks before ending a phase that cannot be taken back. Battle back is always yours to choose." },

      { "setup.help.head", "How much help on the board?" },
      { "setup.help.FULL", "Full" }, { "setup.help.FULL.text", "Rings on units that can act, dice counts on targets, Stop and No Battle signs, arrows, full pop-ups when you hover." },
      { "setup.help.LIGHT", "Light" }, { "setup.help.LIGHT.text", "Rings and dice counts only; the pop-ups when you hover show a summary." },
      { "setup.help.CLEAN", "Clean board" }, { "setup.help.CLEAN.text", "No hints and no pop-ups: the board as on the table." },

      { "setup.show.head", "How much show?" },
      { "setup.show.CINEMATIC", "Cinematic" }, { "setup.show.CINEMATIC.text", "Dice thrown onto the table with the deciding dice ringed, combat animation, moves animated hex by hex." },
      { "setup.show.STANDARD", "Standard" }, { "setup.show.STANDARD.text", "The usual: dice on the table, combat animation, moves animated." },
      { "setup.show.BRISK", "Brisk" }, { "setup.show.BRISK.text", "Light on any computer: dice roll in the tray, results appear at once with no combat animation, and each unit is placed straight on its new hex." },
      { "setup.sound", "Sound:" },
      { "setup.sound.ON", "On" }, { "setup.sound.KEY_MOMENTS", "Key moments" }, { "setup.sound.OFF", "Off" },
      { "setup.sound.KEY_MOMENTS.tip", "Only the dice, hits, a Leader lost and victory" },

      { "setup.units.head", "How would you like the units drawn?" },
      { "setup.units.BLOCKS", "Blocks" }, { "setup.units.BLOCKS.text", "Wooden blocks with the unit''s label, as in the box." },
      { "setup.units.FIGURES", "Figures" }, { "setup.units.FIGURES.text", "Painted soldiers, horses and guns stand in each hex in place of the blocks." },
      { "setup.units.LABELS", "Labels" }, { "setup.units.LABELS.text", "Blocks with a tag above them, as in the v4 module." },

      { "setup.screen.head", "Where do you usually play?" },
      { "setup.screen.LAPTOP", "On a laptop" }, { "setup.screen.LAPTOP.text", "One screen: everything in the one window, the chat in a strip below the battlefield." },
      { "setup.screen.DESKTOP", "At a desk, on a big screen or two" }, { "setup.screen.DESKTOP.text", "The chat beside the battlefield, with room to put the battlefield in a window of its own." },
      { "setup.screen.note", "The module keeps a layout for each set of screens it sees and switches when you plug in or unplug a monitor: arrange things once on each and they come back that way." },

      { "setup.opponent.head", "Who do you usually play against?" },
      { "setup.opponent.ONLINE", "A person online" }, { "setup.opponent.ONLINE.text", "New games open on Online." },
      { "setup.opponent.EMAIL", "A person by email" }, { "setup.opponent.EMAIL.text", "New games open on By email." },
      { "setup.opponent.COMPUTER", "The computer (Varrobot)" }, { "setup.opponent.COMPUTER.text", "New games open with Varrobot on the other side." },
      { "setup.opponent.SOLO", "Myself, both sides" }, { "setup.opponent.SOLO.text", "New games open as Solo." },

      { "setup.solo", "Solo play:" },
      { "setup.solo.NORMAL", "Normal (open hands)" }, { "setup.solo.POWER_OF_THREE", "Power of Three (Richard Borg)" }, { "setup.solo.CDG", "CDG Solo System (GMT)" },
      { "setup.solo.tip", "How you handle the two hands when you play both sides" },
      { "setup.share.head", "What may the module send?" },
      { "setup.share.test", "Test reports" },
      { "setup.share.test.text", "At the end of a test game, its logs and your comments go to the module''s author. The files stay private." },
      { "setup.share.results", "Game results" },
      { "setup.share.results.text", "The scenario, sides and score of each finished game, for the ladder and statistics." },
      { "setup.share.resultsName", "Put my commandsandcolors.net name on my results" },

      { "setup.boxes.head", "Which of these boxes do you own?" },
      { "setup.boxes.text", "GMT Games asks that at least one player in each game owns the boxes the battle uses. Battles against the computer, and battles you play on your own, are open when you own their boxes. Playing a person, either player''s copy is enough." },
      { "setup.boxes.note", "Kept on this computer only. Change it any time with Quick setup… on the Start Screen. Lessons are open to everyone." },
      { "setup.boxes.noteNoLessons", "Kept on this computer only. Change it any time with Quick setup… on the Start Screen." },
      { "setup.boxes.step", "One new question" },
      { "setup.boxes.title", "Your GMT boxes" },
      { "setup.boxes.save", "Save" },
      { "setup.field.owned", "Boxes you own" }, { "setup.field.ownedAsked", "Boxes asked" },

      { "setup.summary.step", "Your setup" },
      { "setup.summary.head", "Ready to apply" },
      { "setup.summary.none", "Nothing to change: these are your settings already." },
      { "setup.summary.changes", "Apply changes only the lines below." },
      { "setup.summary.foot", "Change any of it later in " + Settings.name() + ", or run this again from the Start Screen." },
      { "setup.field.experience", "Experience" }, { "setup.field.earlier", "Earlier module" }, { "setup.field.style", "Play style" }, { "setup.field.automation", "Automation" }, { "setup.field.help", "Board help" },
      { "setup.field.show", "Show" }, { "setup.field.sound", "Sound" }, { "setup.field.units", "Units" }, { "setup.field.screen", "Where you play" }, { "setup.field.opponent", "Usual opponent" }, { "setup.field.soloMode", "Solo play" },
      { "setup.field.displayName", "Name in games" }, { "setup.field.ccnNet", "commandsandcolors.net" }, { "setup.field.bgg", "BoardGameGeek" },
      { "setup.field.vassalForum", "Vassal forum" }, { "setup.field.discord", "Discord" },
      { "setup.field.testReports", "Test reports" }, { "setup.field.results", "Game results" }, { "setup.field.resultsName", "Name on results" },
      { "setup.yes", "Yes" }, { "setup.no", "No" }, { "setup.blank", "(none)" }, { "setup.vassalName", "(your Vassal name)" },
      { "setup.pref.tab", "Game System" },
    };
    Map<String, String> m = new LinkedHashMap<>(); for (String[] x : s) m.put(x[0], x[1]);
    EN = Collections.unmodifiableMap(m);
  }
  /** The game's text for a key, else the English here (a lookup that answers the key itself counts as none). */
  public static String t(BiFunction<String, Object[], String> game, String key, Object... args) {
    String g = null; try { g = game == null ? null : game.apply(key, args); } catch (RuntimeException e) { /* none */ }
    if (g != null && !g.isEmpty() && !g.equals(key)) return g;
    String en = EN.get(key); if (en == null) return key;
    return new MessageFormat(en, Locale.ENGLISH).format(args);
  }
}
