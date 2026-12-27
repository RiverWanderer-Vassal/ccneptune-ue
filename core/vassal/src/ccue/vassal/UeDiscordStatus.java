package ccue.vassal;

import ccue.discord.DiscordActivity;
import ccue.discord.DiscordPresence;
import ccue.discord.DiscordStatusSource;
import ccue.ui.Strings;
import VASSAL.Info;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.command.Command;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The player's Discord status for a UE module (docs/standards.md, "Discord status"; Mark, 27 Nov 2026): "Playing
 * Vassal", then "C&C Napoleonics · Ligny (1815)" and "Solo · Turn 6", the game's box art with the Vassal logo as its
 * badge, and the buttons Get the module and Find a game.
 *
 * <p>Built module-side while the Vassal engine change waits (handover from the Vassal project, 27 Nov 2026). The
 * transport ({@code ccue.discord}) is the engine branch's {@code VASSAL.tools.discord} with only the package changed;
 * this class is the UE glue: the preference, the game hooks and the lines. One shared Discord application, "Vassal";
 * each module has its own art asset in it ({@code ccn}, {@code cca}...).
 *
 * <pre>  UeDiscordStatus.Config c = new UeDiscordStatus.Config();
 *  c.name = "C&C Napoleonics"; c.discordAsset = "ccn"; c.libraryProject = "...";
 *  c.prefsTab = PREFS_TAB; c.strings = I18n::t; c.game = () -> ...;
 *  UeDiscordStatus.start(c);          // once, from addTo
 *  UeDiscordStatus.changed();         // when the scenario, turn or score changes</pre>
 *
 * <p>Rules: the Player only (never the Editor); never {@code getUserId()} (it is the player's password: other players'
 * names come from the server room); the window last brought to the front wins when several modules are open; failures
 * are silent; {@code -DVASSAL.discord=false} turns it off; on Java before 16 there is simply no status.
 */
public final class UeDiscordStatus implements GameComponent {
  /** Vassal's Discord application, "Vassal" (Mark's account for now). The ID is public. */
  public static final String APPLICATION_ID = "1575791165649715240";
  /** The Vassal logo in the application's Rich Presence art assets. */
  public static final String VASSAL_IMAGE = "vassal";

  /** The module preference, with the engine branch's key and levels. */
  public static final String PREF_KEY = "DiscordStatus";
  public static final String LEVEL_NOTHING = "nothing", LEVEL_GAME = "game", LEVEL_BATTLE = "battle", LEVEL_EVERYTHING = "everything";
  static final String[] LEVELS = { LEVEL_NOTHING, LEVEL_GAME, LEVEL_BATTLE, LEVEL_EVERYTHING };
  public static final String SYSTEM_PROPERTY = "VASSAL.discord";

