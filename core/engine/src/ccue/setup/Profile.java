package ccue.setup;

import java.util.*;

/**
 * A player's Quick setup answers (docs/quick-setup.md; Mark, 22 Nov 2026): the play-style levels, the names he goes by
 * and what he agrees to share. Core holds only these levels; each game turns them into its own preferences
 * ({@link QuickSetupGame#apply}), so no game rule lives here. {@link #DEFAULTS} is today's defaults in every game: a
 * player who presses Next all the way through changes nothing.
 */
public final class Profile {
  public enum Experience { NEW, BOARD_GAME, VASSAL }
  /** Which of the game's earlier VASSAL modules the player knows, when Experience is VASSAL (Mark, 24 Nov 2026: split
   *  "I've played it on VASSAL" into v4 and v5). RULES_FREE: the older module with no rules checks (CCN v4); ASSISTED: the
   *  newer one that works results out (CCN v5). The game names them ({@link QuickSetupGame#earlierModule}). */
  public enum Earlier { ANY, RULES_FREE, ASSISTED }
  /** How the player likes to play (Mark, 24 Nov 2026): ADMIN, the module does the admin (dice, hits, retreats,
   *  bookkeeping) and asks only for decisions; TABLE, the board game's pace: the player drags the pieces and gives each
   *  command, with the rules still checked ("Not pure manual no. but drag and drop and commands etc, as long as rules are
   *  not broken"). TABLE starts at the most hands-on level. */
  public enum Style { ADMIN, TABLE }
  /** How would you like to play? (Mark, 19 Dec 2026: "how many set up stages might be saved by combining all \"v4\"
   *  options and having the others combined for the (default) UE settings? with a customise option"): one page in place
   *  of the play style, automation, board help, show and sound, and units pages. UE ★ and V4 set them all
   *  ({@link #lookPreset}); CUSTOM shows those five pages. */
  public enum Look { V4, UE, CUSTOM }
  /** No Manual (rules off) level (Mark, 22 Nov 2026): Manual stays a choice made in a game. Three levels (Mark, 19 Dec
   *  2026, of Standard and Assisted: "I not sure that Standard and Assisted are much different", then "drop it"): Assisted
   *  is gone, and a stored ASSISTED reads as FULL. */
  public enum Automation { HANDS_ON, STANDARD, FULL }
  /* One order on every page (Mark, 19 Dec 2026, "we should probably have a consistent ordering", then "yes" to closest to
   * the board game first, most help last): the pages show these answers in this order, as Automation's. */
  public enum BoardHelp { CLEAN, LIGHT, FULL }
  // Units: the plainest first (Mark, 19 Dec 2026: "v4 is the most retrograde")
  /** No "None" answer (Mark, 19 Dec 2026, "then what is the point on none"): Brisk is light, with no animation that light
   *  graphics turns off, so it is the slow computer's answer. A stored NONE reads as BRISK. */
  public enum Show { BRISK, STANDARD, CINEMATIC }
  public enum Sound { OFF, KEY_MOMENTS, ON }
  public enum Units { LABELS, BLOCKS, FIGURES }
  public enum Opponent { ONLINE, EMAIL, COMPUTER, SOLO }
  /** How a solo player handles the two hands (Mark, 24 Nov 2026): open hands, Richard Borg's Power of Three, GMT's CDG Solo System. */
  public enum SoloMode { NORMAL, POWER_OF_THREE, CDG }
  /** Where the player usually plays (Mark, 26 Nov 2026: "help folks get their preferred laptop and desktop configs auto
   *  setup on start"): the layout a screen arrangement starts from the first time the module sees it (ccue.ui.ScreenLayouts).
   *  LAPTOP is today's layout (the 13-inch benchmark); DESKTOP gives a big screen, or two, more room. */
  public enum Screen { LAPTOP, DESKTOP }

  public Experience experience = Experience.BOARD_GAME;
  public Earlier earlier = Earlier.ANY;
  public Style style = Style.ADMIN;
  public Look look = Look.UE;
  /** Whether the look was read from a stored answer (a player who set it before; an older module stored none). */
  public transient boolean lookStored;
  public Automation automation = Automation.STANDARD;
  public BoardHelp help = BoardHelp.FULL;
  public Show show = Show.STANDARD;
  public Sound sound = Sound.ON;
  public Units units = Units.BLOCKS;
  public Opponent opponent = Opponent.ONLINE;
  /** The solo system new solo games start with (asked when the usual opponent is Myself). */
  public SoloMode soloMode = SoloMode.NORMAL;
  public Screen screen = Screen.LAPTOP;
  /** The name shown in games (a module preference: VASSAL's own name setting is never changed). Empty: the VASSAL name. */
  public String displayName = "";
  /** Public user names, optional, kept on this computer; sent only with a result or report the player chooses to send.
   *  Never VASSAL's user id, which is the password. */
  public String ccnNet = "", bgg = "", vassalForum = "", discord = "";
  /** Sharing (docs/privacy.md): test reports; game results when that service starts; the C&C.net name on results. */
  public boolean testReports = true, results = false, resultsName = false;

  /** The game's GMT boxes the player owns, by the game's numbers (0 the base game, then its expansions; Mark, 24 Dec
   *  2026: "Gmt requir[e] a player to have the game", "How about a setup question in which expansions they own?"). The
   *  game uses it to keep battles against the computer and solo battles to the boxes the player owns; online, one owner
   *  at the table is enough. Kept on this computer only. */
  public SortedSet<Integer> owned = new TreeSet<>();
  /** Whether the player has answered the boxes question (a player from before v0.114.0 is asked it once on its own). */
  public boolean ownedAsked;

  public static final Profile DEFAULTS = new Profile();

  /** Another UE module's answers only (Mark, 29 Dec 2026: "use another ccue module's entries as a default, where
   *  equivalent"): that module's name as the player knows it, and whether this module's setup starts from them (it has
   *  no answers of its own yet) or only offers them on its Welcome page. Never stored. */
  public transient String sharedFrom;
  public transient boolean startFrom;

  /** Takes the answers from another UE module that mean the same in this game ({@code game} says what it offers): the
   *  look and its five answers, where you play, the usual opponent and solo system, the names (only those not filled in
   *  here) and what may be sent. Never the Experience answer, the earlier module or the boxes owned: those are about the
   *  other game. */
  public void takeShared(Profile o, QuickSetupGame game) {
    if (o == null) return;
    if (o.lookStored) { look = o.look; lookStored = true; }
    style = o.style; automation = o.automation; help = o.help; show = o.show; sound = o.sound;
    if (sound == Sound.KEY_MOMENTS && !game.offersKeyMoments()) sound = Sound.ON;
    if (game.offers(o.units)) units = o.units;
    if (game.offersScreen()) screen = o.screen;
    if (game.offersOpponent() && (o.opponent != Opponent.COMPUTER || game.offersComputer())) opponent = o.opponent;
    if (game.offers(o.soloMode)) soloMode = o.soloMode;
    if (displayName.isEmpty()) displayName = o.displayName;
    if (ccnNet.isEmpty()) ccnNet = o.ccnNet;
    if (bgg.isEmpty()) bgg = o.bgg;
    if (vassalForum.isEmpty()) vassalForum = o.vassalForum;
    testReports = o.testReports;
    if (game.offersResults()) { results = o.results; resultsName = o.resultsName; }
  }

  public Profile copy() { return decode(encode()); }

  /** The answers a look sets (UE ★: the module does the admin, Standard, full board help, the usual show (Brisk on a slow
   *  computer), sound on, blocks; V4: the board game's pace, Hands on, a clean board, Brisk, sound on, v4 counters where
   *  the game has them). CUSTOM changes nothing. */
  public void lookPreset(Look l, boolean slow, java.util.function.Predicate<Units> offers) {
    look = l;
    switch (l) {
      case UE: style = Style.ADMIN; automation = Automation.STANDARD; help = BoardHelp.FULL; show = slow ? Show.BRISK : Show.STANDARD; sound = Sound.ON; units = Units.BLOCKS; break;
      case V4: style = Style.TABLE; automation = Automation.HANDS_ON; help = BoardHelp.CLEAN; show = Show.BRISK; sound = Sound.ON; units = offers.test(Units.LABELS) ? Units.LABELS : Units.BLOCKS; break;
      default: break;
    }
  }
  /** Which look these answers are: UE or V4 when they are that look's answers exactly, else CUSTOM. On a slow computer
   *  every Show answer plays as Brisk (light graphics turns the rest off), so Show is read as Brisk there. */
  public Look lookOf(boolean slow, java.util.function.Predicate<Units> offers) {
    Show show = slow ? Show.BRISK : this.show;
    for (Look l : new Look[] { Look.UE, Look.V4 }) {
      Profile t = copy(); t.lookPreset(l, slow, offers);
      if (t.style == style && t.automation == automation && t.help == help && t.show == show && t.sound == sound && t.units == units) return l;
    }
    return Look.CUSTOM;
  }