  public static final String LIBRARY_BASE = "https://vassalengine.org/library";
  private static final Pattern VALID_SLUG = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,127}");
  private static final int REFRESH_MILLIS = 15_000;

  /** What the game knows. Called on the event thread. */
  public interface Game {
    /** The battle open now ("Ligny (1815)"), or null at the Start Screen and the scenario browser. */
    String scenario();
    /** "Turn 6", or the banner score ("French 3 – 2"); null for none. Shown from the battle level up. */
    default String progress() { return null; }
    /** The computer player's name ("Bernabot") when the player is up against it, else null. */
    default String bot() { return null; }
    /** True while the game plays back a log of its own (Vassal's own log playback is seen without this). */
    default boolean reviewing() { return false; }
    /** The art asset key for the battle open now, in place of the module's own ({@code discordAsset}): CCN shows the box
     *  the scenario comes from (Mark, 27 Nov 2026). Null for the module's own. Shown from the battle level up. */
    default String picture() { return null; }
    /** The hover text for {@link #picture()} (the box's name), or null for the module's name and version. */
    default String pictureText() { return null; }
  }

  /** The C&C Discord, for Find a game (Mark, 27 Nov 2026). Every module's default; null in a Config hides the button. */
  public static final String FIND_A_GAME = "https://discord.gg/9eVFda3zUn";
  /** The public releases of the UE modules (the Guest builds; standards, "Update this module"). */
  public static final String RELEASES = "https://github.com/RiverWanderer-Vassal/vassal-module-issues/releases";
  /** The releases page showing only this game's (tags {@code <key>-v<version>}, e.g. "ccn"), newest first. */
  public static String releasesPage(String key) {
    return key == null || !key.matches("[a-z0-9_]{1,32}") ? null : RELEASES + "?q=" + key + "-v&expanded=true";
  }

  /** What the module supplies. The three names are the future Module fields of the engine work. */
  public static final class Config {
    /** The game's short name, shown first on line 2: "C&C Napoleonics". Default: the module's name. */
    public String name;
    /** The module's art asset key in the Vassal application ({@code discordAsset}): "ccn". */
    public String discordAsset;
    /** An https picture used when there is no asset ({@code discordImage}). */
    public String discordImage;
    /** The Vassal library project slug ({@code libraryProject}): adds Get the module. */
    public String libraryProject;
    /** Where to get the module, an https page that wins over {@code libraryProject} (Mark, 27 Nov 2026: "Guest modules
     *  need to be delivered from their release page in the public issues repo"): see {@link #releasesPage}. */
    public String moduleUrl;
    /** The C&C Discord hub (or a Find a game post): adds Find a game. */
    public String findGameUrl = FIND_A_GAME;
    /** Unused since v0.90.0 (the "Show on my Discord status" choice went; Mark, 8 Dec 2026). Kept so games still compile. */
    public String prefsTab;
    /** The game's translations (I18n::t); English below is used where they have no text. */
    public Strings strings;
    /** The game's facts. */
    public Game game;
    /** Optional: the game's own lines instead of the ones below. */
    public DiscordStatusSource source;
  }

  /** English words; games translate the same keys. */
  public static final Map<String, String> EN;
  static {
    Map<String, String> m = new HashMap<>();
    m.put("discord.pref", "Show on my Discord status");
    m.put("discord.level.nothing", "Nothing");
    m.put("discord.level.game", "The game only");
    m.put("discord.level.battle", "The game and the battle");
    m.put("discord.level.everything", "Everything, including other players’ names");
    m.put("discord.choosing", "Choosing a scenario");
    m.put("discord.solo", "Solo");
    m.put("discord.vsBot", "vs {0}");
    m.put("discord.online", "Online");
    m.put("discord.onlinePlayers", "Online · {0} players");
    m.put("discord.onlineVs", "Online vs {0}");
    m.put("discord.reviewing", "Reviewing a log");
    m.put("discord.vassal", "Vassal {0}");
    m.put("discord.getModule", "Get the module");
    m.put("discord.findGame", "Find a game");
    EN = Collections.unmodifiableMap(m);
  }

  private static UeDiscordStatus running;

  private final Config config;
  private final GameModule module;
  private String stored;
  private String[] labels;
  private DiscordPresence presence;
  private final long moduleStart = System.currentTimeMillis() / 1000;
  private long gameStart;
  private String lastScenario;

  /**
   * Starts the status for this module, once. Does nothing in the Editor, with {@code -DVASSAL.discord=false}, or if
   * anything about Vassal or Java is missing.
   */
  public static void start(Config config) {
    if ("false".equalsIgnoreCase(System.getProperty(SYSTEM_PROPERTY)) || running != null || config == null) return;
    try {
      GameModule gm = GameModule.getGameModule();
      if (gm == null || gm.isEditorOpen()) return;
      running = new UeDiscordStatus(config, gm);
    }
    catch (RuntimeException | LinkageError e) {
      running = null;
    }
  }

  /** Something the status shows has changed (scenario, turn, score, a log opened): works it out again. Any thread. */
  public static void changed() {
    UeDiscordStatus s = running;
    if (s == null) return;
    if (SwingUtilities.isEventDispatchThread()) s.refresh(false);
    else SwingUtilities.invokeLater(() -> s.refresh(false));
  }

  /** Clears the status and stops (the module is closing). */
  public static void stop() {
    UeDiscordStatus s = running;
    running = null;
    if (s != null && s.presence != null) { s.presence.clear(); s.presence.stop(); }
  }

  private UeDiscordStatus(Config config, GameModule gm) {
    this.config = config;
    this.module = gm;
    labels = new String[LEVELS.length];
    for (int i = 0; i < LEVELS.length; i++) labels[i] = t(config.strings, "discord.level." + LEVELS[i]);
    // No "Show on my Discord status" choice any more (Mark, 8 Dec 2026: "drop this option - just playing status and
    // scenario name"): the status is always the game, the scenario and Solo / Online. A player who had chosen Nothing
    // keeps it (read from the stored preferences, never written).
    try { stored = gm.getPrefs().getStoredValue(PREF_KEY); } catch (RuntimeException e) { stored = null; }
    gm.getGameState().addGameComponent(this);
    JFrame frame = gm.getPlayerWindow();
    if (frame != null) frame.addWindowListener(new WindowAdapter() {
      @Override public void windowActivated(WindowEvent e) { refresh(true); }
    });
    // picks up what nothing tells us about, such as players joining the room
    Timer timer = new Timer(REFRESH_MILLIS, e -> refresh(false));
    timer.setRepeats(true);
    timer.start();
    refresh(false);
  }

  @Override public void setup(boolean gameStarting) { refresh(false); }
  @Override public Command getRestoreCommand() { return null; }

  /** The stored level as one of LEVELS (a label in any language, or the level itself). */
  String level() { return fixedLevel(levelOf(stored, labels)); }
  /** Nothing stays Nothing; every other choice is now the one status (game, scenario, Solo / Online). */
  static String fixedLevel(String chosen) { return LEVEL_NOTHING.equals(chosen) ? LEVEL_NOTHING : LEVEL_BATTLE; }

  static String levelOf(String v, String[] labels) {
    if (v == null || v.isEmpty()) return LEVEL_BATTLE;
    for (int i = 0; i < LEVELS.length; i++) if (LEVELS[i].equalsIgnoreCase(v) || (labels != null && labels[i].equals(v))) return LEVELS[i];
    for (int i = 0; i < LEVELS.length; i++) if (EN.get("discord.level." + LEVELS[i]).equals(v)) return LEVELS[i];
    return LEVEL_BATTLE;
  }

  private void refresh(boolean reassert) {
    try {
      String level = level();
      if (LEVEL_NOTHING.equals(level)) {
        if (presence != null) { presence.clear(); presence.stop(); presence = null; }
        return;
      }
      DiscordActivity a = config.source != null ? config.source.current(level) : facts(level).toActivity(config.strings);
      if (presence == null) presence = new DiscordPresence(APPLICATION_ID);
      if (reassert) presence.reassert(a); else presence.set(a);
    }
    catch (RuntimeException | LinkageError e) {
      // never trouble the player with the status
    }
  }

  private Facts facts(String level) {
    Facts f = new Facts();
    f.level = level;
    f.name = config.name != null ? config.name : module.getLocalizedGameName();
    f.version = module.getGameVersion();
    f.vassalVersion = Info.getVersion();
    f.asset = config.discordAsset;
    f.image = config.discordImage;
    f.libraryProject = config.libraryProject;
    f.moduleUrl = config.moduleUrl;
    f.findGameUrl = config.findGameUrl;
    Game g = config.game;
    f.scenario = g == null ? null : g.scenario();
    f.progress = null;   // no turn or score: just the playing status and the scenario (Mark, 8 Dec 2026)
    f.bot = g == null ? null : g.bot();
    f.battleAsset = g == null || f.scenario == null ? null : g.picture();
    f.battleAssetText = f.battleAsset == null ? null : g.pictureText();
    f.reviewing = (g != null && g.reviewing()) || module.getGameFileMode() == GameModule.GameFileMode.REPLAYING_GAME;
    f.online = module.isMultiplayerConnected();
    f.otherPlayers = otherPlayers();
    if (f.scenario != null && !f.scenario.equals(lastScenario)) gameStart = System.currentTimeMillis() / 1000;
    lastScenario = f.scenario;
    f.start = f.scenario != null ? gameStart : moduleStart;
    return f;
  }

  /** The other players' names in our server room, or null when not in one. Never getUserId(). */
  private List<String> otherPlayers() {
    if (!(module.getServer() instanceof ChatServerConnection)) return null;
    ChatServerConnection server = (ChatServerConnection) module.getServer();
    if (!server.isConnected()) return null;
    Room room = server.getRoom();
    if (room == null) return null;
    Player me = server.getUserInfo();
    List<String> names = new ArrayList<>();
    for (Player p : room.getPlayerList()) if (me == null || !p.equals(me)) names.add(p.getName());
    return names;
  }

  /** The library page for a project slug, or null. Every library address is built here. */
  public static String libraryPage(String slug) {
    if (slug == null || !VALID_SLUG.matcher(slug).matches()) return null;
    return LIBRARY_BASE + "/projects/" + URLEncoder.encode(slug, StandardCharsets.UTF_8);
  }

  static String t(Strings s, String key, Object... args) {
    String g = null;
    try { g = s == null ? null : s.t(key, args); } catch (RuntimeException e) { /* none */ }
    if (g != null && !g.isEmpty() && !g.equals(key)) return g;
    String en = EN.get(key);
    return en == null ? key : new MessageFormat(en, Locale.ENGLISH).format(args);
  }

  /** Everything the status is made from, apart from Vassal, so the lines can be tested on their own. */
  static final class Facts {
    String level = LEVEL_BATTLE;
    String name, version, vassalVersion;
    String asset, image, libraryProject, moduleUrl, findGameUrl;
    String scenario, progress, bot, battleAsset, battleAssetText;
    boolean reviewing, online;
    List<String> otherPlayers;
    long start;

    DiscordActivity toActivity(Strings s) {
      boolean battle = LEVEL_BATTLE.equals(level) || LEVEL_EVERYTHING.equals(level);
      boolean everything = LEVEL_EVERYTHING.equals(level);
      String details = name, state;
      if (reviewing) {
        if (battle) { details = join(name, t(s, "discord.reviewing")); state = null; }
        else state = t(s, "discord.reviewing");
      }
      else if (scenario == null) {
        state = t(s, "discord.choosing");
      }
      else {
        if (battle) details = join(name, scenario);
        int others = otherPlayers == null ? 0 : otherPlayers.size();
        String who;
        if (online) {
          if (everything && others > 0) who = t(s, "discord.onlineVs", String.join(", ", otherPlayers));
          else if (others > 0) who = t(s, "discord.onlinePlayers", others + 1);
          else who = t(s, "discord.online");
        }
        else if (battle && bot != null) who = join(t(s, "discord.solo"), t(s, "discord.vsBot", bot));
        else who = t(s, "discord.solo");
        state = battle && progress != null && !progress.isEmpty() ? join(who, progress) : who;
      }

      DiscordActivity.Builder b = DiscordActivity.builder().details(details).state(state).startTimestamp(start);
      String vassal = t(s, "discord.vassal", vassalVersion);
      String moduleText = version == null || version.trim().isEmpty() ? name : name + " " + version;
      String picture = asset != null && !asset.isEmpty() ? asset : image != null && image.startsWith("https://") ? image : null;
      if (battle && scenario != null && battleAsset != null && !battleAsset.isEmpty()) {
        picture = battleAsset;
        if (battleAssetText != null && !battleAssetText.isEmpty()) moduleText = battleAssetText;
      }
      if (picture != null) b.largeImage(picture, moduleText).smallImage(VASSAL_IMAGE, vassal);
      else b.largeImage(VASSAL_IMAGE, moduleText + " · " + vassal);
      String page = moduleUrl != null && moduleUrl.startsWith("https://") ? moduleUrl : libraryPage(libraryProject);
      if (page != null) b.button(t(s, "discord.getModule"), page);
      if (findGameUrl != null) b.button(t(s, "discord.findGame"), findGameUrl);
      return b.build();
    }

    private static String join(String a, String b) { return a == null ? b : a + " · " + b; }
  }
}