  /** The fields in a fixed order, for storing, comparing and the summary page. */
  public static final List<String> FIELDS = Collections.unmodifiableList(Arrays.asList(
      "experience", "earlier", "look", "style", "automation", "help", "show", "sound", "units", "screen", "opponent", "soloMode",
      "displayName", "ccnNet", "bgg", "vassalForum", "discord", "testReports", "results", "resultsName", "owned", "ownedAsked"));

  public String get(String f) {
    switch (f) {
      case "experience": return experience.name(); case "earlier": return earlier.name(); case "style": return style.name(); case "look": return look.name(); case "automation": return automation.name(); case "help": return help.name();
      case "show": return show.name(); case "sound": return sound.name(); case "units": return units.name(); case "screen": return screen.name(); case "opponent": return opponent.name(); case "soloMode": return soloMode.name();
      case "displayName": return displayName; case "ccnNet": return ccnNet; case "bgg": return bgg; case "vassalForum": return vassalForum; case "discord": return discord;
      case "testReports": return String.valueOf(testReports); case "results": return String.valueOf(results); case "resultsName": return String.valueOf(resultsName);
      case "owned": { StringBuilder b = new StringBuilder(); for (Integer i : owned) { if (b.length() > 0) b.append(','); b.append(i); } return b.toString(); }
      case "ownedAsked": return String.valueOf(ownedAsked);
      default: throw new IllegalArgumentException(f);
    }
  }
  /** Sets a field from its stored text; an unknown field or value is ignored (a newer or older module's setting). */
  public void set(String f, String v) {
    if (v == null) return;
    try {
      switch (f) {
        case "experience": experience = Experience.valueOf(v); break; case "earlier": earlier = Earlier.valueOf(v); break; case "style": style = Style.valueOf(v); break; case "look": look = Look.valueOf(v); lookStored = true; break; case "automation": automation = "ASSISTED".equals(v) ? Automation.FULL : Automation.valueOf(v); break;
        case "help": help = BoardHelp.valueOf(v); break; case "show": show = "NONE".equals(v) ? Show.BRISK : Show.valueOf(v); break; case "sound": sound = Sound.valueOf(v); break;
        case "units": units = Units.valueOf(v); break; case "screen": screen = Screen.valueOf(v); break; case "opponent": opponent = Opponent.valueOf(v); break;
        case "soloMode": soloMode = SoloMode.valueOf(v); break;
        case "displayName": displayName = v.trim(); break; case "ccnNet": ccnNet = v.trim(); break; case "bgg": bgg = v.trim(); break;
        case "vassalForum": vassalForum = v.trim(); break; case "discord": discord = v.trim(); break;
        case "testReports": testReports = Boolean.parseBoolean(v); break; case "results": results = Boolean.parseBoolean(v); break;
        case "resultsName": resultsName = Boolean.parseBoolean(v); break;
        case "owned": { SortedSet<Integer> o = new TreeSet<>(); for (String x : v.split(",")) { x = x.trim(); if (x.matches("\\d{1,3}")) o.add(Integer.parseInt(x)); } owned = o; break; }
        case "ownedAsked": ownedAsked = Boolean.parseBoolean(v); break;
        default: break;
      }
    } catch (IllegalArgumentException e) { /* a value this version does not know: keep the default */ }
  }

  /** One line for a hidden preference: {@code field=value} pairs joined by {@code ;}, values %-escaped. */
  public String encode() {
    StringBuilder b = new StringBuilder();
    for (String f : FIELDS) { if (b.length() > 0) b.append(';'); b.append(f).append('=').append(esc(get(f))); }
    return b.toString();
  }
  public static Profile decode(String s) {
    Profile p = new Profile();
    if (s == null) return p;
    for (String part : s.split(";")) { int i = part.indexOf('='); if (i > 0) p.set(part.substring(0, i), unesc(part.substring(i + 1))); }
    return p;
  }
  /** The fields whose values differ from {@code before}: what Apply changes (the summary lists only these). */
  public List<String> changedFrom(Profile before) {
    List<String> out = new ArrayList<>();
    for (String f : FIELDS) if (!get(f).equals(before.get(f))) out.add(f);
    return out;
  }
  static String esc(String v) { return v.replace("%", "%25").replace(";", "%3B").replace("=", "%3D").replace("\n", " "); }
  static String unesc(String v) { return v.replace("%3D", "=").replace("%3B", ";").replace("%25", "%"); }
  @Override public boolean equals(Object o) { return o instanceof Profile && ((Profile) o).encode().equals(encode()); }
  @Override public int hashCode() { return encode().hashCode(); }
  @Override public String toString() { return encode(); }
}
