// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.vassal;
import ccue.vassal.DiceService;
import ccue.engine.Side;
import ccue.engine.Fair;

import ccnepue.engine.Action;
import ccnepue.engine.*;
import ccnepue.engine.Types.*;
import ccnepue.ui.*;
import java.awt.*;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.AbstractConfigurable;
import VASSAL.build.Buildable;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.documentation.HelpFile;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.command.NullCommand;

/**
 * Commands & Colors: Neptune - Ultimate Edition for Vassal — the rules-enforced game, hosted in VASSAL.
 *
 * VASSAL provides the window, chat, server play, PBEM logs and save files; the rules engine (ccnepue.engine) holds the
 * game. Every player input is one engine Action, carried in an {@link ActionCmd} with the dice and draws its
 * originating client generated, so all clients, logs and saves replay to the same state. Saves store the scenario
 * code and the action history ({@link StateCmd}).
 *
 * Sides: VASSAL's player roster has "Top", "Bottom" and "Solo". CCA armies change with every scenario (Carthaginian,
 * Roman, Greek…), so the roster names the scenario's two positions, as its set-up map does: Top is the army whose
 * baseline is the top edge in the published scenario, Bottom the other. The module shows them with the army's name
 * ("Top: Carthaginian").
 */
public final class CCNepUEModule extends AbstractConfigurable implements GameComponent, CommandEncoder, Controller {
  static final String P_ACTION = "CCNEPUEA\t", P_STATE = "CCNEPUES\t", P_REQUEST = "CCNEPUEQ\t", P_REPLY = "CCNEPUEY\t";
  /** The pointer (core Pointer, as CCA UE), live: who, where, x, y, flashing, on; never logged. Its flashes in the log. */
  static final String P_POINTER = "CCNEPUEX\t", P_POINTMARK = "CCNEPUEM\t";
  /** A line of sight thread shown to the other players (core LosThread): who, from, to. Never logged. */
  static final String P_LOS = "CCNEPUEH\t";
  static final String P_CLOCKS = "CCNEPUEC\t";
  /** The game's wall-clock times (core GameTimes; core standard "Every action's time in the game's files", as CCN's CCN6T,
   *  CCA's CCAUEI, CCSB's CCSB6T): the whole record in every save and online state, and in the starting state of the log
   *  being written, kept current, so one log holds the whole game with its times. Older modules skip it and the actions are
   *  untouched. Never rename it. */
  static final String P_TIMES = "CCNEPUEI\t";
  public static final String VERSION = "0.0.105";   // package.sh stamps each build; committed with each release
  static final String ROSTER_TOP = "Top", ROSTER_BOTTOM = "Bottom";

  private static CCNepUEModule instance;
  /** The scenario's code (the key saves and logs carry). */
  String scenarioName;
  Game game;
  GamePanel panel;
  JPanel holder;
  JPanel startCard;
  int requestSeq;
  /** This session's prefix for request ids: random, never GameModule.getUserId(), which is the player's VASSAL password
   *  (cc-ue-core docs/fair-play.md, "The player's password"; CCA 0.1.84). */
  static final String REQ = Fair.nonce().substring(0, 12);
  final Map<String, Action> pendingOverrides = new HashMap<>();

  // ---------------------------------------------------------------- secure dice between the two clients (see Fair)
  /** This client's chain for this session: its secret, its published commitment and the links used so far. */
  String mySecret, myCommit; int myUsed;
  /** The opponent's commitment and the furthest link of it seen this session (later answers must go further down). */
  String peerCommit, peerMax;
  /** Actions waiting for the opponent's answer: request id -> action (with the value sent). */
  final Map<String, Action> rollPending = new HashMap<>();
  final Map<String, String> rollValue = new HashMap<>(), rollPin = new HashMap<>();
  /** Actions waiting for the opponent's commitment before they can be sent as requests. */
  final List<Action> awaitingCommit = new ArrayList<>();
  javax.swing.Timer rollTimer;
  static final int ROLL_WAIT_MS = 20000;

  void resetSecure() { mySecret = myCommit = peerCommit = peerMax = null; myUsed = 0; rollPending.clear(); rollValue.clear(); awaitingCommit.clear(); if (rollTimer != null) rollTimer.stop(); }
  void sendCommit() {
    if (mySide() == null || GameModule.getGameModule().getServer() == null) return;
    if (!amResponder()) { GameModule.getGameModule().getServer().sendToOthers(new RequestCmd("c" + (++requestSeq), "COMMITQ", mySide().name(), "")); return; }   // ask the other side's responder
    if (mySecret == null) { mySecret = Fair.secret(); myCommit = Fair.link(mySecret, 0); myUsed = 0; }
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd("c" + (++requestSeq), "COMMIT", mySide().name(), myCommit));
  }
  /** Both players online with sides: rolls and draws are agreed between the two clients. */
  boolean securePlay() { return game != null && game.options().contains("SEEDED") && opponentPresent(); }
  /** Would this action roll dice or draw cards? (tried on a copy of the game) */
  boolean needsRandom(Action a) {
    try { Game copy = Game.replay(game.scenario, game.encodedHistory()); copy.applyRecorded(Action.decode(a.core())); return copy.lastStepRevealed(); }
    catch (RuntimeException ex) { return false; }
  }
  void requestRoll(Action a) {
    if (peerCommit == null) { awaitingCommit.add(a); sendCommit(); startRollTimer(); return; }
    String id = REQ + "-r" + (++requestSeq), value = Fair.nonce();
    rollPending.put(id, a); rollValue.put(id, value); rollPin.put(id, peerCommit);
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd(id, "ROLL", mySide().name(), a.core() + "\u0001" + value + "\u0001" + peerCommit));
    panelFlash(I18n.t("ui.module.secureWaiting"));
    startRollTimer();
  }
  void startRollTimer() {
    if (rollTimer == null) { rollTimer = new javax.swing.Timer(ROLL_WAIT_MS, e -> rollTimeout()); rollTimer.setRepeats(false); }
    rollTimer.restart();
  }
  /** No answer from the opponent's client: the player may roll here instead (marked unsecured). */
  void rollTimeout() {
    if (rollPending.isEmpty() && awaitingCommit.isEmpty()) return;
    List<Action> waiting = new ArrayList<>(rollPending.values()); waiting.addAll(awaitingCommit);
    int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.module.secureNoAnswer"), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION);
    if (ok != JOptionPane.YES_OPTION) { startRollTimer(); return; }
    rollPending.clear(); rollValue.clear(); awaitingCommit.clear();
    for (Action a : waiting) { try { actLocal(Action.decode(a.core())); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }
  }
  /** The opponent's client asks for our answer: check it, make the seed, apply the action and send it to everyone. */
  void answerRoll(RequestCmd r) {
    showAll();   // the opponent's earlier steps first, in order
    String[] p = r.payload.split("\u0001");
    if (p.length != 3 || myCommit == null || !p[2].equals(myCommit)) { GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, false)); sendCommit(); return; }
    Action x;
    try {
      x = Action.decode(p[0]);
      Decision d = game.decision();
      if (x.type != Action.Type.OVERRIDE && x.type != Action.Type.CONCEDE && (d == null || d.side == null || !d.side.name().equals(r.from))) throw new IllegalArgumentException("not their decision");
      String link = Fair.link(mySecret, myUsed + 1);
      x.withSeed('P', Fair.seed(p[1], link, x.core()), p[1] + ":" + link + ":" + myCommit);
      game.applyRecorded(x);
      timelineAction(false);
      myUsed++;
    } catch (RuntimeException ex) { GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, false)); return; }
    GameModule.getGameModule().sendAndLog(new ActionCmd(r.from, x.encode()));
    AutoLog.flushSoon();
    TestReports.acted(this);
    if (panel != null) panel.refresh();
  }
  /** A secured action arrived: if it answers one of ours, its link must be a fresh one of the opponent's chain. */
  void checkSecured(Action a) {
    if (a.provenance() != 'P' || a.proof() == null) return;
    String[] f = a.proof().split(":");
    if (f.length != 3) return;
    String core = a.core();
    String done = null; for (Map.Entry<String, Action> e : rollPending.entrySet()) if (e.getValue().core().equals(core)) done = e.getKey();
    if (done == null) return;
    boolean ok = f[0].equals(rollValue.get(done)) && f[2].equals(peerCommit) && Fair.stepsTo(f[1], peerMax == null ? peerCommit : peerMax, Fair.CHAIN) > 0;
    rollPending.remove(done); rollValue.remove(done);
    if (ok) peerMax = f[1];
    else GameModule.getGameModule().warn(I18n.t("ui.module.secureFailed"));
    if (rollPending.isEmpty() && rollTimer != null) rollTimer.stop();
  }

  public static CCNepUEModule getInstance() { return instance; }

  // ---------------------------------------------------------------- Buildable / Configurable

  @Override public String[] getAttributeNames() { return new String[0]; }
  @Override public String[] getAttributeDescriptions() { return new String[0]; }
  @Override public Class<?>[] getAttributeTypes() { return new Class<?>[0]; }
  @Override public void setAttribute(String key, Object value) { }
  @Override public String getAttributeValueString(String key) { return null; }
  @Override public Class<?>[] getAllowableConfigureComponents() { return new Class<?>[0]; }
  @Override public HelpFile getHelpFile() { return null; }
  public static String getConfigureTypeName() { return "CCNep Ultimate Edition rules engine"; }
  @Override public void removeFrom(Buildable parent) { }

  /** The module's Settings tabs, the same four in every UE game (core SettingsTabs, standard "Settings in four tabs";
   *  Mark, 30 Dec 2026): what each new game starts with (PREFS_TAB), the look (UI_TAB), the system (SYSTEM_TAB). Neptune
   *  has no Manual play settings yet, so its Game Manual tab does not appear. */
  static String PREFS_TAB = "Game Setup", UI_TAB = "Game Display", SYSTEM_TAB = "Game System";
  /** Each setting's tab, for What I've changed. */
  final java.util.Map<String, String> tabOfKey = new java.util.HashMap<>();
  /** The view options that belong on Game Setup or Game System (the rest are the look). */
  static final java.util.Set<ViewOptions.Opt> SETUP_OPTS = java.util.EnumSet.of(ViewOptions.Opt.QUICK_START, ViewOptions.Opt.SOLO_SHOW_HANDS, ViewOptions.Opt.PASS_AND_PLAY,
      ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE, ViewOptions.Opt.TEST_REPORTS, ViewOptions.Opt.MATCH_BY_LUCK, ViewOptions.Opt.MATCH_BY_OBJECTIVES, ViewOptions.Opt.MATCH_BY_LEADERS, ViewOptions.Opt.MATCH_BY_BLOCKS),
    SYSTEM_OPTS = java.util.EnumSet.of(ViewOptions.Opt.AUTO_LOG);
  static String tabOf(ViewOptions.Opt o) { return SETUP_OPTS.contains(o) ? PREFS_TAB : SYSTEM_OPTS.contains(o) ? SYSTEM_TAB : UI_TAB; }
  /** Every saved module setting with its default (core ChangedSettings, "What I've changed", v0.128.0). */
  final java.util.List<Object[]> restorable = new java.util.ArrayList<>();
  /** Registers a module setting on its tab and in the What I've changed list. */
  void option(GameModule gm, String tab, VASSAL.configure.Configurer c, Object def) { gm.getPrefs().addOption(tab, c); restorable.add(new Object[] { c, def }); if (c.getKey() != null) tabOfKey.put(c.getKey(), tab); }
  final ccue.vassal.ChangedSettings.Host changedHost = new ccue.vassal.ChangedSettings.Host() {
    @Override public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
    @Override public String where(String key) {
      String k = key == null ? "" : key.replaceFirst("^ccnepue\\.", "");
      for (ViewOptions.Opt o : ViewOptions.Opt.values()) if (o.name().equals(k) && tabOf(o).equals(UI_TAB)) return I18n.t("ui.panel.displayOptions");
      return tabOfKey.getOrDefault(key, PREFS_TAB);
    }
    /** A sub-option's name without its └ mark. */
    @Override public String name(VASSAL.configure.Configurer c) { String n = c.getName(); return n != null && n.startsWith(ccnepue.ui.GamePanel.SUB_MARK) ? n.substring(ccnepue.ui.GamePanel.SUB_MARK.length()) : null; }
    @Override public String prefix() { return "ccnepue."; }
  };
  /** Opens What I've changed (the Display menu, the settings tab's row). */
  public void showChanged(Component from) { ccue.vassal.ChangedSettings.show(GameModule.getGameModule(), changedHost, restorable, java.util.Collections.emptyList(), from); }

  @Override public void addTo(Buildable parent) {
    instance = this;
    AutoLog.onBegin = this::timelineBegan;
    // the log's name: CCNep<code>-<player 1>Vs<player 2>-<key>/ (core LogNames, as CCA and CCN UE)
    installTable();
    AutoLog.names = () -> game == null ? null : new String[] { game.scenario.code, logPlayer(Side.TOP), logPlayer(Side.BOTTOM), gameKey(game), ccnepue.ui.Tournaments.logName(game) };
    // tournament schedules (core ccue.tournament, v0.162.0, as Medieval): the approved ones fetched at most once a day, off
    // the event thread; who the player is in one comes from their Discord sign-in (core TournamentSignIn)
    ccnepue.ui.Tournaments.init(VERSION, new File(VASSAL.Info.getConfDir(), "ccnepue/tournaments").toPath());
    // Recently played in the scenario browser (core RecentlyPlayed, v0.262.0): kept in the module's own folder; the first
    // time, filled from the games already in the player's game folder (their logs' names carry the scenario's code)
    ccue.vassal.VassalHooks.guard("Recently played", () -> {
      ccue.ui.RecentlyPlayed r = new ccue.ui.RecentlyPlayed(new File(VASSAL.Info.getConfDir(), "ccnepue/recently-played.txt"));
      if (r.isNew()) r.seedFrom(AutoLog.base(), "CCNep", code -> ccnepue.ui.Scenarios.all().containsKey(code));
      ccnepue.ui.ScenarioBrowser.recent = r;
    });
    { Thread tf = new Thread(ccnepue.ui.Tournaments::refresh, "Neptune tournaments"); tf.setDaemon(true); tf.start(); }
    BugReports.install(); BugReports.installFeedback();   // errors come to the report relay; Feedback… in the tutorial and browser (core v0.41.0)
    // hover text stays up while the pointer is on the control, long enough to read (core standards "Hover text stays
    // up", as CCN's side bars): Swing still hides it as soon as the pointer leaves
    SwingUtilities.invokeLater(() -> { javax.swing.ToolTipManager tm = javax.swing.ToolTipManager.sharedInstance(); tm.setDismissDelay(Math.max(tm.getDismissDelay(), 60000)); });
    ccue.ui.ClickLatency.install();   // every click and key timed to the screen's answer, by control (core v0.34.0; shown in test reports)
    ccue.ui.WindowRules.install();   // no window of the module ever stays above another program's (core v0.31.0; Mark, 21 Nov 2026)
    // the module's own Dock icon (core DockIcon, standards "The module's own Dock icon"; Mark, 8 Dec 2026): images/ue_tile.png
    ccue.vassal.VassalHooks.guard("Dock icon", ccue.vassal.DockIcon::install);
    ccue.ui.GraphicsCards.start();   // the graphics card, read in the background for reports (core v0.141.0)
    // window names end with the game's id, "Chat · CCNep N01 3fa9c2"; the main window names the battle (core MainTitle,
    // WindowNames, v0.257.0; Mark, 2 Jan 2027)
    SwingUtilities.invokeLater(() -> ccue.vassal.VassalHooks.guard("Window names", () -> ccue.vassal.MainTitle.install(GameModule.getGameModule(), "CCNep",
        "Commands & Colors: Neptune - Ultimate Edition for Vassal", this::battleId, () -> game == null ? null : ccnepue.ui.I18n.text().scenarioPart(game.scenario, "name"), ccnepue.ui.I18n::t)));
    GameModule gm = GameModule.getGameModule();
    // text bundles and scenarios live in the module archive (VASSAL's class loader does not serve them as resources)
    Text.setResourceLoader(name -> { try { return gm.getDataArchive().getInputStream(name); } catch (IOException e) { return null; } });
    Scenarios.setLoader(name -> { try { return gm.getDataArchive().getInputStream(name); } catch (IOException e) { return null; } });
    Scenarios.setUserTexts(UserScenarios::texts);   // My scenarios (Save scenario, New scenario)
    ScenarioBrowser.onJoin = this::joinGame;   // the browser's foot, beside Start (as the other games)
    ScenarioBrowser.onOpen = () -> Lobby.showOpen(holder, AutoLog.folder("x").getParentFile());
    ScenarioBrowser.onNewScenario = text -> ccnepue.ui.ScenarioEditor.open(holder, text, localName(),   // New scenario: the editor
        (code, t) -> { java.io.File f = UserScenarios.save(code, t); Scenarios.reload(); SwingUtilities.invokeLater(() -> { if (browser != null && browser.isShowing()) showStart(); }); return f.getPath(); });
    Text.setOverrides(lang -> {   // reviewers' corrections: <VASSAL conf dir>/ccnepue/ccnepue_<lang>.properties
      File f = new File(VASSAL.Info.getConfDir(), "ccnepue/ccnepue_" + lang + ".properties");
      try { return f.exists() ? new FileInputStream(f) : null; } catch (IOException e) { return null; }
    });
    I18n.setLanguage(VASSAL.i18n.Resources.getLocale().getLanguage());
    PREFS_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.SETUP, I18n::t); UI_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.DISPLAY, I18n::t);
    SYSTEM_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.SYSTEM, I18n::t);
    // core v0.226.0 settings.order: the tabs in the standard order before any setting. No Manual tab: Neptune plays Manual,
    // but has none of its settings (Click-o-Matic, Manual hints, Manual hover), and an empty tab would only puzzle.
    ccue.vassal.SettingsOrder.open(gm.getPrefs(), I18n::t, ccue.ui.SettingsTabs.Tab.DISPLAY, ccue.ui.SettingsTabs.Tab.SETUP, ccue.ui.SettingsTabs.Tab.SYSTEM);
    gm.addCommandEncoder(this);
    gm.getGameState().addGameComponent(this);
    Art.setLoader(name -> {   // sounds in sounds/, pictures in art/ (core standards, "Art outside images/"); images/ last, the older layout
      String first = name.matches("(?i).*\\.(wav|mp3|ogg)$") ? "sounds/" : "art/";
      for (String dir : new String[] { first, "images/" })
        try { return gm.getDataArchive().getInputStream(dir + name); } catch (IOException e) { }
      return null;
    });
    holder = new JPanel(new CardLayout());
    ccue.vassal.TournamentSignIn.wire(ccnepue.ui.Tournaments.P, holder, I18n::t);   // who the player is in a tournament (core v0.162.0)
    ccnepue.ui.GamePanel.comment = () -> TestReports.comment(this);   // Ctrl/Cmd+J and More… (core UndoRedo.keys: from any of the module's windows)
    holder.setMinimumSize(new Dimension(300, 200));
    holder.add(new JPanel(), "empty");
    // Vassal's chat (server play, PBEM messages) where the player chose: below the game, beside it, in its own window or
    // folded to the typing line (core ChatPlace, standards "Where the chat sits"; Mark, 24 Nov 2026)
    gm.getPlayerWindow().getControlPanel().add(ccue.vassal.ChatPlaceLink.install("ccnepue", UI_TAB, I18n::t, holder), BorderLayout.CENTER);
    ScreenLayoutsNep.install(gm);   // a layout for each set of screens (core ScreenLayouts, as CCA, CCM and CCN)
    // the chat indexed with the game's position ([t3.2.57]) and saved beside the game's log (core ChatLog, as CCA, CCM and CCN)
    ccue.vassal.ChatLog.position = () -> game == null || game.historySize() == 0 ? null : "t" + game.turn() + "." + game.phase().ordinal() + "." + (game.historySize() - 1);
    if (gm.getChatter() != null) ccue.vassal.ChatLog.install(gm.getChatter());
    ccue.vassal.VassalHooks.guard("old settings", () -> migratePrefs(gm));   // the module's settings carried over from its old name (core v0.6.4 names)
    newInstall = gm.getPrefs().getStoredValue("ccnepue.QUICK_START") == null && gm.getPrefs().getStoredValue("ccnepue.QUICK_SETUP") == null;   // none of this module's settings yet: Quick setup first
    // display options in File > Preferences > CCA Ultimate Edition (persisted by VASSAL)
    // a sub-option sits under its parent, marked, greyed while the parent is off (core standard "Sub-options marked")
    java.util.List<ViewOptions.Opt> order = new java.util.ArrayList<>();
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) {
      if (ViewOptions.PARENT.containsKey(o)) continue;
      order.add(o);
      for (java.util.Map.Entry<ViewOptions.Opt, ViewOptions.Opt> e : ViewOptions.PARENT.entrySet()) if (e.getValue() == o) order.add(e.getKey());
    }
    gm.getPrefs().addOption(UI_TAB, new ccue.vassal.ChangedSettings.Row(gm, changedHost, restorable, java.util.Collections.emptyList()));   // What I've changed, at the top of the tab
    ccnepue.ui.GamePanel.changedSettings = this::showChanged;
    for (ViewOptions.Opt o : order) {
      VASSAL.configure.BooleanConfigurer cfg = new VASSAL.configure.BooleanConfigurer("ccnepue." + o.name(), (ViewOptions.PARENT.containsKey(o) ? ccnepue.ui.GamePanel.SUB_MARK : "") + o.text(), o.def);
      if (ViewOptions.asChoice(o)) gm.getPrefs().addOption(null, cfg);   // kept, shown as Pieces / Hover over pieces below
      else option(gm, tabOf(o), cfg, o.def);
      optCfgs.put(o, cfg);
      ViewOptions.setQuiet(o, Boolean.TRUE.equals(cfg.booleanValue()));
      cfg.addPropertyChangeListener(e -> { ViewOptions.setQuiet(o, Boolean.TRUE.equals(cfg.booleanValue())); lightPrefs(optCfgs); });
    }
    // ---- Answer buttons on the left or right (core standard, v0.140.0, as CCN UE): right by default
    { VASSAL.configure.BooleanConfigurer al = new VASSAL.configure.BooleanConfigurer("ccnepue.ANSWERS_LEFT", I18n.t("ui.answersLeft"), Boolean.FALSE);
      option(gm, UI_TAB, al, Boolean.FALSE);
      ccnepue.ui.GamePanel.setAnswersLeft(Boolean.TRUE.equals(al.booleanValue()));
      al.addPropertyChangeListener(e -> ccnepue.ui.GamePanel.setAnswersLeft(Boolean.TRUE.equals(al.booleanValue()))); }
    // ---- Enlarge cards on hover: Automatic / Always / Never (core v0.205.0 CardZoom; Mark 31 Dec 2026: Automatic is the
    //      new default, and everyone is moved to it once, whatever the old tick said)
    { String[] codes = ccue.ui.CardZoom.MODES, names = new String[codes.length];
      for (int i = 0; i < codes.length; i++) names[i] = I18n.t("ui.cardZoom." + codes[i]);
      VASSAL.configure.StringEnumConfigurer cz = new VASSAL.configure.StringEnumConfigurer("ccnepue." + ccue.ui.CardZoom.PREF, I18n.t("ui.cardZoom.label"), names);
      cz.setValue(names[0]);
      VASSAL.configure.BooleanConfigurer moved = new VASSAL.configure.BooleanConfigurer("ccnepue." + ccue.ui.CardZoom.MOVED, null, Boolean.FALSE);
      gm.getPrefs().addOption(null, moved);
      option(gm, UI_TAB, cz, names[0]);
      if (!Boolean.TRUE.equals(moved.booleanValue())) { cz.setValue(names[0]); moved.setValue(Boolean.TRUE); savePrefsQuietly(); }   // once: Automatic
      Runnable apply = () -> { int i = Arrays.asList(names).indexOf(cz.getValueString()); ccue.ui.CardZoom.set(ccue.ui.CardZoom.Mode.values()[i < 0 ? 0 : i]); };
      apply.run(); cz.addPropertyChangeListener(e -> apply.run()); }
    // ---- Played card: how to put it away: On hover (default) / Always / Off (core v0.207.0 CardLanding.Hint; Mark, 31 Dec
    //      2026); Neptune had no hint setting before. The count of cards seen with their hint is kept across sessions.
    { String[] modes = ccue.ui.CardLanding.HINT_MODES, labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.cardHint." + modes[i]);
      VASSAL.configure.StringEnumConfigurer hc = new VASSAL.configure.StringEnumConfigurer("ccnepue." + ccue.ui.CardLanding.HINT_PREF, I18n.t("ui.cardHint.label"), labels);
      hc.setValue(labels[0]);
      option(gm, UI_TAB, hc, labels[0]);
      Runnable ap = () -> { String v = hc.getValueString(); for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) ccue.ui.CardLanding.hint = ccue.ui.CardLanding.parseHint(modes[i]); };
      ap.run(); hc.addPropertyChangeListener(e -> ap.run());
      VASSAL.configure.IntConfigurer seen = new VASSAL.configure.IntConfigurer("ccnepue." + ccue.ui.CardLanding.HINT_SEEN_PREF, null, 0);
      gm.getPrefs().addOption(null, seen);
      ccue.ui.CardLanding.hintSeen = () -> seen.getIntValue(0);
      ccue.ui.CardLanding.hintSeenSet = n -> { seen.setValue(n); savePrefsQuietly(); }; }
    // ---- Reactions: only ask when I hold a reaction card (core v0.202.2; Mark 31 Dec 2026: "just follow the memoir 44 pattern")
    { VASSAL.configure.BooleanConfigurer oa = new VASSAL.configure.BooleanConfigurer("ccnepue.ONLY_ASK_REACTION", I18n.t("ui.reactions.onlyAsk"), Boolean.FALSE);
      option(gm, PREFS_TAB, oa, Boolean.FALSE);
      ccnepue.ui.GamePanel.setOnlyAskHolding(Boolean.TRUE.equals(oa.booleanValue()), false);
      oa.addPropertyChangeListener(e -> ccnepue.ui.GamePanel.setOnlyAskHolding(Boolean.TRUE.equals(oa.booleanValue()), false));
      ccnepue.ui.GamePanel.onlyAskSave = v -> { oa.setValue(v); try { gm.getPrefs().save(); } catch (IOException ignored) { } }; }
    // ---- Pieces and Hover over pieces (core PieceLook, standard "Piece display options", v0.130.0)
    // Pieces choices (core v0.210.0 row "Pieces choices"): Blocks / One block, with a number / One block, with strength
    // icons / Labels. The two One-block entries are the old One block per ship with the strength-icons tick off and on.
    { final ccue.ui.PieceLook.Style[] ps = ViewOptions.PIECE_CHOICES; final String[] pn = new String[ps.length];
      for (int i = 0; i < ps.length; i++) pn[i] = I18n.t("ui.pieces." + ViewOptions.PIECE_KEYS[i]);
      final String pieceStored = gm.getPrefs().getStoredValue("ccnepue.PIECES") == null ? null : String.valueOf(gm.getPrefs().getStoredValue("ccnepue.PIECES"));
      VASSAL.configure.StringEnumConfigurer pc = new VASSAL.configure.StringEnumConfigurer("ccnepue.PIECES", I18n.t("ui.pieces"), pn);
      pc.setValue(pn[0]); option(gm, UI_TAB, pc, pn[0]);
      { VASSAL.configure.StringConfigurer moved = new VASSAL.configure.StringConfigurer("ccnepue.PIECES_CHOICES_MOVED", null, "");
        gm.getPrefs().addOption(null, moved);
        if (moved.getValueString() == null || moved.getValueString().isEmpty()) {   // once: the old One block per ship (any language) moves to its entry
          if (pieceStored != null && !java.util.Arrays.asList(pn).contains(pieceStored))
            pc.setValue(pn[ViewOptions.raw(ViewOptions.Opt.STRENGTH_ICONS) ? 2 : 1]);
          moved.setValue("1"); savePrefsQuietly();
        } }
      // Unit summary on hover (core UnitDetails v0.224.0; Mark, 1 Jan 2027: "leave on/off for the simple summary (on by
      // default), Shift for the full popup is always on"): one tick under a new name, so no older choice is read.
      final VASSAL.configure.BooleanConfigurer hc = new VASSAL.configure.BooleanConfigurer("ccnepue." + ccue.ui.UnitDetails.SUMMARY_PREF, I18n.t("ui.unitDetails.summary"), Boolean.TRUE);
      option(gm, UI_TAB, hc, Boolean.TRUE);
      Runnable ap = () -> {
        int i = Math.max(0, java.util.Arrays.asList(pn).indexOf(pc.getValueString()));
        ViewOptions.setQuiet(ViewOptions.Opt.STRENGTH_ICONS, i == 2); ViewOptions.setPieces(ps[i], false);
        boolean sum = hc.booleanValue(); ViewOptions.setQuiet(ViewOptions.Opt.TOOLTIPS, sum); ccue.ui.UnitDetails.setSummary(sum);
      };
      ap.run(); pc.addPropertyChangeListener(e -> ap.run()); hc.addPropertyChangeListener(e -> ap.run());
      ViewOptions.setLookSaver(v -> {
        if (v instanceof ccue.ui.PieceLook.Style) { int k = java.util.Arrays.asList(ps).indexOf(v); if (v == ccue.ui.PieceLook.Style.COUNTERS && ViewOptions.raw(ViewOptions.Opt.STRENGTH_ICONS)) k = 2; pc.setValue(pn[Math.max(0, k)]); }
        else if (v instanceof Boolean) hc.setValue(v);
        try { gm.getPrefs().save(); } catch (IOException ignored) { }
      });
      ViewOptions.addListener(() -> {   // Quick setup's clean board turns the hover tick off: Unit summary on hover follows
        boolean t = ViewOptions.raw(ViewOptions.Opt.TOOLTIPS);
        if (t != hc.booleanValue()) hc.setValue(t);
        ccue.ui.UnitDetails.setSummary(t);
      });
    }
    // ---- Graphics (core v0.97.0 GraphicsPower; standard "Light graphics on slow computers", as CCA): Automatic (light on
    // a computer measured as slow) / Full / Light; the heavy options greyed with the reason while light, the saved choices
    // kept. Neptune draws the whole battlefield every frame, so only the measure at start judges (CCA: frames that drew
    // the whole board again are no sign of a slow computer).
    { final String[] gk = { "AUTO", "FULL", "LIGHT" }; final String[] gn = new String[3];
      for (int i = 0; i < 3; i++) gn[i] = I18n.t("ui.light." + gk[i]);
      VASSAL.configure.StringEnumConfigurer gc = new VASSAL.configure.StringEnumConfigurer("ccnepue.GRAPHICS", I18n.t("ui.light.pref"), gn);
      gc.setValue(gn[0]); option(gm, UI_TAB, gc, gn[0]);
      Runnable ap = () -> ccue.ui.GraphicsPower.setMode(ccue.ui.GraphicsPower.Mode.valueOf(gk[Math.max(0, java.util.Arrays.asList(gn).indexOf(gc.getValueString()))]));
      ap.run(); gc.addPropertyChangeListener(e -> ap.run());
      final VASSAL.configure.BooleanConfigurer slow = new VASSAL.configure.BooleanConfigurer("ccnepue.GRAPHICS_SLOW", null, false);
      gm.getPrefs().addOption(null, slow);
      ccue.ui.GraphicsPower.restore(Boolean.TRUE.equals(slow.booleanValue()));
      ccue.ui.GraphicsPower.setSaver(v -> SwingUtilities.invokeLater(() -> { slow.setValue(v); try { gm.getPrefs().save(); } catch (IOException ignored) { } }));
      gc.addPropertyChangeListener(e -> { if (gn[1].equals(gc.getValueString()) && Boolean.TRUE.equals(slow.booleanValue())) slow.setValue(false); });
      ccue.ui.GraphicsPower.addListener(() -> SwingUtilities.invokeLater(() -> {
        LOG.info("CCNepue: " + ccue.ui.GraphicsPower.summary());
        ViewOptions.lightChanged(); lightPrefs(optCfgs);
        if (ccue.ui.GraphicsPower.light() && panel != null && game != null) gm.warn(I18n.t("ui.light.now"));
      }));
      lightPrefs(optCfgs);
    }
    ViewOptions.setSaver((o, v) -> {
      gm.getPrefs().setValue("ccnepue." + o.name(), v);
      try { gm.getPrefs().save(); } catch (IOException ignored) { }
    });
    Tours.register(gm);
    ScenarioBrowser.hiddenHandsOffered = HiddenPlay.SERVICE_SHOWS_WEATHER;   // hidden hands: once the service deals Swell and Squall face up
    quickSetup = ccue.vassal.QuickSetupLink.install("ccnepue", SYSTEM_TAB, I18n::t);   // core Quick setup: the answers kept with the module's settings
    startAtBrowserPref = new VASSAL.configure.BooleanConfigurer("ccnepue.START_AT_BROWSER", st("start.startAtBrowser"), Boolean.FALSE);
    option(gm, SYSTEM_TAB, startAtBrowserPref, Boolean.FALSE);   // core v0.226.0: System, not Setup
    // Start here (core StartHere, the First battle path): kept on this computer, not shown in Settings (as CCN UE)
    firstDonePref = hiddenPref(gm, "ccnepue.FIRST_DONE", false); firstHintsPref = hiddenPref(gm, "ccnepue.FIRST_HINTS", true); firstNeverPref = hiddenPref(gm, "ccnepue.FIRST_NEVER", false);
    if (!GraphicsEnvironment.isHeadless()) { javax.swing.Timer ft = new javax.swing.Timer(200, e -> watchFirstBattle()); ft.start(); }
    // the check for a new version at start-up (core ModuleUpdate; on by default), once Neptune is released to the public
    if (updatesPublished()) { updateCheckPref = new VASSAL.configure.BooleanConfigurer("ccnepue.UPDATE_CHECK", st("update.checkPref"), Boolean.TRUE); option(gm, SYSTEM_TAB, updateCheckPref, Boolean.TRUE); }
    // About where the system puts it (core ModuleAbout): Vassal's own About entry on every system, and the Mac's app menu
    ccue.vassal.VassalHooks.guard("About", () -> ccue.vassal.ModuleAbout.install(I18n.t("ui.about.menu", "Commands & Colors: Neptune - Ultimate Edition for Vassal"), this::showAbout));
    ccnepue.ui.GamePanel.debugHeader = () -> BugReports.environment();   // the debug details start with the module and computer
    { // the UE dice service's address (for testing another copy of the service; normally left as it is)
      if (System.getProperty("ccnepue.diceUrl") != null) DiceService.url = System.getProperty("ccnepue.diceUrl");   // the module's own test setting (core reads -Dccue.diceUrl)
      VASSAL.configure.StringConfigurer du = new VASSAL.configure.StringConfigurer("ccnepue.DICE_URL", I18n.t("ui.module.diceUrl"), DiceService.HOME);
      option(gm, SYSTEM_TAB, du, DiceService.HOME);
      if (System.getProperty("ccnepue.diceUrl") == null && du.getValueString() != null && !du.getValueString().trim().isEmpty()) DiceService.url = du.getValueString().trim();
      du.addPropertyChangeListener(e -> { String v = du.getValueString(); if (v != null && !v.trim().isEmpty()) DiceService.url = v.trim(); });
    }
    { // hover delay: VASSAL's own module-wide setting (General tab), registered here since the battlefield is the module's own
      String label, tab; try { label = VASSAL.i18n.Resources.getString("CounterDetailViewer.delay_prompt"); tab = VASSAL.i18n.Resources.getString("Prefs.general_tab"); }
      catch (RuntimeException e) { label = "Delay before automatic stack display (ms)"; tab = "General"; }
      VASSAL.configure.IntConfigurer hd = new VASSAL.configure.IntConfigurer(VASSAL.build.module.map.CounterDetailViewer.PREFERRED_DELAY, label, ViewOptions.hoverDelay());
      gm.getPrefs().addOption(tab, hd);
      ViewOptions.setHoverDelay(hd.getIntValue(ViewOptions.hoverDelay()));
      hd.addPropertyChangeListener(e -> ViewOptions.setHoverDelay(hd.getIntValue(ViewOptions.hoverDelay())));
    }
    SwingUtilities.invokeLater(() -> syncMute(gm));   // after VASSAL's own options are registered
    { // Double-click: no effect / skip to the next phase (always) / only if it can be undone
      String[] modes = ViewOptions.DOUBLE_CLICK_MODES, labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.dblclick." + modes[i]);
      VASSAL.configure.StringEnumConfigurer dc = new VASSAL.configure.StringEnumConfigurer("ccnepue.DOUBLE_CLICK", I18n.t("ui.dblclick"), labels);
      dc.setValue(labels[2]);
      option(gm, UI_TAB, dc, labels[2]);
      java.util.function.Consumer<String> apply = v -> { for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) ViewOptions.setDoubleClick(modes[i], false); };
      apply.accept(dc.getValueString());
      dc.addPropertyChangeListener(ev -> apply.accept(dc.getValueString()));
      ViewOptions.setDoubleClickSaver(m -> { for (int i = 0; i < modes.length; i++) if (modes[i].equals(m)) { dc.setValue(labels[i]); try { gm.getPrefs().save(); } catch (IOException ignored) { } } });
    }
    // ---- The game's question is hard to miss (core v0.112.0 PromptAttention; Mark, 22 Dec 2026): the prompt strip's gold
    // edge while the game waits for this screen's answer, strongly in the first games / always / never
    { final String[] ak = { "FIRST_GAMES", "ALWAYS", "NEVER" }; final String[] an = new String[3];
      for (int i = 0; i < 3; i++) an[i] = I18n.t("ui.attention." + ak[i]);
      VASSAL.configure.StringEnumConfigurer ac = new VASSAL.configure.StringEnumConfigurer("ccnepue.PROMPT_ATTENTION", I18n.t("ui.attention.pref"), an);
      ac.setValue(an[0]); option(gm, UI_TAB, ac, an[0]);
      Runnable ap = () -> ccue.ui.PromptAttention.setMode(ccue.ui.PromptAttention.Mode.valueOf(ak[Math.max(0, java.util.Arrays.asList(an).indexOf(ac.getValueString()))]));
      ap.run(); ac.addPropertyChangeListener(e -> ap.run());
    }
    ccue.vassal.FairPlaySignIn.checkAtStart();   // signed in with Discord? new games then tell Fair Play who started them (core v0.95.0)
    ccue.vassal.VassalHooks.guard("Discord status", this::startDiscord);   // the player's Discord status (core UeDiscordStatus, as CCA)
    measureGraphics();
    ccue.vassal.HangWatch.start("CCNep UE " + VERSION, () -> AutoLog.folder("x").getParentFile());   // a stalled screen writes "hang <time>.txt" to the logs folder
    computerSeatSetUp(gm);   // play against the computer (core v0.7.0 computer seat), when a computer player is here
    AutoLog.quietPrompts();   // games are logged automatically: no "Start new logfile?" question
    ccue.vassal.VassalHooks.guard("quick start", () -> quickStart(gm));
    SwingUtilities.invokeLater(() -> ccue.vassal.VassalHooks.guard("server hooks", () -> {
      VASSAL.build.module.ServerConnection sv = gm.getServer();
      if (sv != null) sv.addPropertyChangeListener(VASSAL.build.module.ServerConnection.CONNECTED, ev -> SwingUtilities.invokeLater(() -> { updateRetire(); if (Boolean.TRUE.equals(ev.getNewValue())) openChat(CHAT_ONLINE); }));   // online: a chat strip below opens to a readable height
      updateRetire();
    }));
    ccue.vassal.VassalHooks.guard("Help menu", this::addHelpMenu);   // optional start-up steps never stop the module loading
    JButton aids = new ccue.ui.ReadableButton(I18n.t("ui.panel.playerAids"));
    aids.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.module.playerAidsTip")));
    PlayerAids.game = () -> game;
    aids.addActionListener(e -> PlayerAids.show(gm.getPlayerWindow()));
    gm.getToolBar().add(aids); PreGameBar.toolbar = gm.getToolBar(); PreGameBar.game.add(aids); PreGameBar.apply();   // nothing of the game's, Vassal's or the chat off the battlefield
    // (no Play online… or Resync on the toolbar: New game › Where: Online hosts in one step, the Start Screen's Join
    // comes in, and Tools › Resync sends this copy to the others; core standards "Starting up: Learn, New game, Join, Open")
  }

  static final int CHAT_SLIM = 58, CHAT_ONLINE = 130;
  /** Open a chat strip below the game to at least h pixels (core ChatPlace: a column, window or folded line stays). */
  void openChat(int h) { ccue.ui.ChatPlace.openAtLeast(h); }
  /** One button for online play: shows VASSAL's server panel beside the game, connects, and says what to do next. */
  void playOnline() {
    GameModule gm = GameModule.getGameModule();
    openChat(CHAT_ONLINE);
    boolean shown = showServerPanel();
    VASSAL.build.module.ServerConnection server = gm.getServer();
    boolean was = server != null && server.isConnected();
    if (server != null && !was) server.setConnected(true);
    String msg = I18n.t(was ? "ui.module.onlineAlready" : "ui.module.onlineSteps");
    if (!shown) msg = msg.replace("</html>", "<br><br>" + I18n.t("ui.module.serverButton") + "</html>");
    JOptionPane.showMessageDialog(gm.getPlayerWindow(), msg, I18n.t("ui.module.playOnline"), JOptionPane.INFORMATION_MESSAGE);
  }
  boolean showServerPanel() {
    GameModule gm = GameModule.getGameModule();
    VASSAL.chat.ui.ChatServerControls sc = gm.getServerControls();
    if (sc == null) return false;
    JPanel cp = sc.getControls();
    try {
      if (cp.getTopLevelAncestor() == null) sc.toggleVisible();
      VASSAL.tools.swing.SplitPane sp = null;
      javax.swing.JSplitPane js = ccue.vassal.VassalHooks.chatSplit(sc);   // core's one door to Vassal's internals (v0.91.0)
      if (js instanceof VASSAL.tools.swing.SplitPane) sp = (VASSAL.tools.swing.SplitPane) js;
      if (sp != null) {
        sp.showRight();
        final VASSAL.tools.swing.SplitPane split = sp;
        SwingUtilities.invokeLater(() -> {
          split.revalidate();
          int w = split.getWidth();
          if (w > 900 && (split.getDividerLocation() > w - 300 || split.getDividerLocation() < 300)) split.setDividerLocation(w - 520);
        });
      } else {
        java.awt.Window w = SwingUtilities.getWindowAncestor(cp);
        if (w != null && w != gm.getPlayerWindow()) { w.setVisible(true); w.toFront(); }
      }
      return cp.getTopLevelAncestor() != null && (cp.isVisible() || (sp != null && sp.isRightVisible()));
    } catch (RuntimeException e) { return false; }
  }

  /** File › Make a video from a game log…, above the last group (Quit). VASSAL's player has no menu marker in the File
   *  menu for modules, so the item goes straight into the menu once the window has it. */
  void addFileMenuVideo() {
    addToolsMenu();
    ccue.vassal.RetireHidden.keep();   // Vassal's Retire button stays hidden (core v0.225.0)
    hookOnline();
  }
  /** The toolbar's Online button in place of Vassal's server panel (core OnlineButton v0.225.0): connect or disconnect,
   *  Join a game…, leave this game's room, Rooms and players… in a window of its own. Tried again until Vassal's button exists. */
  void hookOnline() {
    if (GraphicsEnvironment.isHeadless()) return;
    ccue.vassal.OnlineButton.Host h = new ccue.vassal.OnlineButton.Host() {
      @Override public String t(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : java.text.MessageFormat.format(ccue.vassal.OnlineButton.EN.getOrDefault(key, key).replace("'", "''"), args); }
      @Override public String joinLabel() { return I18n.t("ui.front.join"); }
      @Override public void joinGame() { CCNepUEModule.this.joinGame(); }
    };
    if (ccue.vassal.OnlineButton.hook(h)) return;
    javax.swing.Timer tm = new javax.swing.Timer(1000, null); int[] n = { 0 };
    tm.addActionListener(e -> { if (ccue.vassal.OnlineButton.hook(h) || ++n[0] > 60) tm.stop(); }); tm.start();
  }
  /** Tools: Start Screen, Sign in with Discord…, Discord notes…, Turn-based games… and Claim the game, below the line
   *  (core standards "Module utilities in Tools"; as CCA 0.1.318). */
  void addToolsMenu() {
    try {
      JMenuBar mb = GameModule.getGameModule().getPlayerWindow().getJMenuBar();
      if (mb == null) return;
      // the module's utilities below Tools' dividing line, Vassal's unused entries hidden (core ModuleMenus.Tools, v0.165.0;
      // standards "Module utilities in Tools")
      ccue.vassal.ModuleMenus.Tools t = new ccue.vassal.ModuleMenus.Tools();
      t.item(st("start.title"), null, this::showFront);
      t.startHereAsNew(I18n::t, this::previewAsNew);   // Tools › Start here as a new player (core v0.225.0): this session only, nothing saved
      t.item(ccue.vassal.FairPlaySignIn.t(I18n::t, "ui.signin.menu"), ccue.vassal.FairPlaySignIn.t(I18n::t, "ui.signin.menuTip"),
          () -> ccue.vassal.FairPlaySignIn.window(GameModule.getGameModule().getPlayerWindow(), I18n::t, null));
      t.item(I18n.t("ui.discord.notesMenu"), ccue.ui.Tip.wrap(I18n.t("ui.discord.menuTip")), () -> server.discordNotes(GameModule.getGameModule().getPlayerWindow()));
      t.item(I18n.t("ui.server.menu"), ccue.ui.Tip.wrap(I18n.t("ui.server.menuTip")), () -> server.choose(GameModule.getGameModule().getPlayerWindow()));
      JMenuItem claim = t.item(I18n.t("ui.server.claim"), null, () -> server.claim(GameModule.getGameModule().getPlayerWindow()));
      // Find an opponent… (core v0.145.0 Offer and Join, as CCM and CCN): the battle on the board put up in a room of its own
      JMenuItem offer = t.item(I18n.t("ui.offer.menu"), ccue.ui.Tip.wrap(I18n.t("ui.offer.menuTip")),
          () -> { if (game != null) OnlineOffer.open(GameModule.getGameModule().getPlayerWindow(), game.scenario, mySide() == Side.TOP ? 1 : 0); });
      t.item(I18n.t("ui.module.resync"), ccue.ui.Tip.wrap(I18n.t("ui.module.resyncTip")), this::resync);
      t.gameReport(k -> st(k), () -> showReportDialog(null));   // "Make a Game Report…" in every game (core v0.172.0)
      t.item(I18n.t("ui.film.fromLog"), ccue.ui.Tip.wrap(I18n.t("ui.film.fromLogTip")), this::videoFromLog);
      JMenu tools = t.install(mb);
      if (tools == null) return;
      tools.addMenuListener(new javax.swing.event.MenuListener() {   // greyed while they cannot be used (built once, never rebuilt)
        @Override public void menuSelected(javax.swing.event.MenuEvent e) {
          claim.setEnabled(server.mayClaim());
          offer.setEnabled(game != null && game.phase() != Game.Phase.OVER && !OnlineOffer.channels().isEmpty());
        }
        @Override public void menuDeselected(javax.swing.event.MenuEvent e) { }
        @Override public void menuCanceled(javax.swing.event.MenuEvent e) { } });
      // Window: every open window by name, to bring one back from behind the board (core WindowMenu, v0.140.0, as CCN UE)
      { String help = null; try { help = VASSAL.i18n.Resources.getString("General.help"); } catch (RuntimeException e) { }
        ccue.vassal.WindowMenu.install(mb, I18n.t("ui.window.menu"), I18n.t("ui.window.none"), help); }
    } catch (RuntimeException e) { /* Vassal's menu not as expected: the Start Screen still opens turn-based games */ }
  }

  /** Battle notes in Help, greyed with no game open. */
  final AbstractAction battleNotesAction = new AbstractAction("") {
    @Override public void actionPerformed(java.awt.event.ActionEvent e) { if (game != null) BattleNotes.show(GameModule.getGameModule().getPlayerWindow(), game); }
  };
  /** Help › Rules (core RuleBooks, standard "Every module has its rule books"): Neptune plays on the Commands & Colors:
   *  Ancients rules, so GMT's published rule book in the browser, as GMT's Fan Creation Policy asks. */
  static final ccue.vassal.RuleBooks RULE_BOOKS = new ccue.vassal.RuleBooks("ccnepue", I18n::t)
      .add("ui.rules.ancients", "", "https://www.gmtgames.com/living_rules/CC_Rules_2009.pdf");
  /** Help menu, in core's order (ModuleMenus): Rules ›, Ask AI ›, Player Aids, Battle notes, Community ›, Report an
   *  issue…, Privacy…, Update this module… (once public); About where the system puts it. */
  void addHelpMenu() {
    SwingUtilities.invokeLater(this::addFileMenuVideo);
    // Help in the standard order, built by core (ModuleMenus.Help, v0.165.0; standards "Help menu"): Neptune fills its places
    ccue.vassal.ModuleMenus.Help h = new ccue.vassal.ModuleMenus.Help();
    VASSAL.tools.menu.MenuProxy rules = new VASSAL.tools.menu.MenuProxy(I18n.t("ui.rules.menu"));
    for (ccue.vassal.RuleBooks.Book b : RULE_BOOKS.offered()) rules.add(new VASSAL.tools.menu.MenuItemProxy(new AbstractAction(I18n.t(b.labelKey)) {
      @Override public void actionPerformed(java.awt.event.ActionEvent e) { RULE_BOOKS.open(GameModule.getGameModule().getPlayerWindow(), b); }
    }));
    h.menu(ccue.vassal.ModuleMenus.Place.RULES, rules);
    // (no scenario page: commandsandcolors.net has none for Neptune)
    // Ask AI › (core AiNotebooks): the notebook for the rules and for using the module; links from vassal-module-issues ai/notebooks.json ("nep")
    h.menu(ccue.vassal.ModuleMenus.Place.ASK_AI, AI_NOTEBOOKS.menu(k -> I18n.t("ui." + k), () -> null, this::aiContext));
    h.item(ccue.vassal.ModuleMenus.Place.PLAYER_AIDS, I18n.t("ui.module.menuPlayerAids"), () -> PlayerAids.show(GameModule.getGameModule().getPlayerWindow()));
    // (no Find a copy: Neptune is an unofficial variant whose cards are not sold; Mark, 29 Dec 2026: "leave it out")
    // Battle notes: greyed with no game open (standards "Unavailable menu items"; built once, never rebuilt)
    battleNotesAction.putValue(javax.swing.Action.NAME, I18n.t("ui.module.menuBattleNotes")); battleNotesAction.setEnabled(game != null);
    h.menu(ccue.vassal.ModuleMenus.Place.OWN_AIDS, new VASSAL.tools.menu.MenuItemProxy(battleNotesAction));
    // Community ›: Neptune's topic in the commandsandcolors.net forum, BoardGameGeek's page for Ancients (Neptune's base game)
    // and Vassal's module support forum. No Rules FAQ: the site has none for Neptune
    h.links(ccue.vassal.ModuleMenus.Place.COMMUNITY, I18n.t("ui.module.menuCommunity"), new String[][] {
        { I18n.t("ui.module.menuNeptuneForum"), "https://www.commandsandcolors.net/ancients/forum-main.html?view=topic&catid=13&id=1609" },
        { I18n.t("ui.module.menuBggAncients"), "https://boardgamegeek.com/boardgame/14105/commands-colors-ancients" },
        { I18n.t("ui.module.menuVassalForum"), "https://forum.vassalengine.org/c/module-support/11" } });
    // Help › Submit ›: a scenario, a variation or a feature request, sent from the module as a request (as the other games)
    List<String> subLabels = new ArrayList<>(); List<Runnable> subRuns = new ArrayList<>();
    for (String kind : BugReports.SUBMIT_FORMS) { subLabels.add(I18n.t("ui.submit." + kind)); subRuns.add(() -> BugReports.submit(kind)); }
    h.submenu(ccue.vassal.ModuleMenus.Place.SUBMIT, I18n.t("ui.submit.menu"), subLabels, subRuns);
    h.item(ccue.vassal.ModuleMenus.Place.REPORT, I18n.t("ui.module.menuReportIssue"), BugReports::reportManually);
    h.item(ccue.vassal.ModuleMenus.Place.PRIVACY, I18n.t("ui.privacy.menu"), () -> ccue.ui.PrivacyNotice.show(GameModule.getGameModule().getPlayerWindow(), I18n::t));
    // Update this module… (core ModuleUpdate), once Neptune is released to the public
    if (updatesPublished()) h.item(ccue.vassal.ModuleMenus.Place.UPDATE, st("update.menu"), this::showUpdate);
    h.install();   // About is installed with the module's other parts (core ModuleAbout, below)
    // (Copy debug details is on More…; Credits and Licence are in About: standards "Help menu")
  }
  /** Help > Licence: LICENSE.txt from the module, in English (the legal text is not translated). */
  void showLicence() {
    String text;
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("LICENSE.txt")) { text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { text = "See LICENSE.txt in the module."; }
    JTextArea ta = new JTextArea(text, 30, 80); ta.setEditable(false); ta.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12)); ta.setCaretPosition(0);
    JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), new JScrollPane(ta), I18n.t("ui.module.menuLicence"), JOptionPane.PLAIN_MESSAGE);
  }

  /** VASSAL's "Mute module sounds" and the module's own "Sound effects" setting are kept in step both ways. */
  void syncMute(GameModule gm) {
    try {
      VASSAL.configure.Configurer mute = gm.getPrefs().getOption(VASSAL.build.module.GlobalOptions.SOUND_GLOBAL_MUTE);
      if (mute == null) return;
      boolean[] busy = { false };
      Runnable fromVassal = () -> { if (busy[0]) return; busy[0] = true; try { boolean m = Boolean.TRUE.equals(mute.getValue()); if (ViewOptions.on(ViewOptions.Opt.SOUND) == m) ViewOptions.set(ViewOptions.Opt.SOUND, !m); } finally { busy[0] = false; } };
      mute.addPropertyChangeListener(e -> fromVassal.run());
      ViewOptions.addListener(() -> { if (busy[0]) return; busy[0] = true; try { boolean m = !ViewOptions.on(ViewOptions.Opt.SOUND); if (!Boolean.valueOf(m).equals(mute.getValue())) mute.setValue(m); } finally { busy[0] = false; } });
      if (Boolean.TRUE.equals(mute.getValue())) ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    } catch (Exception | LinkageError e) { }
  }

  /**
   * Straight to the scenario chooser: when the module opens, a new game is started at once instead of VASSAL's welcome
   * wizard (setting, on by default). A player who has not yet given VASSAL a name is asked for it first.
   */
  void quickStart(GameModule gm) {
    try {
      ccue.vassal.VassalHooks.set(gm, "VASSAL.build.GameModule", "wizardSupport", new VASSAL.build.module.WizardSupport() {
        @Override public void showWelcomeWizard() {
          if (!ViewOptions.on(ViewOptions.Opt.QUICK_START)) { super.showWelcomeWizard(); return; }
          gm.getPlayerWindow().setVisible(true);
          if (!gm.isRealName()) try { new VASSAL.tools.UsernameAndPasswordDialog(gm.getPlayerWindow()).setVisible(true); } catch (Exception | LinkageError e) { }
          SwingUtilities.invokeLater(() -> { if (game == null && !gm.getGameState().isGameStarted()) gm.getGameState().setup(true); });
        }
      });
    } catch (Exception | LinkageError e) { /* another VASSAL version: its wizard as usual */ }
    // With VASSAL's welcome wizard switched off (Preferences › General) the wizard code above never runs: start the new
    // game here once the window is up, unless a saved game or log is being opened. A dialog showing at that moment (a
    // name, a message) used to cancel this for good, so the module opened on an empty window (Mark, 12 Nov 2026): now
    // it waits for the dialog to close (up to two minutes).
    final long since = System.currentTimeMillis();
    javax.swing.Timer t = new javax.swing.Timer(800, null);
    t.addActionListener(e -> {
      if (!gm.getPlayerWindow().isShowing()) return;   // still loading
      if (!ViewOptions.on(ViewOptions.Opt.QUICK_START) || game != null || gm.getGameState().isGameStarted()) { t.stop(); return; }
      if (gm.getGameFileMode() == GameModule.GameFileMode.LOADED_GAME || (gm.getGameFile() != null && !gm.getGameFile().isEmpty())) { t.stop(); return; }
      boolean dialog = false;
      for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof java.awt.Dialog && w.isShowing() && ((java.awt.Dialog) w).isModal()) dialog = true;
      if (dialog) { if (System.currentTimeMillis() - since > 120000) t.stop(); return; }   // the wizard or a name dialog is up
      t.stop();
      gm.getGameState().setup(true);
    });
    t.start();
  }

  /** Names the module had before (VASSAL keeps each module's preferences under its name), newest first. */
  static final String[] OLD_NAMES = { "Commands & Colors: Neptune Ultimate Edition" };
  /**
   * The module was renamed "Commands & Colors: Neptune - Ultimate Edition for Vassal" (Mark, 30 Dec 2026; before that "… Ultimate Edition", core v0.6.4 names; Mark, 12 Nov
   * 2026: "app name in full like CCN"): once, its preferences (player name and password, display settings) are carried
   * over from the old name, so nothing has to be set again. As CCN UE's CCNUEModule.migratePrefs.
   */
  static void migratePrefs(GameModule gm) {
    try {
      VASSAL.preferences.Prefs prefs = gm.getPrefs();
      File now = prefs.getFile();
      if (now == null) return;
      Properties mine = new Properties();   // what is saved under the module's name now
      if (now.exists()) try (FileInputStream in = new FileInputStream(now)) { mine.load(in); }
      for (String k : mine.stringPropertyNames()) if (k.startsWith("ccnepue.")) return;   // already has this module's settings
      for (String old : OLD_NAMES) {
        File f = new File(now.getParentFile(), VASSAL.preferences.Prefs.sanitize(old));
        if (!f.exists() || f.equals(now)) continue;
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(f)) { p.load(in); }
        // written to the new file at once: Vassal's Prefs.save() reads the file again and keeps only what is in it or
        // registered by then, so values held only in memory would be lost; anything already saved under the new name wins
        // (an empty value under the new name is no setting: Vassal may have written its defaults, such as an empty
        // password, before this ran, and that must not wipe the player's password and with it their seats)
        Properties merged = new Properties(); merged.putAll(p);
        for (String k : mine.stringPropertyNames()) if (!mine.getProperty(k).isEmpty() || !p.containsKey(k)) merged.setProperty(k, mine.getProperty(k));
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(now)) { merged.store(out, null); }
        Properties stored = ccue.vassal.VassalHooks.storedPrefs(prefs);
        for (String k : p.stringPropertyNames()) {
          if (!mine.getProperty(k, "").isEmpty()) continue;
          VASSAL.configure.Configurer c = prefs.getOption(k);
          if (c != null) c.setValue(p.getProperty(k)); else if (stored != null) stored.setProperty(k, p.getProperty(k));
        }
        return;   // the old file is left as it was, so an older build still finds its settings
      }
    } catch (Exception | LinkageError e) { /* the settings start afresh */ }
  }

  /** VASSAL's Retire button is hidden: the module's own side button does the same job, solo, hot-seat and online. */
  void updateRetire() {
    GameModule gm = GameModule.getGameModule();
    try {
      for (PlayerRoster r : gm.getComponentsOf(PlayerRoster.class)) {
        Object b = ccue.vassal.VassalHooks.retireButton(r);
        if (b instanceof JComponent && ((JComponent) b).isVisible()) { ((JComponent) b).setVisible(false); gm.getToolBar().revalidate(); gm.getToolBar().repaint(); }
      }
    } catch (Exception e) { /* leave it as VASSAL shows it */ }
  }

  // ---------------------------------------------------------------- GameComponent

  @Override public void setup(boolean gameStarting) {
    resetSecure();
    if (!gameStarting) {
      AutoLog.flush();   // a write still waiting is made now
      try { flow.battleLog(); flow.over.close(); ccue.ui.BannerTrack.closeAll(); ccue.ui.CardManifest.closeAll(); } catch (RuntimeException | LinkageError e) { e.printStackTrace(); }   // battle.txt beside the log (core GameFiles)
      // its test report offered, over or not, when actions were taken in it here (core standard, Mark 6 Dec 2026); modal
      try { if (game != null) TestReports.closed(this, AutoLog.current); } catch (RuntimeException | LinkageError e) { e.printStackTrace(); }
      if (panel != null) panel.closeWindows();   // the game closed: its windows close with it (the log's place is remembered)
      server.close();   // a turn-based game: stop listening to its room
      game = null; scenarioName = null; carried.clear();
      ccue.ui.WindowNames.refresh();   // no battle open: Vassal's own title back
      SwingUtilities.invokeLater(() -> { if (game == null) showFront(); });   // the game closed: back to the Start Screen
      return;
    }
    ccue.vassal.RetireHidden.keep();   // Vassal shows Retire again as a game starts (core v0.225.0)
    if (game == null) SwingUtilities.invokeLater(() -> { if (game == null) {
      TestReports.startUp();   // a game Vassal closed under last time: its report offered (once a session)
      Runnable go = () -> { if (game == null) { if (newGameNow || startAtBrowser()) { newGameNow = false; showStart(); } else showFrontCard(); } };
      if (TestReports.noticeNeeded() && !GraphicsEnvironment.isHeadless()) TestReports.notice(GameModule.getGameModule().getPlayerWindow(), go); else go.run();   // the alpha's notice first, once (as CCA and CCN)
    } });   // a new game: the scenario chooser
  }

  @Override public Command getRestoreCommand() {
    // a save holds every step received, shown or not, and applies none of the waiting ones: Vassal calls this on every
    // log write (core LogSaver's setModified), so a flush here showed the waiting steps all at once (core v0.126.0)
    if (game == null) return new NullCommand();
    List<String> h = new ArrayList<>(game.encodedHistory());
    for (ActionCmd w : showQueue.pending()) h.add(w.action);
    Command c = new VersionCmd(VERSION, minVersion(h)).append(new StateCmd(scenarioName, h));   // checked before the game is opened (core "Module versions: joining and opening")
    if (clocks != null && clocksGame != null) c = c.append(new ClocksCmd(clocksGame, clocks.encode(System.currentTimeMillis()), false));   // the clocks too (core PlayerClocks)
    if (!seatNames.isEmpty()) c = c.append(new SeatsCmd(seatNames));   // who took each seat (core standards "Seat record")
    c = c.append(timesAll());   // and the game's times
    return c;
  }
  /** The game's times (P_TIMES): merged into this computer's record when it is this game's. */
  public static final class TimesCmd extends Command {
    final String key, payload;
    TimesCmd(String key, String payload) { this.key = key == null ? "" : key; this.payload = payload == null ? "" : payload; }
    @Override protected void executeCommand() { ccue.results.GameTimes.merge(key, payload); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** The whole times record of the game in play (an empty command when there is none). */
  static Command timesAll() { String k = ccue.results.GameTimes.key(); return k.isEmpty() ? new NullCommand() : new TimesCmd(k, ccue.results.GameTimes.all()); }
  static String firstAction(Game g) { return g == null || g.historySize() == 0 ? "" : g.encodedHistory().get(0); }
  static boolean onServer() { GameModule gm = GameModule.getGameModule(); return gm != null && gm.getServer() != null && gm.getServer().isConnected(); }
  /** Time the game's new actions here, now (not while a log is stepped through: those carry their own times), and keep a
   *  hand-begun log's record current. received: an action that arrived; with no one else online it came from a log being
   *  stepped through (its steps may still be shown after Vassal's stepping ends), so it keeps the time the file carries. */
  void timesNow(boolean received) {
    if (game == null) return;
    boolean stepped = replayingLog() || received && !onServer();
    ccue.results.GameTimes.seen(firstAction(game), game.historySize(), stepped);
    timesIntoLog();
  }
  private String logBase; private Object logSet;
  /** A log begun by hand (play by email): its starting state gets the game's times as they are now, as the automatic log
   *  does at each save (AutoLog.flush), so the file holds every move's time when Vassal writes it. Through core VassalHooks. */
  void timesIntoLog() {
    if (AutoLog.current != null) return;   // the automatic log does this itself
    GameModule gm = GameModule.getGameModule(); VASSAL.build.module.BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    if (bl == null || !bl.isLogging() || bl.isReplaying() || ccue.results.GameTimes.key().isEmpty()) return;
    try {
      Object cur = ccue.vassal.VassalHooks.get(bl, "VASSAL.build.module.BasicLogger", "beginningState");
      if (!(cur instanceof Command)) return;
      if (cur != logSet) logBase = gm.encode((Command) cur);   // a log begun since: its own starting state
      Command c = logBase == null ? null : gm.decode(logBase);
      if (c == null) return;
      c.append(timesAll());
      if (ccue.vassal.VassalHooks.set(bl, "VASSAL.build.module.BasicLogger", "beginningState", c)) logSet = c;
    } catch (RuntimeException e) { /* the times stay in the next save */ }
  }

  // ---------------------------------------------------------------- encoding

  @Override public String encode(Command c) {
    if (c instanceof ActionCmd) return P_ACTION + ((ActionCmd) c).side + "\t" + ((ActionCmd) c).action;
    if (c instanceof SeatsCmd) { StringBuilder b = new StringBuilder(P_SEATS); for (Map.Entry<String, String> e : ((SeatsCmd) c).names.entrySet()) { if (b.length() > P_SEATS.length()) b.append('\u0002'); b.append(e.getKey()).append('\u0001').append(e.getValue()); } return b.toString(); }
    if (c instanceof VersionCmd) return P_VERSION + ((VersionCmd) c).made + "\t" + ((VersionCmd) c).min;
    if (c instanceof StateCmd) { StateCmd s = (StateCmd) c; return P_STATE + withText(s.scenario) + "\t" + String.join("\u0001", s.history); }
    if (c instanceof RequestCmd) { RequestCmd r = (RequestCmd) c; return P_REQUEST + r.id + "\t" + r.kind + "\t" + r.from + "\t" + r.payload; }
    if (c instanceof ReplyCmd) { ReplyCmd r = (ReplyCmd) c; return P_REPLY + r.id + "\t" + r.accepted; }
    if (c instanceof LosCmd) { LosCmd l = (LosCmd) c; return P_LOS + l.who + "\t" + l.from + "\t" + l.to; }
    if (c instanceof TimesCmd) return P_TIMES + ((TimesCmd) c).key + "\t" + ((TimesCmd) c).payload;
    if (c instanceof ClocksCmd) { ClocksCmd k = (ClocksCmd) c; return P_CLOCKS + k.game.replace('\t', ' ') + "\t" + k.record + "\t" + (k.said ? "1" : "0"); }
    if (c instanceof PointerCmd) { PointerCmd p = (PointerCmd) c; return P_POINTER + p.who + "\t" + p.where + "\t" + p.x + "\t" + p.y + "\t" + (p.flash ? 1 : 0) + "\t" + (p.on ? 1 : 0); }
    if (c instanceof PointMarkCmd) { PointMarkCmd p = (PointMarkCmd) c; return P_POINTMARK + p.who + "\t" + p.where + "\t" + p.x + "\t" + p.y + "\t" + (p.live ? 1 : 0); }
    return null;
  }

  @Override public Command decode(String s) {
    if (s.startsWith(P_ACTION)) { String[] p = s.substring(P_ACTION.length()).split("\t", 2); return new ActionCmd(p[0], p[1]); }
    if (s.startsWith(P_SEATS)) { Map<String, String> m = new TreeMap<>(); String body = s.substring(P_SEATS.length()); if (!body.isEmpty()) for (String e : body.split("\u0002")) { int i = e.indexOf('\u0001'); if (i > 0) m.put(e.substring(0, i), e.substring(i + 1)); } return new SeatsCmd(m); }
    if (s.startsWith(P_VERSION)) { String[] p = s.substring(P_VERSION.length()).split("\t", 2); return new VersionCmd(p[0], p.length > 1 ? p[1] : p[0]); }
    if (s.startsWith(P_STATE)) {
      String[] p = s.substring(P_STATE.length()).split("\t", 2);
      List<String> h = p.length < 2 || p[1].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(p[1].split("\u0001")));
      return new StateCmd(carry(p[0]), h);
    }
    if (s.startsWith(P_REQUEST)) { String[] p = s.substring(P_REQUEST.length()).split("\t", 4); return new RequestCmd(p[0], p[1], p[2], p.length > 3 ? p[3] : ""); }
    if (s.startsWith(P_REPLY)) { String[] p = s.substring(P_REPLY.length()).split("\t", 2); return new ReplyCmd(p[0], Boolean.parseBoolean(p[1])); }
    if (s.startsWith(P_TIMES)) { String[] p = s.substring(P_TIMES.length()).split("\t", 2); return new TimesCmd(p[0], p.length > 1 ? p[1] : ""); }
    if (s.startsWith(P_CLOCKS)) { String[] p = s.substring(P_CLOCKS.length()).split("\t", -1); return p.length < 3 ? null : new ClocksCmd(p[0], p[1], "1".equals(p[2])); }
    if (s.startsWith(P_LOS)) { String[] p = s.substring(P_LOS.length()).split("\t", -1); return p.length < 3 ? null : new LosCmd(p[0], p[1], p[2]); }
    if (s.startsWith(P_POINTER)) { String[] p = s.substring(P_POINTER.length()).split("\t", -1); if (p.length < 6) return null;
      try { return new PointerCmd(p[0], p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3]), p[4].equals("1"), p[5].equals("1")); } catch (NumberFormatException e) { return null; } }
    if (s.startsWith(P_POINTMARK)) { String[] p = s.substring(P_POINTMARK.length()).split("\t", -1); if (p.length < 5) return null;
      try { return new PointMarkCmd(p[0], p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3]), p[4].equals("1")); } catch (NumberFormatException e) { return null; } }
    return null;
  }

  /** A line of sight thread from another player (P_LOS): shown on this board for a while. Never logged. */
  public static final class LosCmd extends Command {
    final String who, from, to;
    LosCmd(String who, String from, String to) { this.who = who == null ? "" : who; this.from = from; this.to = to; }
    @Override protected void executeCommand() {
      if (instance == null || instance.panel == null || instance.replayingLog()) return;
      try { Board.Hex a = Board.parse(from), b = Board.parse(to); SwingUtilities.invokeLater(() -> instance.panel.board().losFrom(who, a, b)); } catch (RuntimeException e) { }
    }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** A line of sight thread drawn with Cmd / Ctrl held: to the other players online. */
  @Override public void shareLos(Board.Hex from, Board.Hex to) {
    if (from == null || to == null) return;
    try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new LosCmd(myName(), from.toString(), to.toString())); } catch (RuntimeException e) { }
  }
  /** Another player's pointer (P_POINTER): shown here as a pointing finger. Never logged. */
  public static final class PointerCmd extends Command {
    final String who, where; final double x, y; final boolean flash, on;
    PointerCmd(String who, String where, double x, double y, boolean flash, boolean on) { this.who = who; this.where = where; this.x = x; this.y = y; this.flash = flash; this.on = on; }
    @Override protected void executeCommand() { if (instance != null && !instance.replayingLog()) ccue.ui.Pointer.show(who, where, x, y, flash, on); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** A pointer flash in the log (P_POINTMARK): shown while the log is stepped through, when the display option is on. */
  public static final class PointMarkCmd extends Command {
    final String who, where; final double x, y;
    /** Made with another player at the table, live (not by email). */
    final boolean live;
    PointMarkCmd(String who, String where, double x, double y, boolean live) { this.who = who; this.where = where; this.x = x; this.y = y; this.live = live; }
    @Override protected void executeCommand() { if (instance != null && instance.replayingLog() && ViewOptions.on(live ? ViewOptions.Opt.LOG_POINTERS : ViewOptions.Opt.LOG_POINTERS_EMAIL)) ccue.ui.Pointer.markFromLog(who, where, x, y); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** The pointer (core Pointer, as CCA UE): live to the other players online, and its flashes into the log. */
  void installPointer() {
    ccue.ui.Pointer.install(new ccue.ui.Pointer.Link() {
      public void send(String where, double x, double y, boolean flash, boolean on) {
        try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new PointerCmd(me(), where, x, y, flash, on)); } catch (RuntimeException e) { }
      }
      public void mark(String where, double x, double y) {
        if (game == null || game.historySize() == 0 || replayingLog() || observer()) return;
        try { GameModule.getGameModule().sendAndLog(new PointMarkCmd(me(), where, x, y, livePlayersHere())); } catch (RuntimeException e) { }
      }
      public String me() { return myName(); }
    });
  }
  /** Another player who holds a side is connected here now: the game is played live, not by email (pointer flashes in
   *  its log are hidden on playback unless chosen, as CCA UE). */
  boolean livePlayersHere() {
    try {
      if (GameModule.getGameModule().getServer() == null || !GameModule.getGameModule().getServer().isConnected()) return false;
      String me = myName();
      for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
        for (PlayerRoster.PlayerInfo pi : pr.getPlayers())
          if (pi.playerName != null && !pi.playerName.equals(me) && sideOfRoster(pi.getSide()) != null) return true;
    } catch (RuntimeException e) { }
    return false;
  }
  /** The side a player at the table holds, by name (the pointer's colour and edge). */
  @Override public Side sideOfPlayer(String who) {
    if (who == null) return null;
    try {
      for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
        for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (who.equals(pi.playerName)) return sideOfRoster(pi.getSide());
    } catch (RuntimeException e) { }
    return null;
  }

  // ---------------------------------------------------------------- commands

  /** One player input. Executed on receiving clients and on log replay; the sender has already applied it. */
  public static final class ActionCmd extends Command {
    final String side, action;
    ActionCmd(String side, String action) { this.side = side; this.action = action; }
    @Override protected void executeCommand() { if (instance != null) instance.receive(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public String getDetails() { return action; }
  }
  /** The scenario field of a whole-game state: the code; for one of the player's own scenarios (My scenarios) the code,
   *  \u0002 and its text (Base64), so the other players and a later save need not have the file (as CCN UE carries it). */
  String withText(String code) {
    String t = code == null ? null : textFor(code);
    if (t == null || !ownScenario(t)) return code;
    return code + "\u0002" + java.util.Base64.getEncoder().encodeToString(t.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }
  /** A state's scenario field read: its carried text (if any) kept for this game, and the code. */
  static String carry(String field) {
    int k = field.indexOf('\u0002'); if (k < 0) return field;
    String code = field.substring(0, k);
    try { String t = new String(java.util.Base64.getDecoder().decode(field.substring(k + 1)), java.nio.charset.StandardCharsets.UTF_8); if (instance != null) instance.carried.put(code, t); }
    catch (IllegalArgumentException e) { }
    return code;
  }
  static boolean ownScenario(String text) { try { return ccnepue.engine.ScenarioWriter.saved(Scenario.parse(text)); } catch (RuntimeException e) { return false; } }
  @Override public boolean canSaveScenario() { return game != null; }
  /** Save scenario (core standards, as CCA UE): asks for its name and designer, writes Documents/CCNepUE Scenarios/<code>.txt
   *  (ScenarioWriter) and lists it in the scenario browser under My scenarios. Nothing is sent to the other players: it
   *  is the player's own file (a game started from it carries its text). */
  @Override public void saveScenario() {
    Game g = game; if (g == null || !g.beforeFirstCard()) return;
    JTextField nameF = new JTextField(I18n.t("ui.scenario.copyOf", g.scenario.name), 28), byF = new JTextField(localName(), 28);
    int ok = JOptionPane.showConfirmDialog(holder, new Object[] { I18n.t("ui.scenario.name"), nameF, I18n.t("ui.scenario.designer"), byF, I18n.t("ui.scenario.saveNote") },
        I18n.t("ui.scenario.save"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (ok != JOptionPane.OK_OPTION || nameF.getText().trim().isEmpty()) return;
    String code = ccnepue.engine.ScenarioWriter.newCode(java.time.LocalDateTime.now());
    try {
      java.io.File f = UserScenarios.save(code, ccnepue.engine.ScenarioWriter.write(g, code, nameF.getText(), byF.getText()));
      Scenarios.reload();
      JOptionPane.showMessageDialog(holder, I18n.t("ui.scenario.saved", nameF.getText().trim(), f.getPath()), I18n.t("ui.scenario.save"), JOptionPane.INFORMATION_MESSAGE);
    } catch (Exception e) {
      JOptionPane.showMessageDialog(holder, I18n.t("ui.scenario.saveFailed", String.valueOf(e.getMessage())), I18n.t("ui.scenario.save"), JOptionPane.ERROR_MESSAGE);
    }
  }
  /** Whole-game state: scenario code + action history (saves, joins, resync, undo). */
  // ---------------------------------------------------------------- module versions (as CCA UE #47; core standards
  // "Module versions: joining and opening")
  static final String P_VERSION = "CCNEPUEV\t";
  // ---------------------------------------------------------------- seat record (core standards "Seat record", as CCN)
  static final String P_SEATS = "CCNEPUE6\t";   // not "S": that is the state
  /** Who took each seat (roster side to name), sent with each seat taken and saved after the state. */
  public static final class SeatsCmd extends Command {
    final Map<String, String> names;
    SeatsCmd(Map<String, String> names) { this.names = new TreeMap<>(names); }
    @Override protected void executeCommand() { if (instance != null) { instance.seatNames.clear(); instance.seatNames.putAll(names); } }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** Who took each seat, by roster side (P_SEATS): the module's own record, saved with the game. */
  final Map<String, String> seatNames = new TreeMap<>();
  /** Same password as the seat's recorded holder, who is someone else: Vassal keys each seat to the password, so this
   *  screen would be taken for that player. Watched only, here, until the player sets a password of their own; the
   *  roster is never touched (it is the seated player's). */
  volatile String seatClash;
  /** The side Vassal's roster gives this screen, or Observer while its password clashes with a seated player's. */
  String rosterSide() { return seatClash != null ? PlayerRoster.OBSERVER : PlayerRoster.getMySide(); }
  /** The recorded holder of the seat Vassal's roster gives this screen (by its password), when that is another name. */
  String recordedHolder() {
    String side = PlayerRoster.getMySide(); if (side == null || side.equals(PlayerRoster.OBSERVER)) return null;
    String n = seatNames.get(side); return n == null || n.equals(localName()) ? null : n;
  }
  /** "This seat is Ann's and your password matches: are you Ann?" Yes (a renamed player): the seat is recorded under
   *  this name, logged. No: this screen watches (seatClash). Returns true when the seat is this player's. */
  boolean askHolder(String rec) {
    String side = PlayerRoster.getMySide(), sd = ScenarioBrowser.sideText(toChoice(side), game == null ? null : game.scenario);
    int a = JOptionPane.showConfirmDialog(holder, I18n.t("ui.seat.areYou", rec, sd), I18n.t("ui.join.samePasswordTitle"), JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (a == JOptionPane.YES_OPTION) {
      Map<String, String> seats = new TreeMap<>(seatNames); seats.put(side, localName());
      Command c = new SeatsCmd(seats); c.execute(); GameModule.getGameModule().sendAndLog(c);
      return true;
    }
    seatClash = rec; if (panel != null) panel.refresh(); clashNote(false);
    return false;
  }
  /** Joined a table: the seat Vassal gives this screen checked against the record. The holder at the table under
   *  another name is a clash (this screen watches); not there, asked. Returns true when a seat may be offered. */
  boolean seatCheckJoin() {
    seatClash = null;
    String rec = recordedHolder(); if (rec == null) return true;
    for (VASSAL.chat.Player p : Lobby.others()) if (rec.equals(p.getName())) { seatClash = rec; if (panel != null) panel.refresh(); clashNote(true); return false; }
    return askHolder(rec);
  }
  /** A game opened here (a save or log): the seat Vassal gives this screen by its password checked against who took it. */
  void seatOwnerSoon() {
    if (!Lobby.others().isEmpty()) return;
    javax.swing.Timer t = new javax.swing.Timer(1500, e -> {
      if (game == null || replayingLog() || seatClash != null || !Lobby.others().isEmpty()) return;
      String rec = recordedHolder(); if (rec != null) askHolder(rec);
    });
    t.setRepeats(false); t.start();
  }
  void clashNote() { clashNote(!Lobby.others().isEmpty()); }
  void clashNote(boolean atTable) {
    String side = PlayerRoster.getMySide(), sd = side == null ? "" : ScenarioBrowser.sideText(toChoice(side), game == null ? null : game.scenario);
    JOptionPane.showMessageDialog(holder, I18n.t(atTable ? "ui.join.samePassword" : "ui.seat.notYours", seatClash, sd), I18n.t("ui.join.samePasswordTitle"), JOptionPane.WARNING_MESSAGE);
  }
  /** The module a game was made with and the oldest that can play it: sent and saved just before the game's state (older
   *  modules ignore it). A module older than the game's oldest refuses it in plain words instead of failing part-way. */
  public static final class VersionCmd extends Command {
    final String made, min;
    VersionCmd(String made, String min) { this.made = made; this.min = min; }
    @Override protected void executeCommand() { if (instance != null) instance.versionAhead = this; }
    @Override protected Command myUndoCommand() { return null; }
  }
  VersionCmd versionAhead;
  /** The oldest module that can play a game: from the options in its start and the steps it uses, each with the version
   *  that brought it in. */
  static String minVersion(List<String> history) { return Versions.needs(history, VERSION); }   // core RuleVersions (v0.249.0): the list is engine Versions
  static String max(String a, String b) { return ccue.ui.FrontDoor.compareVersions(b, a) > 0 ? b : a; }
  /** This module refused the game in front of it as too new: said once, not again each time the table sends it. */
  boolean refusedGame;
  boolean versionOk() {
    VersionCmd v = versionAhead; versionAhead = null;
    if (v == null || ccue.ui.FrontDoor.compareVersions(v.min, VERSION) <= 0) { refusedGame = false; return true; }
    if (refusedGame) return false;
    refusedGame = true;
    String msg = I18n.t("ui.version.needs", v.min, VERSION);
    GameModule.getGameModule().warn(msg);
    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(holder, "<html><body style='width:380px'>" + msg.replace("&", "&amp;").replace("<", "&lt;") + "</body></html>", I18n.t("ui.version.title"), JOptionPane.WARNING_MESSAGE));
    return false;
  }

  public static final class StateCmd extends Command {
    final String scenario; final List<String> history;
    StateCmd(String scenario, List<String> history) { this.scenario = scenario; this.history = history; }
    @Override protected void executeCommand() { if (instance != null) instance.loadState(scenario, history); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** Ask the opponent's client (an override's agreement, a secure roll). Sent to others only (never logged). */
  public static final class RequestCmd extends Command {
    final String id, kind, from, payload;
    RequestCmd(String id, String kind, String from, String payload) { this.id = id; this.kind = kind; this.from = from; this.payload = payload; }
    @Override protected void executeCommand() { if (instance != null) instance.onRequest(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  public static final class ReplyCmd extends Command {
    final String id; final boolean accepted;
    ReplyCmd(String id, boolean accepted) { this.id = id; this.accepted = accepted; }
    @Override protected void executeCommand() { if (instance != null) instance.onReply(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }

  // ---------------------------------------------------------------- state handling

  /** The name a scenario's logs are filed under: "Akragas - 406 BC". */
  /** A log being stepped through (VASSAL's replay), not a game played here. */
  @Override public boolean replayingLog() { GameModule gm = GameModule.getGameModule(); return gm != null && gm.getBasicLogger() != null && gm.getBasicLogger().isReplaying(); }
  /** The computer opponent's name (the UE modules other than CCN and CCA). */
  static final String BOT_NAME = "Varrobot";
  /** A side's player for the log's name (as CCA UE): the computer, the seat's player, the name given for it, or "Open". */
  String logPlayer(Side s) {
    if (game == null) return "Open";
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(game.options());
    if (c != null && s.name().equals(c.side)) return BOT_NAME;
    String n = playerName(s);
    if (n == null || n.trim().isEmpty()) for (String o : game.options()) if (o.startsWith("BY:" + s.name() + ":")) { String[] f = o.split(":", 4); if (f.length == 4) n = f[3]; }
    return n == null || n.trim().isEmpty() ? "Open" : n;
  }
  /** The open battle's code and key for window names ("N01 3fa9c2"; the code alone before its first action), or null. */
  String battleId() {
    if (game == null) return null;
    String k = gameKey(game);
    return (game.scenario.code + (k.isEmpty() ? "" : " " + k)).trim();
  }
  /** The game's key: six hex digits of the SHA-256 of its first action, so every player's report of the game carries the same one. */
  static String gameKey(Game g) {
    java.util.List<String> h = g == null ? null : g.encodedHistory();
    String first = h == null || h.isEmpty() ? null : h.get(0);
    if (first == null || first.isEmpty()) return "";
    try {
      byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(first.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder x = new StringBuilder(); for (int i = 0; i < 3; i++) x.append(String.format("%02x", d[i]));
      return x.toString();
    } catch (java.security.NoSuchAlgorithmException e) { return ""; }
  }
  String logName() { return game == null ? scenarioName : game.scenario.name + (game.scenario.date.isEmpty() ? "" : " - " + game.scenario.date); }

  void loadState(String scen, List<String> history) {
    if (!versionOk()) return;   // a game this module is too old for
    showQueue.clear();   // the whole game comes with the state: steps still waiting are in it or replaced
    rebuildWhy = null;
    String text = textFor(scen);
    if (text == null) { GameModule.getGameModule().warn(I18n.t("ui.module.unknownScenario", scen)); return; }
    if (game != null && scen.equals(scenarioName) && !replayingLog()) {   // an undo (here or at another seat): its steps leave the VASSAL log, kept beside it (as CCA UE)
      List<String> h = game.encodedHistory();
      if (!history.isEmpty() && history.size() < h.size() && h.subList(0, history.size()).equals(history)) AutoLog.undone(history.size(), new ArrayList<>(h.subList(history.size(), h.size())));
    }
    boolean another = game == null || !scen.equals(scenarioName) || !history.isEmpty() && !history.get(0).equals(game.firstAction());
    if (another) { seatNames.clear(); seatClash = null; }   // another game: its own record follows, if it has one
    try {
      game = Game.replay(Scenario.parse(text), history).liveDice();   // the live game: real chance from here on, not replay's fixed Random(0)
      if (game.historySize() > 0) ccue.results.GameTimes.game(firstAction(game));   // its times (the record read with it merges in)
      scenarioName = scen;
      ccue.ui.WindowNames.refresh();
      if (another && scen != null && ccnepue.ui.ScenarioBrowser.recent != null) ccnepue.ui.ScenarioBrowser.recent.played(scen);   // a saved game or log opened to play on: Recently played
      if (computer != null) computer.cancel();   // a choice being made for the old state is dropped
    } catch (RuntimeException ex) {
      rebuildWhy = I18n.err(game, ex);
      GameModule.getGameModule().warn(I18n.t("ui.module.rebuildFailed", rebuildWhy));
      return;
    }
    SwingUtilities.invokeLater(() -> {
      showGame(); if (game != null && game.historySize() > 0) { AutoLog.begin(logName()); AutoLog.flushSoon(); }
      if (another && game != null && game.historySize() > 0 && !onServer()) ccue.results.GameTimes.resumed(firstAction(game), game.historySize());   // a save or log opened to play on: a new session from the next move here
      if (seatOffer && !serverOpening) { seatOffer = false; SwingUtilities.invokeLater(() -> { if (seatCheckJoin() && liveTable() == null) changeSide(); }); }
      else if (another && !replayingLog()) seatOwnerSoon();   // a save or log opened here: the seat its password gives checked   // joined a game online: take a seat (at a Table: its window seats him)
    });
  }

  // ---------------------------------------------------------------- steps shown in turn (cause before effect)
  /**
   * Steps from the other player and from a log being stepped through, waiting their turn: each is applied only once the
   * board has taken in and shown the one before (its dice landed, hits fallen, moves made, sounds heard), as CCA and CCN
   * UE (core standard "A cause is seen before its effect"; ccue.show.StepQueue with this board's gate, ShowSteps).
   * On the event thread.
   */
  final ccue.show.StepQueue<ActionCmd> showQueue = ccnepue.ui.ShowSteps.queue(
      () -> panel == null || game == null || panel.board().caughtUp(),
      () -> panel != null && game != null && (panel.board().busy() || ccnepue.ui.Sounds.pending()),
      c -> { if (game != null) applyReceived(c); }, System::currentTimeMillis);
  /** Steps are waiting their turn. */
  boolean stepsWaiting() { return showQueue.waiting(); }
  /** Every step waiting applied now, in order (before a save, an undo, this player's own step). */
  void showAll() { showQueue.flush(); }
  void receive(ActionCmd c) {
    refusedWhy = null;
    if (game == null) { GameModule.getGameModule().warn(I18n.t("ui.module.actionBeforeSetup")); return; }
    if (panel != null && SwingUtilities.isEventDispatchThread() && ViewOptions.on(ViewOptions.Opt.ANIMATION) && !GraphicsEnvironment.isHeadless()) { showQueue.offer(c); return; }
    showAll();
    applyReceived(c);
  }
  /** One step from the other player or a log, applied here. */
  void applyReceived(ActionCmd c) {
    refusedWhy = null;
    if (game == null) return;
    try {
      Action a = Action.decode(c.action);
      game.applyRecorded(a);
      timelineAction(false);
      checkSecured(a);
    } catch (RuntimeException ex) {
      refusedWhy = I18n.err(game, ex);
      GameModule.getGameModule().warn(I18n.t("ui.module.outOfStep", refusedWhy));
    }
    SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); AutoLog.flushSoon(); ccue.vassal.UeDiscordStatus.changed(); });
  }

  /** Options chosen in the browser for a game set out and not yet started. */
  Set<String> pendingOptions;
  void startNew(String code, Set<String> options) {
    String text = textFor(code);
    if (text == null) return;
    scenarioName = code; game = new Game(Scenario.parse(text));
    ccue.ui.WindowNames.refresh();
    if (ccnepue.ui.ScenarioBrowser.recent != null) ccnepue.ui.ScenarioBrowser.recent.played(code);   // Recently played (core v0.262.0)
    // set out on the battlefield, with its tour if wanted; nothing is dealt or rolled until "Start game"
    pendingOptions = new TreeSet<>(options);
    startManual = pendingOptions.remove(ccnepue.ui.ScenarioBrowser.PLAY_MANUAL);   // set out by the rules, then the whole table in Manual (as CCA UE #32)
    if (panel != null) panel.resetTour();
    showGame();
  }
  @Override public boolean toursOff() { return Tours.off(); }
  @Override public void setToursOff(boolean off) { Tours.setOff(off); }
  @Override public boolean tourWanted() { return scenarioName != null && Tours.wanted(scenarioName); }
  /** "Start game" on the set-out battlefield or at the end of the tour. */
  @Override public void startGame() {
    if (game == null || game.historySize() > 0 || pendingOptions == null) return;
    ccue.table.TableHost th = liveTable();
    if (th != null && !th.record().started) { panelFlash(I18n.t("ui.table.startAtTable")); if (table != null) table.showWindow(); return; }   // the Table's Start comes first
    Set<String> o = pendingOptions; pendingOptions = null;
    beginGame(game, o);
  }
  void beginGame(Game g, Set<String> options) {
    final boolean solo = mySide() == null || ccue.seat.SeatPlayers.choice(options) != null || computerGame();
    // two players: both sign in with Discord (Mark, 31 Dec 2026: "make it mandatory", solo aside)
    if (!solo && !options.contains(ccue.vassal.FairPlaySignIn.OPTION)) {
      Set<String> so = new TreeSet<>(options); so.add(ccue.vassal.FairPlaySignIn.OPTION);
      ccue.vassal.FairPlaySignIn.gate(holder, I18n::t, () -> beginGame(g, so), () -> { pendingOptions = options; if (panel != null) panel.refresh(); });
      return;
    }
    if (options.contains("SECURE_DICE")) {   // secure dice from the UE dice service: register the game; the opening deal comes from it too
      Set<String> o = new TreeSet<>(options); o.remove("SECURE_DICE");
      serviceBusy = true; waitKey = "ui.module.serviceWaiting"; panelFlash(I18n.t(waitKey));
      String label = logName();   // the scenario and its date only: never GameModule.getUserId(), the VASSAL password (core docs/fair-play.md)
      final boolean hide = HiddenPlay.wanted(g.scenario, o, mySide() != null);   // hidden hands (Mark, 22 Nov 2026): on with the service's dice, two players, never against the computer
      final Side me = mySide(); final ccue.engine.Hands.SeatKey[] handKey = new ccue.engine.Hands.SeatKey[1];
      new Thread(() -> {
        String gid = null; Exception err = null; boolean dealt = false;
        try { gid = DiceService.newGame(label, solo); } catch (Exception e) { err = e; }
        if (gid != null && hide) {   // the service deals the Command cards: registered with the deck and both seats
          Set<String> ho = new TreeSet<>(o); ho.add("DICE:" + gid); ho.add(HiddenHands.OPTION);
          try { HiddenPlay.register(gid, g.scenario, ho); handKey[0] = hidden.claimNew(gid, me); dealt = true; } catch (Exception e) { System.err.println("CCNepUE: hidden hands not used (" + e + ")"); }
        }
        final String id = gid; final Exception fail = err; final boolean hid = dealt;
        SwingUtilities.invokeLater(() -> {
          serviceBusy = false;
          if (id == null) {
            // sign-in needed or banned: said as it is, not "could not be reached" (core v0.95.0)
            if (ccue.vassal.FairPlaySignIn.signIn(fail) || ccue.vassal.FairPlaySignIn.banned(fail)) {
              panelFlash(ccue.vassal.FairPlaySignIn.why(I18n::t, fail));
              beginGame(g, o);
              SwingUtilities.invokeLater(() -> ccue.vassal.FairPlaySignIn.refused(fail, holder, I18n::t, null));
              return;
            }
            int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.module.serviceDown", fail == null ? "" : fail.getMessage()), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION);
            if (ok == JOptionPane.YES_OPTION) beginGame(g, o); else pendingOptions = options;
            return;
          }
          o.add("DICE:" + id); serviceHigh = 0;
          o.remove(HiddenPlay.NO_OPTION); if (hid) { o.add(HiddenHands.OPTION); o.add(HiddenHands.PROOF); if (HiddenPlay.tied(id)) o.add(HiddenHands.ROLLS); hidden.starting(id, me, handKey[0]); } else if (hide) panelFlash(I18n.t("ui.hidden.notUsed"));
          serviceRoll(Game.startAction(o), o);
        });
      }, "ccnepue-dice").start();
      return;
    }
    Set<String> plain = new TreeSet<>(options); plain.remove(HiddenPlay.NO_OPTION);
    g.start(plain);
    afterStart();
  }
  void startWith(Action start) {
    if (start.args.contains(HiddenHands.OPTION)) {   // hidden hands: the opening deal from the service
      try { game.applyRecorded(start); }
      catch (HiddenHands.Need n) {
        String gid = null; for (String o : start.args) if (o.startsWith("DICE:")) gid = o.substring(5);
        hidden.resolve(game, gid, start, n, () -> { try { startWith(start); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }, ex -> panelFlash(I18n.t("ui.hidden.serviceDown", String.valueOf(ex.getMessage()))));
        return;
      }
    } else game.applyRecorded(start);
    afterStart();
  }
  // ---------------------------------------------------------------- results recording (cc-ue-core docs/results.md)
  /** The next log to begin is for a game started on this computer (its START was made here), not a loaded one. */
  boolean startedHere;
  /** A log file has begun: the timeline starts (a new game here) or resumes (a game loaded or received), with the seats. */
  void timelineBegan() {
    ccue.ui.WindowNames.refresh();   // the battle's key is known from its first action
    ccnepue.results.TimelineRecorder r = AutoLog.recorder; if (r == null || game == null) return;
    if (startedHere && game.historySize() == 1) r.action(0, true); else r.resume(game.historySize());
    startedHere = false;
    recordSeats();
  }
  /** After an action was applied here: made on this computer (local) or received. */
  void timelineAction(boolean local) {
    timesNow(!local);   // in the game's own files (core GameTimes)
    ccnepue.results.TimelineRecorder r = AutoLog.recorder; if (r == null || game == null) return;
    r.action(game.historySize() - 1, local);
  }
  /** The seats this computer's player holds from now on ("*" for a whole side). */
  void recordSeats() {
    ccnepue.results.TimelineRecorder r = AutoLog.recorder; if (r == null || game == null || observer()) return;
    int n = Seats.players(game);
    for (Side s : Side.values()) {
      if (!canAct(s)) continue;
      String held = seats(s);
      r.seats(game.historySize(), s.name(), n <= 2 || held.equals(Seats.ALL) ? "*" : held);
    }
  }
  /** The chooser's Play in Manual: the battle set out by the rules, then the whole table in Manual from the first move. */
  boolean startManual;
  void afterStart() {
    startedHere = true;
    if (startManual) { startManual = false; SwingUtilities.invokeLater(() -> {
      if (game != null && !game.allManual()) try { requestOverride(new Action(Action.Type.OVERRIDE, "MANUAL", "ALL", "1", I18n.t("ui.manual.startedIn"))); } catch (IllegalArgumentException e) { }
      if (panel != null) panel.refresh();
    }); }
    Tours.played(scenarioName);
    ccue.results.GameTimes.game(firstAction(game)); timesNow(false);   // timed from the start
    GameModule.getGameModule().sendAndLog(new VersionCmd(VERSION, minVersion(game.encodedHistory())).append(new StateCmd(scenarioName, game.encodedHistory())));   // the opening deal travels with it
    showGame();
    String ln = logName();
    SwingUtilities.invokeLater(() -> AutoLog.begin(ln));   // every game is logged (Documents/C&C Ultimate Edition for Vassal/Neptune)
    server.afterStart();   // by email: held online from here (or, against Varrobot, saved as before)
  }

  /** Send our full state to everyone (recovery if clients drift). */
  public void resync() {
    if (game == null) return;
    GameModule.getGameModule().sendAndLog(new VersionCmd(VERSION, minVersion(game.encodedHistory())).append(new StateCmd(scenarioName, game.encodedHistory())));
    GameModule.getGameModule().warn(I18n.t("ui.module.resyncSent"));
  }

  // ---------------------------------------------------------------- UI

  void show(String card) {
    PreGameBar.card(card);   // the toolbar and chat on the battlefield only (sets ChatPlace.offBoard too)
    battleNotesAction.setEnabled("game".equals(card) && game != null);   // Help › Battle notes greyed off the battlefield   // no chat on the Start Screen or the chooser: Window › Chat greyed there, F4 does nothing (core v0.158.0)
    ((CardLayout) holder.getLayout()).show(holder, card); holder.revalidate(); holder.repaint();
    shownCard = card; SwingUtilities.invokeLater(() -> fitWindow(card));   // core standards "launch fit", as CCN
  }
  /** The page shown last ("front", "start", "game"). */
  volatile String shownCard;
  /**
   * The window fits the page it shows (Mark, 9 Dec 2026: "when a module launches it should display it's window at the
   * lesser of max screen bound (height or width) and 'to fit' the contents of the panel being displayed"; core standards
   * "The window fits the page at launch", from CCN): the Start Screen and the browser get the room they ask for, no more
   * than the screen's usable area, centred on its screen. At launch this is the size, whatever size the window had last
   * time; later, the window only grows to fit a page (it never shrinks what the player made bigger). The battlefield asks
   * for the whole screen (maximised once).
   */
  void fitWindow(String card) {
    if (!ScreenLayoutsNep.started || card == null) return;   // ScreenLayoutsNep calls again once the kept layouts are back
    if ("game".equals(card)) { maximiseOnce(); return; }
    JFrame w = GameModule.getGameModule().getPlayerWindow();
    if (w == null || !w.isShowing() || (w.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0 && launchFitted) return;
    Component page = null;
    for (Component c : holder.getComponents()) if (c.isVisible()) page = c;
    if (page == null || holder.getWidth() <= 0) return;
    Dimension want = page.getPreferredSize(), now = w.getSize();
    int ww = now.width - holder.getWidth() + want.width, wh = now.height - holder.getHeight() + want.height;
    GraphicsConfiguration gc = w.getGraphicsConfiguration();
    Rectangle scr = gc.getBounds(); Insets si = Toolkit.getDefaultToolkit().getScreenInsets(gc);
    Rectangle use = new Rectangle(scr.x + si.left, scr.y + si.top, scr.width - si.left - si.right, scr.height - si.top - si.bottom);
    ww = Math.min(ww, use.width); wh = Math.min(wh, use.height);
    if (launchFitted) { ww = Math.max(ww, now.width); wh = Math.max(wh, now.height); if (ww == now.width && wh == now.height) return; }
    launchFitted = true;
    if ((w.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0) w.setExtendedState(Frame.NORMAL);
    w.setBounds(use.x + (use.width - ww) / 2, use.y + (use.height - wh) / 2, ww, wh);
    w.validate();
  }
  boolean launchFitted;

  ScenarioBrowser browser;
  void showStart() {
    if (startCard != null) holder.remove(startCard);
    startCard = new JPanel(new GridBagLayout());
    startCard.setBackground(new Color(0x2b2a33));
    ScenarioBrowser[] ref = new ScenarioBrowser[1];
    ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), currentChoice(), takenChoices(), VERSION,
        (code, side) -> {
          claimSide(side); startNew(code, ref[0].chosenOptions());
          String where = ref[0].where();
          if (ScenarioBrowser.EMAIL.equals(where)) { server.wanted = true; startGame(); }   // by email: held online once it starts (ServerPlay)
          else if (ScenarioBrowser.ONLINE.equals(where)) {   // online: host in one step, then wait for the opponent (Lobby, as CCA)
            hostOnline();
          }
        });
    ref[0] = b; browser = b;
    GridBagConstraints gc = new GridBagConstraints(); gc.fill = GridBagConstraints.BOTH; gc.weightx = gc.weighty = 1; gc.insets = new Insets(10, 10, 10, 10);
    b.setPreferredSize(new Dimension(960, 640));
    GridBagConstraints bc = new GridBagConstraints(); bc.anchor = GridBagConstraints.NORTHWEST; bc.insets = new Insets(10, 10, 0, 10);
    startCard.add(backToFront(), bc);   // ‹ Start Screen (core standards, "The Start Screen and About")
    gc.gridy = 1;
    startCard.add(b, gc);
    holder.add(startCard, "start");
    show("start");
  }
  // ---------------------------------------------------------------- Start Screen, About and Quick setup (core FrontDoor, QuickSetup)

  /** The Start Screen's words (core StartStrings: this module's text, else core's English). */
  public static String st(String key, Object... args) { return ccue.ui.StartStrings.t((k, x) -> I18n.has(k) ? I18n.t(k, x) : null, key, args); }
  JPanel frontCard;
  boolean newGameNow, newInstall;
  VASSAL.configure.BooleanConfigurer startAtBrowserPref;
  static ccue.vassal.QuickSetupLink quickSetup;
  boolean startAtBrowser() { return startAtBrowserPref != null && Boolean.TRUE.equals(startAtBrowserPref.getValue()); }
  /** The title picture (the Neptune v5 module's title screen), or null. */
  static java.awt.image.BufferedImage aboutPicture() { return Art.get("titlescreen.gif"); }
  /** The module's change log (CHANGELOG.txt in the module), or null. */
  static String changelog() {
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("CHANGELOG.txt")) { return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { return null; }
  }
  /** The Start Screen (core FrontDoor.card; standards "The Start Screen and About"), in the module's own window: the
   *  picture, What's new, the verbs (Back to the game while one is in progress; New game, Open, Player aids), then Quick
   *  setup…, About… and Quit, and "Start at the scenario browser next time". */
  ccue.ui.FrontDoor.Spec frontSpec() {
    GameModule gm = GameModule.getGameModule();
    boolean busy = game != null && game.phase() != Game.Phase.OVER;
    ccue.ui.FrontDoor.Spec s = new ccue.ui.FrontDoor.Spec();
    s.t = I18n::t; s.title = st("start.title");
    s.picture = aboutPicture();
    s.name = "Commands & Colors: Neptune";
    s.versionLine = I18n.t("ui.browser.version", VERSION);
    s.privacy = false;   // on About
    s.whatsNewLabel = I18n.t("ui.front.whatsNew", VERSION); s.whatsNew = ccue.ui.FrontDoor.whatsNewAll(changelog(), VERSION);
    s.busy = busy; s.busyTip = I18n.t("ui.front.startBusy");
    if (newerRelease != null) { s.updateText = st("start.updateLine", newerRelease.version); s.updateLink = st("start.updateLink"); s.onUpdate = this::showUpdate; }
    if (busy) s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.backToGame"), st("start.backToGameTip"), () -> show("game")).always());
    // turn-based games waiting for this player (from CCN UE, as CCA): first, and the default, when there are any
    java.util.List<String> waitingGames = ccue.vassal.ServerPlay.waiting;
    frontWaiting = waitingGames == null ? 0 : waitingGames.size();
    if (frontWaiting > 0 && !busy) s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t(frontWaiting == 1 ? "ui.server.waiting1" : "ui.server.waiting", frontWaiting),
        "<html>" + I18n.t("ui.server.waitingTip") + "<br>" + ccue.vassal.ServerPlay.waitingList() + "</html>", () -> server.chooseWaiting(holder)).always());
    boolean first = !busy && frontWaiting == 0 && offerFirstBattle();   // the First battle path: first, and the default, for a new player
    if (first) s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.first.button"), I18n.t("ui.first.buttonTip"), this::showFirstBattle));
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.browse"), st("start.browseTip"), this::newGame));   // "Browse scenarios" first (core v0.172.0)
    if (!busy) s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.join"), I18n.t("ui.front.joinTip"), this::joinGame));
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.open"), I18n.t("ui.front.openTip"), () -> Lobby.showOpen(holder, AutoLog.folder("x").getParentFile())));
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.panel.playerAids"), I18n.t("ui.front.aidsTip"), () -> PlayerAids.show(gm.getPlayerWindow())).always());
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.report"), st("start.reportTip"), () -> showReportDialog(null)).always());
    s.defaultVerb = 0;   // Back to the game, else New game; Enter presses it
    s.buttons.add(ccue.ui.QuickSetup.aboutButton(I18n::t, this::openQuickSetup));
    s.buttons.add(ccue.ui.FrontDoor.Action.staying(st("start.about"), st("start.aboutTip"), this::showAbout));
    if (!busy) s.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.quit"), I18n.t("ui.front.quitTip"), () -> {
      JFrame w = gm.getPlayerWindow(); w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING)); }));
    s.intro = true;
    s.dontShowLabel = st("start.startAtBrowser");
    s.dontShow = startAtBrowser();
    s.onDontShow = v -> startAtBrowserPref.setValue(v);
    return s;
  }
  /** Turn-based games waiting for this player: asked when the Start Screen shows (at most every two minutes) and every
   *  five minutes while Vassal runs; the Start Screen is redrawn with them, the Dock icon shows the count, and the first
   *  time a session the chat says so too (from CCN UE, as CCA). */
  boolean waitingAnnounced; javax.swing.Timer waitingTimer;
  /** The count the Start Screen's "Your move" button shows. */
  int frontWaiting;
  void checkServerGames() {
    if (GraphicsEnvironment.isHeadless()) return;
    if (waitingTimer == null) {
      waitingTimer = new javax.swing.Timer(300_000, e -> { ccue.vassal.ServerPlay.checkedAt = 0; checkServerGames(); });
      waitingTimer.start();
    }
    if (System.currentTimeMillis() - ccue.vassal.ServerPlay.checkedAt < 120_000) return;
    ccue.vassal.ServerPlay.checkedAt = System.currentTimeMillis();
    ccue.vassal.ServerPlay.checkWaiting(() -> {
      java.util.List<String> w = ccue.vassal.ServerPlay.waiting;
      ccue.vassal.ServerPlay.badge(GameModule.getGameModule().getPlayerWindow());
      if (frontCard != null && frontCard.isShowing() && frontWaiting != (w == null ? 0 : w.size())) showFrontCard();
      if (w == null || w.isEmpty()) return;
      if (!waitingAnnounced) { waitingAnnounced = true; GameModule.getGameModule().warn(I18n.t(w.size() == 1 ? "ui.server.waitingChat1" : "ui.server.waitingChat", w.size())); }
    });
  }
  /** The Start Screen after a game closes or from the browser's back button (a closed game's report offered first). */
  void showFront() { TestReports.startUp(); showFrontCard(); checkForUpdate(); }
  /** The start-up check for a newer version (core ModuleUpdate, on by default), once a session. */
  VASSAL.configure.BooleanConfigurer updateCheckPref;
  ccue.vassal.ModuleUpdate.Release newerRelease;
  boolean updateChecked;
  /** Whether Neptune is released to the public (a GitHub release in vassal-module-issues, tag neptune-v<version>), so
   *  Update this module and the start-up check are offered. Not yet: dev drops only (as CCA's full build). */
  static final boolean UPDATES_PUBLISHED = Boolean.getBoolean("ccnepue.updates");
  static boolean updatesPublished() { return UPDATES_PUBLISHED; }
  void checkForUpdate() {
    if (updateChecked || GraphicsEnvironment.isHeadless() || !updatesPublished()) return;
    updateChecked = true;
    if (updateCheckPref != null && !Boolean.TRUE.equals(updateCheckPref.getValue())) return;
    ccue.vassal.ModuleUpdate.checkAtStart("neptune", "full", VERSION, r -> { newerRelease = r; if (frontCard != null && frontCard.isShowing()) showFrontCard(); });
  }
  /** Help › Update this module… (core ModuleUpdate). */
  void showUpdate() {
    ccue.vassal.ModuleUpdate.showDialog(GameModule.getGameModule().getPlayerWindow(), "neptune", "full", VERSION, newerRelease, (k, x) -> I18n.has(k) ? I18n.t(k, x) : null);
  }
  /** The Start Screen in the module's window, the default verb on Enter; a new install gets the Quick setup over it. */
  void showFrontCard() {
    if (frontCard != null) holder.remove(frontCard);
    frontCard = ccue.ui.FrontDoor.card(frontSpec(), null);
    holder.add(frontCard, "front");
    show("front");
    checkServerGames();   // turn-based games waiting for this player
    JButton def = ccue.ui.FrontDoor.defaultButton(frontCard);
    if (def != null) SwingUtilities.invokeLater(() -> { JRootPane r = SwingUtilities.getRootPane(def); if (r != null) r.setDefaultButton(def); def.requestFocusInWindow(); });
    if (!(game != null && game.phase() != Game.Phase.OVER) && frontWaiting == 0 && offerFirstBattle()) ccnepue.ui.FirstBattle.goldFrame(frontCard, I18n.t("ui.first.button"));   // Start here outlined in gold
    // the first run, one window at a time (core FirstRun, v0.167.0): Quick setup over the Start Screen, then Start here
    if (quickSetup != null && quickSetup.showAtStart(newInstall)) {
      newInstall = false;
      new ccue.ui.FirstRun()
          .step("setup", this::openQuickSetup)
          .step("startHere", next -> {
            JDialog d = frontShown() && offerFirstBattle() ? showFirstBattle() : null;
            if (d == null) next.run(); else d.addWindowListener(ccue.ui.FirstRun.closed(next));
          })
          .run();
    }
  }
  // ------------------------------------------------------------------ Start here (core StartHere, as CCN UE's FirstBattle)
  VASSAL.configure.BooleanConfigurer firstDonePref, firstHintsPref, firstNeverPref;
  static VASSAL.configure.BooleanConfigurer hiddenPref(GameModule gm, String key, boolean dflt) {
    VASSAL.configure.BooleanConfigurer c = new VASSAL.configure.BooleanConfigurer(key, null, dflt);
    gm.getPrefs().addOption(null, c); return c;
  }
  static boolean on(VASSAL.configure.BooleanConfigurer c, boolean dflt) { return c == null ? dflt : Boolean.TRUE.equals(c.getValue()); }
  /** The Start Screen offers Start here while a computer opponent is here and there is a battle for it, until a battle
   *  against the computer is finished or the player says not to show it again. */
  /** Tools › Start here as a new player (core ModuleMenus.Tools.startHereAsNew, v0.225.0): the Start Screen as a new
   *  player sees it, with Start here open, until the module closes; nothing is saved. */
  boolean previewNew;
  void previewAsNew() { previewNew = true; showFront(); SwingUtilities.invokeLater(() -> { if (frontShown() && offerFirstBattle()) showFirstBattle(); }); }
  boolean offerFirstBattle() {
    if (ccue.seat.SeatPlayers.levels().isEmpty() || ccnepue.ui.FirstBattle.starters(Scenarios.all().values().stream().map(t -> { try { return Scenario.parse(t); } catch (RuntimeException e) { return null; } }).filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toList())).isEmpty()) return false;
    return previewNew || (!on(firstDonePref, false) && !on(firstNeverPref, false));
  }
  JDialog showFirstBattle() {
    ccnepue.ui.FirstBattle.Host h = new ccnepue.ui.FirstBattle.Host();
    for (String t : Scenarios.all().values()) try { h.scenarios.add(Scenario.parse(t)); } catch (RuntimeException e) { }
    h.play = code -> { ScenarioBrowser.presetFirstBattle(code); if (startCard != null) { holder.remove(startCard); startCard = null; } newGame(); };
    // Start here ends in the battle (core StartHere.Host.start, v0.167.0): the chooser set to this starter, a side at
    // random against the computer, and started at once
    h.start = code -> { ScenarioBrowser.presetFirstBattle(code, true); if (startCard != null) { holder.remove(startCard); startCard = null; } newGame(); };
    h.hintsOn = () -> previewNew || on(firstHintsPref, true);
    h.setHints = x -> { if (!previewNew && firstHintsPref != null) { firstHintsPref.setValue(x); savePrefsQuietly(); } if (!x) ccnepue.ui.FirstBattle.closeHints(); };   // a preview saves nothing
    h.never = () -> { if (previewNew) { previewNew = false; showFrontCard(); return; } if (firstNeverPref != null) firstNeverPref.setValue(Boolean.TRUE); savePrefsQuietly(); showFrontCard(); };
    return ccnepue.ui.FirstBattle.show(GameModule.getGameModule().getPlayerWindow(), h);
  }
  void savePrefsQuietly() { try { GameModule.getGameModule().getPrefs().save(); } catch (IOException ignored) { } }
  /** The side the computer plays in this game, or null. */
  Side computerSide() {
    if (game == null) return null;
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(game.options());
    if (c == null) return null;
    try { return Side.valueOf(c.side); } catch (RuntimeException e) { return null; }
  }
  /** Five times a second: the first battle's hint window, when one is wanted. */
  void watchFirstBattle() {
    if (on(firstDonePref, false)) return;
    Side ai = computerSide(); Side me = mySide();
    boolean vsComputer = ai != null && me == ai.other() && !replayingLog();
    if (game != null && game.phase() == Game.Phase.OVER && vsComputer) { if (firstDonePref != null && !previewNew) { firstDonePref.setValue(Boolean.TRUE); savePrefsQuietly(); } return; }
    if (!on(firstHintsPref, true) || on(firstNeverPref, false)) return;
    if (ccnepue.ui.FirstBattle.currentGame == null) { ccnepue.ui.FirstBattle.currentGame = () -> game; ccnepue.ui.FirstBattle.mySide = this::mySide; }
    ccnepue.ui.FirstBattle.watch(GameModule.getGameModule().getPlayerWindow(), panel != null && holder.isShowing() && panel.isShowing() ? game : null, me, vsComputer,
        () -> { if (firstDonePref != null && !previewNew) { firstDonePref.setValue(Boolean.TRUE); savePrefsQuietly(); } },
        () -> { if (firstHintsPref != null) { firstHintsPref.setValue(Boolean.FALSE); savePrefsQuietly(); } });
  }
  /** Whether the Start Screen is what the window shows now. */
  public boolean frontShown() { return frontCard != null && frontCard.isShowing(); }
  /** The button at the browser's top left: back to the Start Screen. */
  JComponent backToFront() { return ccue.ui.FrontDoor.backButton(st("start.back"), st("start.backTip"), this::showFront); }
  /** New game: the scenario browser (a fresh game when one is open). */
  public void newGame() {
    if (game == null && GameModule.getGameModule().getGameState().isGameStarted()) { showStart(); return; }
    newGameNow = true; GameModule.getGameModule().getGameState().setup(true);
    SwingUtilities.invokeLater(() -> { if (newGameNow && game == null) { newGameNow = false; showStart(); } });
  }
  /** Open: a saved game or log, through Vassal's own Open. */
  void openGame() { GameModule.getGameModule().getGameState().loadGame(); }
  /** Help › About and the Mac's About: the slim About (core FrontDoor.about): the picture, the version, Credits, Licence,
   *  Privacy and Close. The start verbs are on the Start Screen. */
  public void showAbout() {
    if (ccue.ui.OneWindow.front("ccnep.about")) return;
    ccue.ui.FrontDoor.AboutSpec a = new ccue.ui.FrontDoor.AboutSpec();
    a.t = I18n::t;
    a.title = I18n.t("ui.about.menu", "Commands & Colors: Neptune - Ultimate Edition for Vassal");
    a.name = "Commands & Colors: Neptune";
    a.picture = aboutPicture();
    a.versionLine = I18n.t("ui.browser.version", VERSION);
    a.line = I18n.t("about.line");
    a.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.module.menuCredits"), null, this::showCredits));
    a.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.module.menuLicence"), null, this::showLicence));
    a.closeLabel = I18n.t("ui.module.close");
    // "Play in your language:" above the Vassal badge (core LanguageRow, v0.148.0): each language says, in itself, how to switch
    JPanel foot = new JPanel(new BorderLayout(0, 6)); foot.setOpaque(false);
    foot.add(ccue.ui.LanguageRow.row(I18n.t("ui.alpha.langs"), ccue.ui.LanguageRow.LANGS, l -> ccnepue.engine.Text.of(l).t("ui.alpha.langHow", ccue.setup.Settings.where()),
        new Color(0x1f3550), new Color(0xe8eefc), new Color(0xf3d77a)), BorderLayout.NORTH);
    foot.add(ccue.vassal.ModuleAbout.vassalBadge(new Color(0x9aa4c0)), BorderLayout.EAST);
    a.footerRight = foot;
    JDialog d = ccue.ui.FrontDoor.about(GameModule.getGameModule().getPlayerWindow(), a);
    ccue.ui.OneWindow.track("ccnep.about", d);
  }
  /** Credits: CREDITS.txt from the module in core's rolling credits window. A line that does not start with "-" is a
   *  heading; "- " starts an entry, and indented lines carry it on. */
  void showCredits() {
    String text;
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("CREDITS.txt")) { text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { text = ""; }
    StringBuilder html = new StringBuilder("<h1>Commands &amp; Colors: Neptune<br>Ultimate Edition for Vassal</h1>");
    StringBuilder entry = null; boolean first = true;
    for (String line : text.split("\\r?\\n")) {
      if (first) { first = false; continue; }   // the file's own title line
      String t = line.trim();
      if (t.isEmpty() || !line.startsWith(" ")) { if (entry != null) { html.append("<p class='names'>").append(entry).append("</p>"); entry = null; } }
      if (t.isEmpty()) continue;
      String esc = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
      if (t.startsWith("- ")) entry = new StringBuilder(esc.substring(2));
      else if (line.startsWith(" ") && entry != null) entry.append(' ').append(esc);
      else html.append("<h2>").append(esc).append("</h2>");
    }
    if (entry != null) html.append("<p class='names'>").append(entry).append("</p>");
    ccue.ui.ScrollingCredits.show(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.module.menuCredits"), html.toString(), I18n.t("ui.module.close"));
  }
  /** The Quick setup over the module's window; the Start Screen refreshed after it. */
  void openQuickSetup() { openQuickSetup(() -> { }); }
  /** The Quick setup; {@code next} once it is closed, whatever the answer (the first run's next step). */
  void openQuickSetup(Runnable next) {
    if (quickSetup == null || ccue.ui.OneWindow.front("ccnep.quicksetup")) { next.run(); return; }
    boolean[] done = { false };
    Runnable once = () -> { if (!done[0]) { done[0] = true; next.run(); } };
    JDialog d = quickSetup.open(GameModule.getGameModule().getPlayerWindow(), new NepQuickSetup(() -> quickSetup.stored()), I18n::t, aboutPicture(), p -> { if (frontShown()) showFrontCard(); once.run(); });
    if (d != null) { ccue.ui.OneWindow.track("ccnep.quicksetup", d); d.addWindowListener(ccue.ui.FirstRun.closed(once)); } else once.run();
  }
  void maximiseOnce() {
    if (windowSized) return;
    windowSized = true;
    JFrame w = GameModule.getGameModule().getPlayerWindow();
    if ((w.getExtendedState() & Frame.MAXIMIZED_BOTH) == 0) w.setExtendedState(w.getExtendedState() | Frame.MAXIMIZED_BOTH);
  }
  boolean windowSized;

  // ---------------------------------------------------------------- sides (VASSAL player roster)

  PlayerRoster roster() { List<PlayerRoster> l = GameModule.getGameModule().getComponentsOf(PlayerRoster.class); return l.isEmpty() ? null : l.get(0); }
  /** Roster sides: "Top" / "Bottom" (an army, or its Overall Commander in team play) and the Field General seats
   *  "Top Left", "Top Center", "Top Right", "Top Left+Right" (and Bottom...), the same strings as the side choices. */
  static String toRoster(String choice) {
    if (choice.startsWith(ScenarioBrowser.TOP) || choice.startsWith(ScenarioBrowser.BOTTOM)) return choice;
    switch (choice) { case ScenarioBrowser.SOLO: return PlayerRoster.SOLO; default: return PlayerRoster.OBSERVER; }
  }
  static String toChoice(String rosterSide) {
    if (rosterSide == null) return null;
    for (String b : new String[] { ROSTER_TOP, ROSTER_BOTTOM }) for (char p : ScenarioBrowser.SEAT_POS.toCharArray()) {
      String c = ScenarioBrowser.seatChoice(b, p); if (rosterSide.equalsIgnoreCase(c)) return c;
    }
    if (rosterSide.equals(PlayerRoster.OBSERVER)) return ScenarioBrowser.OBSERVER;
    return ScenarioBrowser.SOLO;
  }
  String currentChoice() { return toChoice(rosterSide()); }
  Set<String> takenChoices() {
    Set<String> t = new HashSet<>(); PlayerRoster pr = roster(); if (pr == null) return t;
    String me = GameModule.getUserId();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (!me.equals(pi.playerId) && pi.getSide() != null) {
      String c = toChoice(pi.getSide()); if (c.startsWith(ScenarioBrowser.TOP) || c.startsWith(ScenarioBrowser.BOTTOM)) t.add(c);
    }
    return t;
  }
  /** A turn-based game's seat (ServerPlay): the room's, so no check. */
  void claimSide(String choice, boolean check) { claimSide(choice); }
  /** Take a side in the player roster (sent to the other players and logged). */
  void claimSide(String choice) {
    PlayerRoster pr = roster(); if (pr == null || choice == null || seatClash != null) return;
    if (choice.equals(currentChoice())) return;
    GameModule gm = GameModule.getGameModule();
    String wasSide = PlayerRoster.getMySide();
    String uid = GameModule.getUserId();
    Object rn = gm.getPrefs().getValue(GameModule.REAL_NAME);
    // each part sent and logged on its own: core LogSaver kept only the first part of a compound command from its second
    // write on (CCSB found it; core PR 64 fixes it), so the side taken could be lost from the game's log
    Command rm = new PlayerRoster.Remove(pr, uid), add = new PlayerRoster.Add(pr, uid, rn == null ? "Player" : rn.toString(), toRoster(choice));
    rm.execute(); gm.sendAndLog(rm);
    add.execute(); gm.sendAndLog(add);
    // the module's own record of who took the seat (Vassal's roster names change as a game is opened)
    String name = localName();
    Map<String, String> seats = new TreeMap<>(seatNames);
    if (wasSide != null && name.equals(seats.get(wasSide))) seats.remove(wasSide);
    if (!ScenarioBrowser.OBSERVER.equals(choice)) seats.put(toRoster(choice), name);
    if (!seats.equals(seatNames)) { Command sc = new SeatsCmd(seats); sc.execute(); gm.sendAndLog(sc); }
    recordSeats();   // results recording: the side taken
  }
  @Override public void changeSide() {
    if (seatClash != null) { clashNote(); return; }
    Set<String> taken = takenChoices(); String cur = currentChoice();
    List<String> opts = new ArrayList<>();
    String posns = Seats.positions(game == null ? 2 : Seats.players(game));
    for (String b : new String[] { ScenarioBrowser.TOP, ScenarioBrowser.BOTTOM }) for (char p : posns.toCharArray()) { String o = ScenarioBrowser.seatChoice(b, p); if (!taken.contains(o)) opts.add(o); }
    for (String o : new String[] { ScenarioBrowser.SOLO, ScenarioBrowser.OBSERVER }) opts.add(o);
    List<String> labels = new ArrayList<>();
    for (String o : opts) labels.add(ScenarioBrowser.sideText(o, game == null ? null : game.scenario));
    String initial = labels.get(cur != null && opts.contains(cur) ? opts.indexOf(cur) : 0);
    Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.playAs"), I18n.t("ui.panel.changeSide"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), initial);
    if (pick == null) return;
    Runnable left = hidden.leaving(); claimSide(opts.get(labels.indexOf(pick.toString()))); left.run();   // hidden hands: the seat left is free for another player
    if (panel != null) { Side m = mySide(); panel.board().setFlipped(m == Side.TOP); panel.refresh(); }
  }
  @Override public boolean isHotSeat() { return mySide() == null && !observer(); }
  @Override public boolean isObserver() { return observer(); }
  // ---------------------------------------------------------------- Record video (FilmRecorder, GameFilm)
  private FilmRecorder filmRec; private Game filmRecGame;
  @Override public FilmRecorder recorder() {
    if (game == null || game.historySize() == 0 || scenarioName == null) return null;
    if (filmRecGame != game) {   // once per game object (a new one after an undo or a reload): the note file is the same
      File f = FilmRecorder.fileFor(AutoLog.folder(logName()), scenarioName, game.encodedHistory().subList(0, 1));
      if (filmRec == null || !filmRec.fileEquals(f)) filmRec = new FilmRecorder(f);
      filmRecGame = game;
    }
    return filmRec;
  }
  private Process filming;
  @Override public boolean canMakeVideo() { return GameFilm.available(); }
  @Override public File photoFile() { return flow.photoFile(); }
  @Override public void takePhoto() { flow.takePhoto(); }
  @Override public void gameReport() { showReportDialog(null); }
  /** Record video's Make the video: the recorded stretches of the game in hand. */
  @Override public void makeVideo() {
    FilmRecorder fr = recorder(); if (fr == null || game == null) return;
    final int size = game.historySize(); final String spec = fr.spec(size);
    try {
      File tmp = File.createTempFile("ccnepue-film", ".game");
      java.nio.file.Files.write(tmp.toPath(), (P_STATE + scenarioName + "\t" + String.join("\u0001", game.encodedHistory())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
      film(tmp, spec, fr.steps(size), logName(), true);
    } catch (IOException e) { JOptionPane.showMessageDialog(panel, I18n.t("ui.film.failed", e.getMessage())); }
  }
  /** Make a video from a game log (File menu, More…): any CCNep UE .vlog or .vsav, the whole game. */
  @Override public void videoFromLog() {
    if (!GameFilm.available() && !findFfmpeg(GameModule.getGameModule().getPlayerWindow())) return;   // ffmpeg not found: point to it (kept), or no video
    // the computer's own file chooser (core FilePicker, standards "File choosers are the computer's own"), at the game in hand's log
    File dir = AutoLog.current != null && AutoLog.current.exists() ? AutoLog.current.getParentFile() : AutoLog.folder("x").getParentFile();
    File f = ccue.ui.FilePicker.openOne(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.film.logFiles"), dir, I18n.t("ui.film.logFiles"), "vlog", "vsav");
    if (f == null) return;
    String name = (f.getParentFile() == null ? "" : f.getParentFile().getName() + " ") + f.getName().replaceAll("\\.(vlog|vsav)$", "");
    film(f, "", 0, name, false);
  }
  /** Runs GameFilm in a JVM of its own (the game stays responsive; art and scenarios from this module's file), with a
   *  progress window and a Stop button; the video goes to <logs>/<scenario>/Videos. */
  void film(File gameFile, String spec, int steps, String name, boolean deleteAfter) {
    java.awt.Component owner = panel != null && panel.isShowing() ? panel : GameModule.getGameModule().getPlayerWindow();
    if (filming != null && filming.isAlive()) { JOptionPane.showMessageDialog(owner, I18n.t("ui.film.busy"), I18n.t("ui.film.title"), JOptionPane.INFORMATION_MESSAGE); return; }
    File dir = new File(AutoLog.folder(name.replaceAll(" Game \\d+$", "")), "Videos"); dir.mkdirs();
    File base = new File(dir, name.replaceAll("[\\\\/:*?\"<>|]", "-") + " " + new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm").format(new java.util.Date()));
    String vmod = GameModule.getGameModule().getDataArchive().getName();
    List<String> cmd = new ArrayList<>(Arrays.asList(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(),
        "-Xmx1500m", "-Djava.awt.headless=true", "-Dccnepue.vmod=" + vmod, "-Dsegments=" + spec,
        "-cp", System.getProperty("java.class.path") + File.pathSeparator + vmod, "ccnepue.ui.GameFilm", gameFile.getPath(), base.getPath()));
    // core's film progress window (standards "The film's progress window", as CCA, CCM and CCN): where the film is, in words
    // (the titles, "Turn 12 of 14", the result, the sound), time left once the pace is known, and Stop
    final ccue.film.FilmProgress fp = new ccue.film.FilmProgress(SwingUtilities.getWindowAncestor(owner), name.replaceAll(" Game \\d+$", ""),
        (k, a) -> I18n.t(k, a), () -> { Process f = filming; if (f != null) f.destroy(); });
    fp.window().getRootPane().putClientProperty("ccnepue.keep", true);
    final JDialog dlg = fp.window(); fp.show();
    Thread t = new Thread(() -> {
      String video = null, error = null;
      try {
        filming = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(filming.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
          String l;
          while ((l = r.readLine()) != null) {
            if (l.startsWith("PROGRESS ") || l.startsWith("TURN ") || l.startsWith("STAGE ")) { fp.feed(l); continue; }   // the film's steps, turns and stages
            else if (l.startsWith("VIDEO ")) video = l.substring(6).replaceAll(" \\d+ s$", "");
            else if (l.startsWith("ERROR ")) error = l.substring(6);
            else if (l.contains("Exception") && error == null) error = l;
          }
        }
        filming.waitFor();
      } catch (Exception e) { error = String.valueOf(e.getMessage()); }
      finally { if (deleteAfter) gameFile.delete(); }
      final String v = video, err = error;
      SwingUtilities.invokeLater(() -> {
        dlg.dispose();
        if (v == null) { if (err != null) JOptionPane.showMessageDialog(owner, I18n.t("ui.film.failed", err), I18n.t("ui.film.title"), JOptionPane.WARNING_MESSAGE); return; }
        File vf = new File(v);
        Object[] opts = { I18n.t("ui.film.show"), I18n.t("ui.bug.close") };
        int ch = JOptionPane.showOptionDialog(owner, I18n.t("ui.film.done", vf.getName()), I18n.t("ui.film.title"),
            JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opts, opts[0]);
        if (ch == 0) try { java.awt.Desktop.getDesktop().open(vf.getParentFile()); } catch (Exception ex) { /* the path is in the message */ }
      });
    }, "CCNepUE video"); t.setDaemon(true); t.start();
  }

  /** Video wanted but no ffmpeg found (core Ffmpeg, as CCA): say so and let the player point to it (kept for later), or go
   *  on without a video. True when a video can be made. */
  static boolean findFfmpeg(java.awt.Component owner) {
    Object[] opts = { I18n.t("ui.report.findFfmpeg"), I18n.t("ui.report.noVideo") };
    while (true) {
      int k = JOptionPane.showOptionDialog(owner, "<html><body style='width:380px'>" + I18n.t("ui.report.needFfmpeg") + "<br><br>" + I18n.t("ui.film.noFfmpeg") + "</body></html>", I18n.t("ui.report.video"),
          JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
      if (k != 0) return false;
      File f = ccue.ui.FilePicker.openOne(owner, I18n.t("ui.report.findFfmpeg"), new File("/usr/local/bin"), null);
      if (f == null) return false;
      if (GameFilm.use(f)) return true;
    }
  }

  // ---------------------------------------------------------------- Report a game (core ReportDialog; GameReport, as CCA UE)
  /** Report a game (core standard "Report a game"; from CCA UE): the open game, one file, several logs of one game joined
   *  in play order, or a match; the level (Overview, Extended, Full) and Video. Then GameReport in a JVM of its own. */
  void showReportDialog(ccue.ui.ReportDialog.Source pre) {
    if (ccue.ui.OneWindow.front("ccnepue.report")) return;   // a report is being made: its window comes to the front
    ccue.ui.ReportDialog.Spec s = new ccue.ui.ReportDialog.Spec();
    s.t = (k, x) -> I18n.has(k) ? I18n.t(k, x) : null;
    s.openGame = game == null ? null : logName();
    s.folder = AutoLog.current != null && AutoLog.current.getParentFile() != null ? AutoLog.current.getParentFile() : AutoLog.folder("x").getParentFile();
    s.source = pre != null ? pre : game != null ? ccue.ui.ReportDialog.Source.OPEN : ccue.ui.ReportDialog.Source.ONE;
    s.make = this::makeReport;
    ccue.ui.ReportDialog.show(GameModule.getGameModule().getPlayerWindow(), s);
  }
  void makeReport(ccue.ui.ReportDialog.Request r) {
    String level = r.level.name().toLowerCase(java.util.Locale.ROOT);
    try {
      switch (r.source) {
        case OPEN: {
          if (game == null) return;
          File tmp = File.createTempFile("ccnepue-report", ".game");
          java.nio.file.Files.write(tmp.toPath(), (P_STATE + scenarioName + "\t" + String.join("\u0001", game.encodedHistory())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
          report(tmp, AutoLog.current, logName(), true, level, r.video, null, null); return;
        }
        case MATCH: {
          File f = r.game.toFile(), ret = r.returnGame == null ? null : r.returnGame.toFile();
          report(f, f, f.getName().replaceAll("\\.(vlog|vsav)$", ""), false, level, r.video, ret, null); return;
        }
        case ONE: { File f = r.game.toFile(); report(f, f, f.getName().replaceAll("\\.(vlog|vsav)$", ""), false, level, r.video, null, null); return; }
        case CHAIN: {
          File first = r.logs.get(0).toFile();
          String base = first.getName().replaceAll("\\.(vlog|vsav)$", "") + " " + st("report.joinedName");
          if (r.saveJoined) {   // the joined log beside the first, to replay the whole game in one file
            File j = new File(first.getAbsoluteFile().getParentFile(), base + ".vlog");
            for (int n = 2; j.exists(); n++) j = new File(first.getAbsoluteFile().getParentFile(), base + " (" + n + ").vlog");
            java.nio.file.Files.copy(r.game, j.toPath());
            report(j, j, j.getName().replaceAll("\\.vlog$", ""), false, level, r.video, null, null);
          } else report(r.game.toFile(), r.game.toFile(), base, true, level, r.video, null, first.getAbsoluteFile().getParentFile());
          return;
        }
      }
    } catch (IOException e) { JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.report.failed", e.getMessage())); }
  }
  /** GameReport in a JVM of its own, with a progress window and a Stop button; the report set (Report.html, Report.txt,
   *  Report.mp4, the pictures and the logs) goes to a folder of its own under the log's folder's Reports, and the text
   *  report onto the clipboard. */
  void report(File gameFile, File log, String name, boolean deleteAfter, String level, boolean video, File ret, File into) {
    java.awt.Component owner = panel != null && panel.isShowing() ? panel : GameModule.getGameModule().getPlayerWindow();
    if (filming != null && filming.isAlive()) { JOptionPane.showMessageDialog(owner, I18n.t("ui.report.busy"), I18n.t("ui.report.gameTitle"), JOptionPane.INFORMATION_MESSAGE); if (deleteAfter) gameFile.delete(); return; }
    if (video && !GameFilm.available()) video = findFfmpeg(owner);   // ffmpeg not found: point to it (kept for later), or report without video
    File logDir = into != null ? into : log != null && log.getAbsoluteFile().getParentFile() != null ? log.getAbsoluteFile().getParentFile() : AutoLog.folder(name.replaceAll(" Game \\d+$", ""));
    String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm").format(new java.util.Date());
    File dir = new File(new File(logDir, "Reports"), (name + " " + I18n.t("ui.report.level." + level) + " " + stamp).replaceAll("[\\\\/:*?\"<>|]", "-"));
    String vmod = GameModule.getGameModule().getDataArchive().getName();
    List<String> cmd = new ArrayList<>(Arrays.asList(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(),
        "-Xmx2500m", "-Djava.awt.headless=true", "-Dccnepue.vmod=" + vmod, "-Dreport=" + level, "-Dvideo=" + (video ? level : "none")));
    if (deleteAfter && game != null) cmd.add("-Dplayers=TOP=" + logPlayer(Side.TOP) + "|BOTTOM=" + logPlayer(Side.BOTTOM));
    if (log != null && log.isFile()) { cmd.add("-Dvlog=" + log.getPath()); cmd.add("-Dplayed=" + log.lastModified()); }
    if (ret != null) cmd.add("-Dreturn=" + ret.getPath());
    cmd.addAll(Arrays.asList("-cp", System.getProperty("java.class.path") + File.pathSeparator + vmod, "ccnepue.ui.GameReport", gameFile.getPath(), dir.getPath()));
    JProgressBar bar = new JProgressBar(0, 1); bar.setStringPainted(true); bar.setIndeterminate(true); bar.setString(I18n.t("ui.report.starting"));
    JButton stop = new ccue.ui.ReadableButton(I18n.t("ui.film.cancel"));
    JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(owner), I18n.t("ui.report.gameTitle"), java.awt.Dialog.ModalityType.MODELESS); ccue.ui.OneWindow.track("ccnepue.report", dlg); dlg.getRootPane().putClientProperty("ccnepue.keep", true);
    JPanel pp = new JPanel(new BorderLayout(8, 8)); pp.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    bar.setPreferredSize(new Dimension(360, 24)); pp.add(bar, BorderLayout.CENTER); pp.add(stop, BorderLayout.EAST);
    JLabel where = new JLabel("<html><div style='width:420px'>" + I18n.t("ui.report.where", dir.getPath()).replace("&", "&amp;").replace("<", "&lt;") + "</div></html>");
    where.setFont(where.getFont().deriveFont(11.5f)); pp.add(where, BorderLayout.SOUTH);
    dlg.setContentPane(pp); dlg.pack(); dlg.setLocationRelativeTo(owner);
    // a film: core's film progress window (standards "The film's progress window", as CCA, CCM and CCN) in place of the report's bar
    final ccue.film.FilmProgress fp = video && GameFilm.available() ? new ccue.film.FilmProgress(SwingUtilities.getWindowAncestor(owner),
        name.replaceAll(" Game \\d+$", ""), (k, a) -> I18n.t(k, a), () -> { Process f = filming; if (f != null) f.destroy(); }) : null;
    if (fp != null) { ccue.ui.OneWindow.track("ccnepue.report", fp.window()); fp.window().getRootPane().putClientProperty("ccnepue.keep", true); fp.show(); } else dlg.setVisible(true);
    Thread t = new Thread(() -> {
      String folder = null, error = null, report = null, page = null, video0 = null;
      try {
        filming = new ProcessBuilder(GameFilm.niced(cmd)).redirectErrorStream(true).start();
        stop.addActionListener(e -> filming.destroy());
        try (BufferedReader r = new BufferedReader(new InputStreamReader(filming.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
          String l;
          while ((l = r.readLine()) != null) {
            if (fp != null && (l.startsWith("VPROGRESS ") || l.startsWith("VTURN ") || l.startsWith("VSTAGE "))) { fp.feed(l.substring(1)); continue; }   // the film's steps, turns and stages
            if (l.startsWith("VPROGRESS ") || l.startsWith("VTURN ") || l.startsWith("VSTAGE ")) continue;
            if (l.startsWith("PROGRESS ")) { String[] p = l.split(" "); int d = Integer.parseInt(p[1]), n = Integer.parseInt(p[2]);
              SwingUtilities.invokeLater(() -> { if (d >= n) { bar.setIndeterminate(true); bar.setString(I18n.t("ui.report.finishing")); return; } bar.setIndeterminate(false); bar.setMaximum(Math.max(1, n)); bar.setValue(d); bar.setString(I18n.t("ui.film.making", d, n)); }); }
            else if (l.startsWith("FOLDER ")) folder = l.substring(7);
            else if (l.startsWith("REPORT ")) report = l.substring(7);
            else if (l.startsWith("PAGE ")) page = l.substring(5);
            else if (l.startsWith("VIDEO ")) video0 = l.substring(6);
            else if (l.startsWith("ERROR ")) error = l.substring(6);
            else if (l.contains("Exception") && error == null) error = l;
          }
        }
        filming.waitFor();
      } catch (Exception e) { error = String.valueOf(e.getMessage()); }
      finally { if (deleteAfter) gameFile.delete(); }
      final String fo = folder, err = error, rep = report, pg = page;
      SwingUtilities.invokeLater(() -> {
        dlg.dispose(); if (fp != null) fp.close();
        if (fo == null || rep == null) { if (err != null) JOptionPane.showMessageDialog(owner, I18n.t("ui.report.failed", err), I18n.t("ui.report.gameTitle"), JOptionPane.WARNING_MESSAGE); return; }
        String msg = I18n.t("ui.report.done", new File(fo).getName());
        try {
          String text = new String(java.nio.file.Files.readAllBytes(new File(rep).toPath()), java.nio.charset.StandardCharsets.UTF_8);
          java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text), null);
          msg += "\n" + I18n.t("ui.report.copied");
        } catch (Exception | Error ignored) { }
        Object[] opts = { I18n.t("ui.report.openPage"), I18n.t("ui.film.show"), I18n.t("ui.bug.close") };
        int ch = JOptionPane.showOptionDialog(owner, msg, I18n.t("ui.report.gameTitle"), JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opts, opts[0]);
        try {
          if (ch == 0 && pg != null) java.awt.Desktop.getDesktop().open(new File(pg));
          else if (ch == 1) java.awt.Desktop.getDesktop().open(new File(fo));
        } catch (Exception ex) { /* the folder is named in the message */ }
      });
    }, "CCNepUE report"); t.setDaemon(true); t.start();
  }

  @Override public void openDiceAudit(String g) { VASSAL.tools.BrowserSupport.openURL(DiceService.auditUrl(g)); }
  @Override public String sideLabel() { String c = currentChoice(); return ScenarioBrowser.sideText(c == null ? ScenarioBrowser.SOLO : c, game == null ? null : game.scenario); }

  void showGame() {
    if (game == null) return;
    if (panel == null) { panel = new GamePanel(this); holder.add(panel, "game"); installPointer(); }
    Side mine = mySide();
    panel.board().setFlipped(mine == Side.TOP);
    panel.refresh();
    show("game");
    maximiseOnce();
  }

  // ---------------------------------------------------------------- Controller

  @Override public Game game() { return game; }
  /** Hidden hands: this computer's seat, key and own cards (HiddenPlay). */
  final HiddenPlay hidden = new HiddenPlay(HiddenPlay.of(this));
  /** The game-over window and what follows it: Play again, Swap sides (Match), Save and exit (core GameOver). */
  final GameFlow flow = new GameFlow(this);
  @Override public void afterRefresh() { tickClocks(); flow.afterAction(); }

  // ---------------------------------------------------------------- player clocks (core PlayerClocks; standards "Player clocks", as CCA and CCM)
  /** The clocks, or null: online games only, from their start (an email, file, hot-seat or solo game has none, nor one
   *  that goes online part-way). They travel beside the record (ClocksCmd), never in it. */
  ccue.engine.PlayerClocks clocks;
  /** The game the clocks (or their absence) belong to: its first step; and the step they last saw. */
  String clocksGame; int clocksStep = -1;
  void tickClocks() {
    if (game == null || game.historySize() == 0) return;
    String key = game.scenario.code + "/" + game.encodedHistory().get(0);
    if (!key.equals(clocksGame)) {   // a new game: clocks when it starts online
      clocksGame = key; clocksStep = -1;
      clocks = opponentPresent() && game.historySize() <= 3 ? new ccue.engine.PlayerClocks(Side.TOP.name(), Side.BOTTOM.name()) : null;
    }
    if (clocks == null) return;
    long now = System.currentTimeMillis();
    clocks.hold(game.phase() == Game.Phase.OVER || panel != null && panel.board().busy(), now);
    if (game.historySize() != clocksStep) {   // a step: the clock flips to the side the game now waits on (and a pause ends)
      clocksStep = game.historySize();
      Decision d = game.decision();
      clocks.waitOn(d == null || d.side == null ? null : d.side.name(), now);
    }
  }
  @Override public void afterClockTick() { if (clocks != null && game != null) clocks.hold(game.phase() == Game.Phase.OVER || panel != null && panel.board().busy(), System.currentTimeMillis()); }
  @Override public String clockText(Side s) { return clocks == null ? null : ccue.engine.PlayerClocks.format(clocks.ms(s.name(), System.currentTimeMillis())); }
  @Override public boolean clocksPaused() { return clocks != null && clocks.paused(); }
  @Override public String clocksPausedBy() { return clocks == null ? null : clocks.pausedBy(); }
  @Override public void toggleClocks() {
    if (clocks == null || observer()) return;
    long now = System.currentTimeMillis();
    if (clocks.paused()) { clocks.resume(now); panelFlash(I18n.t("ui.clock.resumedBy", myName())); } else { clocks.pause(myName(), now); panelFlash(I18n.t("ui.clock.pausedBy", myName())); }
    GameModule gm = GameModule.getGameModule();
    if (gm.getServer() != null && gm.getServer().isConnected()) gm.getServer().sendToOthers(new ClocksCmd(clocksGame, clocks.encode(now), true));   // the table pauses together
  }
  /** The clocks beside the game: in saves and logs (restore), and to the table on Pause / Resume. */
  public static final class ClocksCmd extends Command {
    final String game, record; final boolean said;
    ClocksCmd(String game, String record, boolean said) { this.game = game; this.record = record; this.said = said; }
    @Override protected void executeCommand() {
      CCNepUEModule m = instance; if (m == null) return;
      ccue.engine.PlayerClocks c = ccue.engine.PlayerClocks.decode(record, System.currentTimeMillis()); if (c == null) return;
      boolean wasPaused = m.clocks != null && m.clocks.paused();
      m.clocks = c; m.clocksGame = game; if (m.game != null) m.clocksStep = m.game.historySize();
      if (said && c.paused() != wasPaused) m.panelFlash(I18n.t(c.paused() ? "ui.clock.pausedBy" : "ui.clock.resumedBy", c.pausedBy() == null || c.pausedBy().isEmpty() ? "?" : c.pausedBy()));
      if (m.panel != null) m.panel.repaint();
    }
    @Override protected Command myUndoCommand() { return null; }
  }
  @Override public void showGameOver() { flow.over.showOver(); }
  @Override public void beforeRefresh() { tableTurn(); if (game != null && game.hiddenHands()) hidden.attach(game, mySide()); }

  /** The engine side this client plays, or null for solo/hot-seat (both) or observer. */
  Side mySide() {
    return sideOfRoster(rosterSide());
  }
  static Side sideOfRoster(String s) {
    String c = toChoice(s);
    if (c == null) return null;
    if (c.startsWith(ROSTER_TOP)) return Side.TOP;
    if (c.startsWith(ROSTER_BOTTOM)) return Side.BOTTOM;
    return null;
  }

  // ---------------------------------------------------------------- Epic team play (Seats)
  String myName() { Object rn = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); return rn == null ? "Player" : rn.toString(); }
  /** The position a roster player sits in now: his roster seat, or the seat he has taken (hot seat). */
  char sittingIn(Side s, String name, String rosterSide) {
    String hot = game == null ? null : game.hotSeats().get(s.name() + "|" + name);
    return hot != null ? hot.charAt(0) : ScenarioBrowser.seatOf(toChoice(rosterSide));
  }
  /** Positions at a side's table with nobody sitting in them. */
  String emptyPositions(Side s) {
    int n = Seats.players(game); StringBuilder e = new StringBuilder();
    Set<Character> sat = new HashSet<>();
    PlayerRoster pr = roster();
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == s) sat.add(sittingIn(s, pi.playerName, pi.getSide()));
    if (mySide() == s) sat.add(position(s));
    for (char p : Seats.positions(n).toCharArray()) if (!sat.contains(p)) e.append(p);
    return e.toString();
  }
  @Override public char position(Side s) {
    if (game == null || observer()) return 0;
    Side m = mySide();
    if (m == null) return 'O';
    if (m != s) return 0;
    return sittingIn(s, myName(), rosterSide());
  }
  @Override public String seats(Side s) {
    if (game == null || !canAct(s)) return "";
    int n = Seats.players(game);
    if (n <= 2 || mySide() == null) return Seats.ALL;
    return Seats.effective(n, position(s), emptyPositions(s));
  }
  @Override public void seats() { if (table != null && liveTable() != null) { table.showWindow(); return; } hotSeat(); }   // the Table window replaces the seat list

  // ---------------------------------------------------------------- the Table (core docs/table.md, as CCA UE)

  /** New game › Where: Online: host the room in one step, then the Table window (players take seats, Ready, Start). */
  void hostOnline() {
    openChat(CHAT_ONLINE);
    Lobby.host(holder, battleName(), () -> {
      if (table == null) { Lobby.waiting(holder, this::seatsText, () -> game == null || game.historySize() > 0); return; }
      // the server puts us in the new room a moment later: the Table starts online only once we are in it (else it
      // would seat us offline), at most 10 s
      long t0 = System.currentTimeMillis();
      javax.swing.Timer wait = new javax.swing.Timer(200, null);
      wait.addActionListener(e -> {
        if (!inGameRoom() && System.currentTimeMillis() - t0 < 10000) return;
        wait.stop(); if (table != null) table.newGame();
      });
      wait.start();
    });
  }

  /** The Table: who sits where in a game online, Ready, then the host's Start. */
  ccue.vassal.TableLink table;
  void installTable() {
    try {
      table = ccue.vassal.TableLink.install(new NepTable(() -> game), I18n::t, VERSION);
      table.seatsFile = () -> { java.io.File d = game == null ? null : AutoLog.folder(logName()); return d == null ? null : new java.io.File(d, logName() + ".seats").toPath(); };
      table.onTable.add(h -> h.onRecord.add(r -> SwingUtilities.invokeLater(() -> {
        // the Table's Start: the host's computer starts the battle at once (the others receive it)
        if (r.started && game != null && game.historySize() == 0 && liveTable() != null && h.isHost()) startGame();
        if (panel != null) panel.refresh();
      })));
    } catch (RuntimeException | LinkageError e) { table = null; }   // the module plays on without it (seats as before)
  }
  @Override public boolean onlineTable() { return liveTable() != null; }
  /** Connected and in a game's room (not the server's main room). */
  static boolean inGameRoom() {
    GameModule gm = GameModule.getGameModule(); if (gm == null || !(gm.getServer() instanceof VASSAL.chat.ChatServerConnection)) return false;
    VASSAL.chat.ChatServerConnection s = (VASSAL.chat.ChatServerConnection) gm.getServer(); if (!s.isConnected()) return false;
    VASSAL.chat.Room r = s.getRoom(); return r != null && !VASSAL.chat.ChatServerConnection.DEFAULT_ROOM_NAME.equals(r.getName());
  }
  /** The Table's host for a game played online at a table (null: offline, a game by email, or an older save without one). */
  ccue.table.TableHost liveTable() {
    ccue.vassal.TableLink l = table; ccue.table.TableHost h = l == null ? null : l.host();
    if (h == null || game == null || h.record().offline || h.record().rows.isEmpty()) return null;
    return h;
  }
  private String tableTurnSeen;
  /** Seat changes asked for in play are made at the end of the turn (TableHost.turnEnded). */
  void tableTurn() {
    ccue.table.TableHost th = liveTable(); if (th == null || game == null) return;
    String k = gameKey(game) + "#" + game.turn() + "#" + game.active();
    if (tableTurnSeen != null && !k.equals(tableTurnSeen) && k.startsWith(tableTurnSeen.substring(0, tableTurnSeen.indexOf('#') + 1))) th.turnEnded();
    tableTurnSeen = k;
  }
  /** More... > Seats (as CCN UE 0.1.55): take an empty seat at your army's table, or go back to your own (logged for everyone). */
  void hotSeat() {
    Side m = mySide();
    if (game == null || m == null || Seats.players(game) <= 2) { panelFlash(I18n.t("ui.module.seatsTeamOnly")); return; }
    char own = ScenarioBrowser.seatOf(toChoice(rosterSide())), now = position(m);
    List<Character> opts = new ArrayList<>(); List<String> labels = new ArrayList<>();
    if (now != own) { opts.add(own); labels.add(I18n.t("ui.module.seatBack", I18n.t("ui.seat." + own))); }
    for (char p : emptyPositions(m).toCharArray()) if (p != own) { opts.add(p); labels.add(I18n.t("ui.seat." + p)); }
    if (opts.isEmpty()) { panelFlash(I18n.t("ui.module.seatsNone")); return; }
    Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.seatsAsk", I18n.t("ui.seat." + now)), I18n.t("ui.module.seats"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), labels.get(0));
    if (pick == null) return;
    char to = opts.get(labels.indexOf(pick.toString()));
    try { act(new Action(Action.Type.NOTE, "SEAT", m.name(), myName(), String.valueOf(own), String.valueOf(to))); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
  }
  /** Secure dice in team play: one client a side answers roll requests and publishes the chain commitment — the
   *  Overall Commander's, else the first Field General present (Center, Left, Right, Left and Right). */
  boolean amResponder() {
    Side m = mySide(); if (m == null) return false;
    PlayerRoster pr = roster(); if (pr == null) return true;
    String best = null; int bestRank = 99;
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == m) {
      int rank = "OCLRF".indexOf(ScenarioBrowser.seatOf(toChoice(pi.getSide())));
      if (rank < bestRank || (rank == bestRank && pi.playerId.compareTo(best) < 0)) { bestRank = rank; best = pi.playerId; }
    }
    return best == null || best.equals(GameModule.getUserId());
  }
  static String rosterName(Side s) { return s == Side.TOP ? ROSTER_TOP : ROSTER_BOTTOM; }
  boolean observer() {
    String s = rosterSide();
    return s != null && mySide() == null && !s.toLowerCase(Locale.ROOT).startsWith("solo") && !s.toLowerCase(Locale.ROOT).startsWith("referee") && !s.toLowerCase(Locale.ROOT).startsWith("moderator");
  }

  @Override public boolean canAct(Side s) {
    if (game == null || s == null || observer()) return false;
    ccue.table.TableHost th = liveTable();
    if (th != null && (!th.record().started || th.controls(th.myTag(), s.name()).isEmpty())) return false;   // the Table: nothing before Start, nothing of a fleet not played
    Side m = mySide();
    return m == null || m == s;
  }
  @Override public Side viewSide() {
    Side m = mySide();
    if (m != null) return m;
    Decision d = game.decision();
    return d != null && d.side != null ? d.side : game.active();
  }
  @Override public String playerName(Side s) {
    String any = null;
    for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
        if (rosterName(s).equalsIgnoreCase(pi.getSide())) return pi.playerName;
        if (any == null && sideOfRoster(pi.getSide()) == s) any = pi.playerName;
      }
    return any;
  }

  @Override public void act(Action a) {
    showAll();   // never on a position missing a step already received
    if (server.playingBack()) { panelFlash(I18n.t("ui.server.playBackWait")); return; }
    if (a.type == Action.Type.CONCEDE && game != null && game.phase() == Game.Phase.OVER) return;   // a game already over is never conceded (the Concede button does nothing then; a turn-based room refuses it)   // by email: the moves since the last visit are still being shown (a Concede then was lost; two-copy test, 31 Dec 2026)
    Decision d = game.decision();
    boolean concede = a.type == Action.Type.CONCEDE && canAct(Side.valueOf(a.arg(0))) && canSeeHand(Side.valueOf(a.arg(0)));
    boolean note = a.type == Action.Type.NOTE && a.args.size() > 1 && canAct(Side.valueOf(a.arg(1))) && (!"VISIT".equals(a.arg(0)) || canSeeHand(Side.valueOf(a.arg(1))));
    if (a.type != Action.Type.OVERRIDE && !concede && !note && (d == null || !canActOn(d))) throw new IllegalArgumentException(I18n.t("ui.module.notYourDecision"));
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) { panelFlash(I18n.t(serviceBusy ? waitKey : "ui.module.secureWaiting")); return; }   // refused at once with a note, never queued (core standard "A click is never held silently")
    if (game.hiddenHands()) {   // hidden hands: checked as this computer sees it, own cards named shown; a draw or a reshuffle goes to the service
      hidden.attach(game, mySide());
      Game r = Game.replayHidden(game.scenario, game.encodedHistory(), hidden::opener, mySide(), false); Action t = Action.decode(a.core()); HiddenHands.prepare(r, t);
      boolean random;
      try { r.applyRecorded(t); random = t.seed() != null; }
      catch (HiddenHands.NeedDeal | HiddenHands.NeedBack n) { random = true; }
      catch (HiddenHands.NeedReveal n) { random = t.seed() != null; }
      if (random) { serviceRoll(Action.decode(a.core()), null); return; }
      actLocal(a); return;
    }
    // a game with secure dice from the UE dice service (email and offline play): the service makes the seed
    if (game.diceGame() != null && needsRandom(a)) {
      Game copy = Game.replay(game.scenario, game.encodedHistory()); copy.applyRecorded(Action.decode(a.core()));   // legal? (throws if not)
      serviceRoll(Action.decode(a.core()), null); return;
    }
    // online against a connected opponent: an action that rolls or draws is agreed with the opponent's client
    if (securePlay() && needsRandom(a)) {
      Game copy = Game.replay(game.scenario, game.encodedHistory()); copy.applyRecorded(Action.decode(a.core()));
      requestRoll(Action.decode(a.core())); return;
    }
    actLocal(a);
  }
  /** Waiting for the dice service. */
  boolean serviceBusy;
  /** What it is waiting for, as the note shown to a click refused meanwhile (the dice, the cards, a card shown). */
  String waitKey = "ui.module.serviceWaiting";
  /** The highest dice-service number this client has been given (numbers used by undone actions stay used). */
  int serviceHigh;
  /** Ask the dice service for this action's seed (in the background), then apply it as usual. start: the options of a
   *  game being started (the opening deal), or null. If the service cannot be reached, the player may roll here instead. */
  void serviceRoll(Action x, Set<String> start) {
    String gid = start != null ? null : game.diceGame();
    if (start != null) for (String o : start) if (o.startsWith("DICE:")) gid = o.substring(5);
    final String g = gid; final int seq = start != null ? 1 : Math.max(game.nextServiceSeq(), serviceHigh + 1); final String hash = Fair.actionHash(x.core());
    serviceBusy = true; waitKey = "ui.module.serviceWaiting"; panelFlash(I18n.t(waitKey));
    new Thread(() -> {
      DiceService.Roll r = null; Exception err = null;
      for (int attempt = 0; attempt < 2 && r == null; attempt++) {   // a network failure is tried once more
        try { r = DiceService.roll(g, seq, hash); err = null; }
        catch (DiceService.Refused e) { err = e; break; }
        catch (Exception e) { err = e; }
      }
      final DiceService.Roll res = r; final Exception fail = err;
      SwingUtilities.invokeLater(() -> {
        serviceBusy = false;
        if (res != null) {
          serviceHigh = Math.max(serviceHigh, res.n);
          x.withSeed('S', res.seed, res.n + ":" + res.sig);
          try { if (start != null) startWith(x); else actLocal(x); return; }
          catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); return; }
        }
        // capacity limits and network trouble: the player may roll here (unsecured); a refused number is a fault to report
        boolean fault = fail instanceof DiceService.Refused && !((DiceService.Refused) fail).capacity() && ((DiceService.Refused) fail).status == 409;
        String why = fail == null ? "" : (fail instanceof DiceService.Refused ? ((DiceService.Refused) fail).status + ": " : "") + fail.getMessage();
        int ok = JOptionPane.showConfirmDialog(holder, I18n.t(fault ? "ui.module.serviceRefused" : "ui.module.serviceDown", why), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION, fault ? JOptionPane.WARNING_MESSAGE : JOptionPane.QUESTION_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) return;
        Action local = Action.decode(x.core());
        try { if (start != null) startWith(local); else actLocal(local); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
      });
    }, "ccnepue-dice").start();
  }
  /** A game between two players begun with sign-in required (FairPlaySignIn.OPTION; Mark, 31 Dec 2026: "make it
   *  mandatory", solo aside): nobody acts in it without signing in with Discord; the action is made once they have. */
  private boolean signInFirst(Action a) {
    if (game == null || !game.option(ccue.vassal.FairPlaySignIn.OPTION) || mySide() == null || a.type == Action.Type.CONCEDE || a.type == Action.Type.NOTE
        || ccue.vassal.AccountIdentity.get().signedIn()) return false;
    SwingUtilities.invokeLater(() -> ccue.vassal.FairPlaySignIn.gate(holder, I18n::t, () -> { try { actLocal(a); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }, null));
    return true;
  }

  /** Apply here and send to everyone (randomness, if any, made by this client: unsecured). */
  void actLocal(Action a) {
    if (signInFirst(a)) return;
    Decision d = game.decision();
    if (game.hiddenHands()) {   // hidden hands: own cards named are shown; what the service must do first is asked, then the action is made again
      hidden.attach(game, mySide());
      HiddenHands.prepare(game, a);
      try { game.applyRecorded(a); }
      catch (HiddenHands.Need n) { hidden.resolve(game, game.hiddenGame(), a, n, () -> { try { actLocal(a); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }, ex -> panelFlash(I18n.t("ui.hidden.serviceDown", String.valueOf(ex.getMessage())))); return; }
    } else
    game.apply(a);   // throws if illegal; on success a carries its recorded dice and draws
    timelineAction(true);
    if (a.type == Action.Type.NOTE && "SEAT".equals(a.arg(0))) recordSeats();   // a hot seat taken or left
    GameModule.getGameModule().sendAndLog(new ActionCmd(d == null || d.side == null ? "" : d.side.name(), a.encode()));
    server.sent(d == null || d.side == null ? "" : d.side.name());   // a turn-based game: its room gets it too
    AutoLog.flushSoon();
    ccue.vassal.UeDiscordStatus.changed();
    TestReports.acted(this);   // played here: its report is offered at its close or after a crash (core standard, Mark 6 Dec 2026)
    if (panel != null) { if (SwingUtilities.isEventDispatchThread()) panel.refresh(); else SwingUtilities.invokeLater(panel::refresh); }
  }

  static final ccue.vassal.AiNotebooks AI_NOTEBOOKS = new ccue.vassal.AiNotebooks("nep", java.util.Map.of()).refresh();
  /** The line copied for Ask AI: the scenario, whose turn and the phase. */
  String aiContext() {
    Game g = game;
    if (g == null || g.scenario == null) return I18n.t("ui.askNb.contextNone");
    if (g.phase() == Game.Phase.OVER) return I18n.t("ui.askNb.contextOver", g.scenario.name);
    String side = I18n.side(g, g.active());
    return I18n.t("ui.askNb.context", g.scenario.name, side == null ? "" : side, g.turn(), ccnepue.ui.GamePanel.phaseText(g));
  }

  @Override public boolean opponentPresent() {
    Side m = mySide();
    if (m == null || GameModule.getGameModule().getServer() == null || !GameModule.getGameModule().getServer().isConnected()) return false;
    for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == m.other()) return true;
    return false;
  }

  /** Why the last step can't be undone here (translated; "" for nothing to say), or null if it can (core standard "Back
   *  and Reset": one step at a time over this player's own steps, never past dice or a card draw). Worked out once a step. */
  String undoRefusal() {
    if (game == null || game.historySize() <= 1) return "";
    if (observer()) return I18n.t("ui.undo.watching");
    if (game.touchMove()) return I18n.t("ui.panel.noUndoTouch");   // touch move: nothing taken back (core PlayFlow)
    if (game.lastStepRevealed()) return I18n.t("ui.module.undoRevealed");
    if (game.stepCorrection(game.historySize() - 1)) return I18n.t("ui.undo.correction");   // core Undo: a Manual correction stays (Mark, 19 Nov 2026)
    int n = game.historySize();
    if (n != undoCheckedAt || game != undoCheckedGame) {
      undoCheckedAt = n; undoCheckedGame = game; undoOwn = false;
      try {
        List<String> h = game.encodedHistory();
        Decision bd = Game.replay(game.scenario, new ArrayList<>(h.subList(0, h.size() - 1))).decision();
        undoOwn = bd != null && bd.side != null && canActOn(bd);
      } catch (RuntimeException e) { undoOwn = false; }
    }
    return undoOwn ? null : I18n.t("ui.module.undoOwnOnly");
  }
  private int undoCheckedAt = -1; private Game undoCheckedGame; private boolean undoOwn;
  @Override public boolean canUndo() { return undoRefusal() == null; }
  @Override public String undoWhyNot() { return undoRefusal(); }
  @Override public void requestUndo() {
    showAll();   // Back takes back the last step received too, never one still waiting its turn
    String why = undoRefusal();
    if (why != null) { if (!why.isEmpty()) panelFlash(why); return; }
    List<String> h = game.encodedHistory();
    List<String> back = new ArrayList<>(h.subList(0, h.size() - 1));
    redo.undone(h.get(h.size() - 1), h.size()); redoGame = h.get(0);
    loadState(scenarioName, back);
    GameModule.getGameModule().sendAndLog(new VersionCmd(VERSION, minVersion(back)).append(new StateCmd(scenarioName, back)));
    server.undone(back.size());   // a turn-based game: its room takes back the same step
    GameModule.getGameModule().warn(I18n.t("ui.module.undone"));
  }
  /** The steps undone in this game, for Redo (never saved; a new step clears them). */
  final ccue.engine.Undo.Redo redo = new ccue.engine.Undo.Redo();
  /** The game the redo list belongs to (its first action). */
  String redoGame;
  @Override public boolean canRedo() {
    return game != null && !replayingLog() && !observer() && redoGame != null && game.historySize() > 0 && redoGame.equals(game.firstAction()) && redo.canRedo(game.historySize());
  }
  @Override public int redoSteps() { return canRedo() ? redo.size() : 0; }
  /** Redo: the next undone step put back as it was played, with its recorded results (nothing new is rolled or drawn). */
  @Override public void requestRedo() {
    showAll();
    if (!canRedo()) return;
    String step = redo.redo(game.historySize());
    if (step == null) return;
    Decision d = game.decision();
    try { game.applyRecorded(Action.decode(step)); }
    catch (IllegalArgumentException ex) { redo.clear(); panelFlash(I18n.err(game, ex)); return; }
    timelineAction(true);
    GameModule.getGameModule().sendAndLog(new ActionCmd(d == null || d.side == null ? "" : d.side.name(), step));
    server.sent(d == null || d.side == null ? "" : d.side.name());
    GameModule.getGameModule().warn(I18n.t("ui.module.redone"));
    AutoLog.flushSoon();
    TestReports.acted(this);
    if (panel != null) panel.refresh();
  }

  @Override public void requestOverride(Action a) {
    if (!opponentPresent()) { act(a); return; }
    try { game.again().apply(Action.decode(a.encode())); }   // legal? (throws if not; as this computer sees the game)
    catch (ccnepue.engine.HiddenHands.Need n) { /* hidden hands: legal, and its card is dealt when it is made */ }
    String id = REQ + "-" + (++requestSeq);
    pendingOverrides.put(id, a);
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd(id, "OVERRIDE", mySide().name(), a.encode()));
    panelFlash(I18n.t("ui.module.overrideProposed"));
  }

  @Override public String overrideAsked(String op) {
    for (Action a : pendingOverrides.values()) if (op.equals(a.arg(0))) { Side me = mySide(); String n = me == null ? null : playerName(me.other()); return n == null || n.isEmpty() ? I18n.t("ui.rulesOff.otherPlayer") : n; }
    return null;
  }
  @Override public void withdrawOverride(String op) { pendingOverrides.values().removeIf(a -> op.equals(a.arg(0))); panelFlash(I18n.t("ui.rulesOff.withdrawn")); }

  void onRequest(RequestCmd r) {
    if (game == null || mySide() == null || mySide().name().equals(r.from)) return;
    if (r.kind.equals("COMMITQ")) { if (amResponder()) sendCommit(); return; }
    if (r.kind.equals("COMMIT")) {   // the opponent's commitment: keep it, and send ours if they do not have it yet
      boolean fresh = !r.payload.equals(peerCommit);
      peerCommit = r.payload; peerMax = r.payload;
      if (fresh && amResponder()) sendCommit();
      if (!awaitingCommit.isEmpty()) { List<Action> w = new ArrayList<>(awaitingCommit); awaitingCommit.clear(); SwingUtilities.invokeLater(() -> { for (Action a : w) requestRoll(a); }); }
      return;
    }
    if (r.kind.equals("ROLL")) { if (amResponder()) SwingUtilities.invokeLater(() -> answerRoll(r)); return; }
    if (r.kind.equals("RESTART")) { if (amResponder()) SwingUtilities.invokeLater(() -> flow.answerRestart(r)); return; }
    if (!amResponder()) return;   // team play: the Overall Commander answers for his army
    SwingUtilities.invokeLater(() -> {
      String who = I18n.side(game, Side.valueOf(r.from));
      int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.module.askOverride", who, describeOverride(r.payload)), I18n.t("ui.module.requestTitle"), JOptionPane.YES_NO_OPTION);
      GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, ok == JOptionPane.YES_OPTION));
    });
  }
  String describeOverride(String enc) {
    Action a = Action.decode(enc);
    if ("CATCHUP".equals(a.arg(0)) && game != null && game.catchUpSide() != null) return I18n.t("ui.panel.catchUp", I18n.side(game, game.catchUpSide())) + " (" + a.args.get(a.args.size() - 1) + ")";
    return I18n.t("ui.module.overrideDetail", String.join(" ", a.args.subList(0, Math.max(0, a.args.size() - 1))), a.args.isEmpty() ? "" : a.args.get(a.args.size() - 1));
  }
  void onReply(ReplyCmd r) {
    if (rollPending.containsKey(r.id)) {   // the opponent's client could not answer (e.g. it restarted): ask again with its new commitment
      Action a = rollPending.remove(r.id); rollValue.remove(r.id); String pin = rollPin.remove(r.id);
      SwingUtilities.invokeLater(() -> {
        if (peerCommit != null && !peerCommit.equals(pin)) requestRoll(a);
        else { peerCommit = null; awaitingCommit.add(a); }
      });
      return;
    }
    if (flow.onReply(r)) return;
    if (!pendingOverrides.containsKey(r.id)) return;
    Action a = pendingOverrides.remove(r.id);
    SwingUtilities.invokeLater(() -> {
      if (!r.accepted) { panelFlash(I18n.t("ui.module.declined")); if (panel != null) panel.refresh(); return; }
      try { act(Action.decode(a.encode())); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
      if (panel != null) panel.refresh();
    });
  }
  void panelFlash(String s) { GameModule.getGameModule().warn(I18n.t("ui.module.flash", s)); }

  // ---------------------------------------------------------------- the computer opponent (cc-ue-core v0.7.0 computer seat)
  /** Runs the computer's seat; null until set up. */
  ComputerSeatTimerRef computer;
  /** A thin holder so the rest of the module needs no generics. */
  static final class ComputerSeatTimerRef {
    final ccue.ui.ComputerSeatTimer<Game, Action> timer;
    ComputerSeatTimerRef(ccue.ui.ComputerSeatTimer<Game, Action> t) { timer = t; }
    void cancel() { timer.cancel(); }
    boolean thinking() { return timer.thinking(); }
  }
  static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CCNepUEModule.class);
  // ---------------------------------------------------------------- Online in one step (Lobby, as CCA)
  /** Joined a game online with Join (not Watch): a seat is offered once its game arrives. */
  boolean seatOffer;
  /** Join: this module's games open online; Join takes a seat once the game arrives, Watch looks on. */
  // ---------------------------------------------------------------- Get the game from… (as Ancients): a pull, not a push
  @Override public boolean online() { return !Lobby.others().isEmpty(); }
  /** This player's copy replaced by another's through Vassal's synchronise: the host's (the room's owner) by default; at a
   *  table of three or more the player picks. Nothing is sent to the table as a game action or logged as one. */
  @Override public void getGame() {
    List<VASSAL.chat.Player> others = Lobby.others();
    if (others.isEmpty()) { JOptionPane.showMessageDialog(holder, I18n.t("ui.module.getGameNone"), I18n.t("ui.module.getGame"), JOptionPane.INFORMATION_MESSAGE); return; }
    VASSAL.chat.Player host = Lobby.hostOf(others), from = host;
    if (others.size() > 1) {
      List<String> names = new ArrayList<>(); for (VASSAL.chat.Player p : others) names.add(p == host ? I18n.t("ui.module.getGameHost", p.getName()) : p.getName());
      Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.getGameAsk"), I18n.t("ui.module.getGame"), JOptionPane.QUESTION_MESSAGE, null, names.toArray(), names.get(others.indexOf(host)));
      if (pick == null) return;
      from = others.get(names.indexOf(pick.toString()));
    }
    GameModule.getGameModule().warn(I18n.t("ui.module.gotGame", from.getName())); Lobby.pullFrom(from);
  }
  @Override public void reportIssue() { BugReports.reportManually(); }
  @Override public void joinGame() { openChat(CHAT_ONLINE); Lobby.showJoin(holder, watch -> { if (!watch) seatOffer = true; }); }
  /** The players at the table and their sides, for the waiting room. */
  String seatsText() {
    StringBuilder sb = new StringBuilder();
    PlayerRoster pr = roster();
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      String c = toChoice(pi.getSide());
      sb.append("• ").append(Lobby.esc(pi.playerName)).append(": ").append(Lobby.esc(ScenarioBrowser.sideText(c, game == null ? null : game.scenario))).append("<br>");
    }
    return sb.length() == 0 ? I18n.t("ui.lobby.nobody") : sb.toString();
  }
  /** The player's name as others see it: the Quick setup's name, else Vassal's. */
  static String shownName() {
    String n = quickSetup == null ? "" : quickSetup.displayName();
    if (n != null && !n.isEmpty()) return n;
    Object rn = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); return rn == null ? "Player" : rn.toString();
  }
  // ---------------------------------------------------------------- Turn-based games held online (ServerPlay, from CCN UE via CCA)
  /** New game › By email: the game is held online once it starts (Turn-based games…; Discord notes and game channels). */
  final ccue.vassal.ServerPlay server = new ccue.vassal.ServerPlay(new ServerHost(this));   // core v0.240.0
  /** Why the last action received was refused by this computer's rules check, or null; and why the last loadState could
   *  not rebuild its history. A turn-based game reports another seat's refused move to the room (ServerPlay.flag). */
  volatile String refusedWhy, rebuildWhy;
  /** A turn-based game is being opened from its room: the seat is the room's, so no seat question follows. */
  boolean serverOpening;
  static final String MODULE_NAME = "Commands & Colors: Neptune UE";
  /** Scenario texts carried by a turn-based game being opened (RoomText), by code. */
  final Map<String, String> carried = new HashMap<>();
  /** The text for a scenario code: the one the game carries, else this module's library. */
  String textFor(String code) { String t = code == null ? null : carried.get(code); return t != null ? t : code == null ? null : Scenarios.text(code); }
  /** A game against Varrobot (a "here" game: never held online). */
  boolean computerGame() {
    if (game != null) return ccue.seat.SeatPlayers.choice(game.options()) != null;
    return pendingOptions != null && ccue.seat.SeatPlayers.choice(pendingOptions) != null;
  }
  String battleName() { return game == null ? String.valueOf(scenarioName) : game.scenario.name; }
  /** A room's label: the scenario's code (to find its text), then the battle's name for the game lists and Discord. */
  String serviceLabel() { return scenarioName + " " + battleName(); }
  /** The scenario text for a room's label (or a bare code), or null. */
  String scenarioText(String label) { return textFor(ServerHost.code(label)); }
  /** The name opponents see: the Discord account's player name when signed in, else the Quick setup's name. */
  static String localName() {
    try { String an = ccue.vassal.AccountIdentity.get().name(); if (an != null && !an.isEmpty()) return an; } catch (RuntimeException e) { /* not yet */ }
    String n = quickSetup == null ? "" : quickSetup.displayName();
    if (n != null && !n.isEmpty()) return n;
    Object rn = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); return rn == null ? "Player" : rn.toString();
  }
  /** "0.0.16" against "0.0.17": negative when a is older. */
  static int compareVersions(String a, String b) {
    String[] x = a.split("\\."), y = b.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? verNum(x[i]) : 0, q = i < y.length ? verNum(y[i]) : 0;
      if (p != q) return Integer.compare(p, q);
    }
    return 0;
  }
  private static int verNum(String s) { try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "")); } catch (NumberFormatException e) { return 0; } }
  /** By email against the computer, or when the room could not open: the game is saved, ready to send (as before). */
  void saveForEmail() {
    if (game == null) return;
    File dir = AutoLog.folder(logName()); dir.mkdirs();
    File f = new File(dir, logName() + " - " + new java.text.SimpleDateFormat("yyMMdd-HHmm").format(new Date()) + " - by email.vsav");
    try { GameModule.getGameModule().getGameState().saveGame(f); }
    catch (IOException | RuntimeException e) { GameModule.getGameModule().warn(I18n.t("ui.front.emailFailed", String.valueOf(e.getMessage()))); return; }
    boolean mine = mySide() == game.active();
    String path = f.getAbsolutePath().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    JOptionPane.showMessageDialog(holder, "<html><body style='width:400px'>" + I18n.t(mine ? "ui.front.emailSavedYou" : "ui.front.emailSavedThem", path) + "</body></html>",
        I18n.t("ui.browser.where.EMAIL"), JOptionPane.INFORMATION_MESSAGE);
  }
  /** The Discord status (core v0.50.0 UeDiscordStatus, as CCA): "C&C Neptune · Arginusae (406 BC)" and the turn and score. */
  void startDiscord() {
    ccue.vassal.UeDiscordStatus.Config c = new ccue.vassal.UeDiscordStatus.Config();
    c.name = "C&C Neptune";
    c.discordAsset = "ccnep";
    c.libraryProject = null;
    c.moduleUrl = ccue.vassal.UeDiscordStatus.releasesPage("ccnep");
    c.prefsTab = SYSTEM_TAB;
    c.strings = I18n::t;
    c.game = new ccue.vassal.UeDiscordStatus.Game() {
      boolean inBattle() { return game != null && panel != null && panel.isShowing(); }
      @Override public String scenario() {
        if (!inBattle()) return null;
        Scenario sc = game.scenario;
        String name = sc == null || sc.name == null || sc.name.isEmpty() ? scenarioName : sc.name;
        String date = sc == null || sc.date == null ? "" : sc.date.trim();
        return name == null ? null : !date.isEmpty() && !name.contains(date) ? name + " (" + date + ")" : name;
      }
      @Override public String progress() {
        if (!inBattle()) return null;
        Game g = game;
        return I18n.t("ui.discord.turn", g.turn()) + " · " + I18n.t("ui.discord.score", I18n.side(g, Side.TOP), g.banners(Side.TOP), g.banners(Side.BOTTOM), I18n.side(g, Side.BOTTOM));
      }
      @Override public String bot() { return inBattle() && ccue.seat.SeatPlayers.choice(game.options()) != null ? BOT_NAME : null; }
      @Override public boolean reviewing() { return replayingLog(); }
    };
    ccue.vassal.UeDiscordStatus.start(c);
  }
  /** The display options' controls in the module's Settings, for greying (sub-options, light graphics). */
  final java.util.Map<ViewOptions.Opt, VASSAL.configure.BooleanConfigurer> optCfgs = new java.util.EnumMap<>(ViewOptions.Opt.class);
  /** Each heavy option's control greyed, with the reason as its hover, while light graphics is on; a sub-option greyed
   *  while its parent is off. The saved values stay (core GraphicsPower, as CCA's lightPrefs). */
  static void lightPrefs(java.util.Map<ViewOptions.Opt, VASSAL.configure.BooleanConfigurer> cfgs) {
    String tip = "<html><body style='width:340px'>" + ViewOptions.lightTip() + "</body></html>";
    for (java.util.Map.Entry<ViewOptions.Opt, VASSAL.configure.BooleanConfigurer> e : cfgs.entrySet()) {
      ViewOptions.Opt o = e.getKey(), p = ViewOptions.PARENT.get(o);
      boolean off = ViewOptions.heavyOff(o) || p != null && ViewOptions.heavyOff(p);
      boolean byParent = p == null || cfgs.get(p) == null || Boolean.TRUE.equals(cfgs.get(p).booleanValue());
      java.util.List<java.awt.Component> all = new java.util.ArrayList<>(); collect(e.getValue().getControls(), all);
      for (java.awt.Component x : all) {
        if (!(x instanceof JComponent)) continue;
        JComponent j = (JComponent) x;
        if (off) { j.setEnabled(false); j.setToolTipText(tip); }
        else { if (tip.equals(j.getToolTipText())) j.setToolTipText(null); j.setEnabled(byParent); }
      }
    }
  }
  static void collect(java.awt.Component c, java.util.List<java.awt.Component> out) {
    if (c == null) return; out.add(c);
    if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) collect(k, out);
  }
  /** Light graphics (core GraphicsPower; as CCA): a few seconds after the module opens, a battlefield-like drawing at the
   *  benchmark size (1440x875) is timed on a background thread. Once per session. */
  static boolean graphicsMeasured;
  void measureGraphics() {
    if (graphicsMeasured || Boolean.getBoolean("ccnepue.noGraphicsMeasure") || java.awt.GraphicsEnvironment.isHeadless()) return;
    graphicsMeasured = true;
    javax.swing.Timer d = new javax.swing.Timer(4000, e -> {
      int w = 1440, h = 875;
      ccue.ui.GraphicsPower.measure(w, h, ccue.ui.GraphicsPower.typicalFrame(w, h), () -> LOG.info("CCNepue: " + ccue.ui.GraphicsPower.summary() + " (" + w + "x" + h + ")"));
    });
    d.setRepeats(false); d.start();
  }
  /** The pace preference (Slow, Normal, Fast), set from the step bar too. */
  VASSAL.configure.StringEnumConfigurer aiPacePref; String[] aiPaces;
  /** Stepping through the computer's turn (core v0.82.0 BotStepBar, standards "Stepping through the computer's turn"). */
  final ccue.ui.BotStepBar.Host botStepHost = new ccue.ui.BotStepBar.Host() {
    public String botName() { return BOT_NAME; }
    public boolean botToPlay() { return computer != null && game != null && computerSeatNow(game) != null; }
    public boolean thinking() { return computer != null && computer.thinking(); }
    public boolean holding() { return computer != null && computer.timer.loop().holding(); }
    public void setPace(int i) { if (aiPacePref != null && i >= 0 && i < aiPaces.length) aiPacePref.setValue(aiPaces[i]); }
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  };
  @Override public ccue.ui.BotStepBar.Host botSteps() { return computer == null ? null : botStepHost; }
  /** The seat the computer is playing in this game, kept between choices. */
  ccue.seat.SeatPlayer.Seat<Game, Action> computerSeat; Game computerSeatFor; String computerSeatLevel;
  boolean computerUnavailableSaid;
  void computerSeatSetUp(GameModule gm) {
    ComputerPlayers.registerBuiltIn(VERSION);
    if (!ccue.seat.SeatPlayers.available()) return;
    { // Preferences: the computer's pace, and whether it says why it made each choice
      String[] paces = { I18n.t("ui.prefs.aiPace.slow"), I18n.t("ui.prefs.aiPace.normal"), I18n.t("ui.prefs.aiPace.fast") };
      VASSAL.configure.StringEnumConfigurer pc = new VASSAL.configure.StringEnumConfigurer("ccnepue.AI_PACE", I18n.t("ui.prefs.aiPace"), paces);
      pc.setValue(paces[1]);
      option(gm, PREFS_TAB, pc, paces[1]);
      aiPacePref = pc; aiPaces = paces;
      Runnable ap = () -> { int i = Arrays.asList(paces).indexOf(pc.getValueString()); ccue.seat.SeatPlayers.paceMs = ccue.seat.SeatPlayers.PACE_MS[i < 0 ? 1 : i]; };
      ap.run(); pc.addPropertyChangeListener(e -> ap.run());
      VASSAL.configure.BooleanConfigurer why = new VASSAL.configure.BooleanConfigurer("ccnepue.AI_WHY", I18n.t("ui.prefs.aiWhy"), Boolean.FALSE);
      option(gm, PREFS_TAB, why, Boolean.FALSE);
      ccue.seat.SeatPlayers.sayWhy = () -> Boolean.TRUE.equals(why.booleanValue());
    }
    ccue.ui.ComputerSeatTimer<Game, Action> t = new ccue.ui.ComputerSeatTimer<>(new ccue.seat.ComputerSeat.Host<Game, Action>() {
      public Game game() { return game; }
      public ccue.seat.SeatPlayer.Seat<Game, Action> seatFor(Game g) { return computerSeatNow(g); }
      public List<String> history(Game g) { return g.encodedHistory(); }
      public Game copy(Game g, List<String> h) { return Game.replay(g.scenario, h); }
      public void apply(Action a) { computerAct(a); }
      public void reasoned(Game g, Action a, int index, String reason) {   // the computer's reasons beside the log (core v0.123.0: GameFiles .why)
        if (g.historySize() > 0) ccue.vassal.GameFiles.why(g.encodedHistory().get(0), index, computerSeatSide(g), a.encode(), reason);
      }
      public boolean busy() { return panel != null && panel.board().busy(); }
      public boolean revealed(Game g, Action a) { return g.lastStepRevealed() || a.type == Action.Type.PLAY_CARD; }
      public void changed() { if (panel != null) panel.refresh(); }
      // core v0.204.0 (Mark 31 Dec 2026: "the bot should pause for 5 seconds before ending a turn if a card is still
      // displayed"): the computer plays only on this screen, so its card is shown here or nowhere
      public boolean cardShown(Game g) { Side ai = computerSide(); return ai != null && panel != null && panel.board().cardShowing(ai); }
      public boolean endsTurn(Game g, Action a) {   // tried on a copy, and only while its card still shows
        if (!cardShown(g)) return false;
        try { return g.endsTurnIfApplied(a); }   // a fresh copy of a on the copy: a keeps none of its dice (2 Jan 2027)
        catch (RuntimeException e) { return false; }
      }
      public void said(String reason) { GameModule.getGameModule().warn(I18n.t("ui.ai.why", I18n.t("ui.ai.level." + computerSeatLevel), reason)); }
      public void failed(Throwable x) { panelFlash(I18n.t("ui.ai.failed", String.valueOf(x))); }
    }, "ccnepue-ai");
    computer = new ComputerSeatTimerRef(t);
    t.start();
  }
  /** The computer's seat when the decision in hand is its to answer here, else null. It plays only the side named in the
   *  game's start option, only on the computer of the person playing the other side, never while a person holds that
   *  side, and never while a start, roll or request is still being settled. */
  ccue.seat.SeatPlayer.Seat<Game, Action> computerSeatNow(Game g) {
    if (g == null || g.anyManual() || pendingOptions != null || serviceBusy || !rollPending.isEmpty() || !awaitingCommit.isEmpty() || observer()) return null;
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(g.options());
    if (c == null) return null;
    Side ai; try { ai = Side.valueOf(c.side); } catch (RuntimeException e) { return null; }
    Decision d = g.decision();
    if (d == null || d.side != ai || d.kind == Decision.Kind.GAME_OVER || g.phase() == Game.Phase.OVER) return null;
    if (mySide() != ai.other() || opponentPresent()) return null;   // a person holds the computer's side: never play for him
    if (computerSeatFor != g || computerSeat == null || !c.level.equals(computerSeatLevel)) {
      ccue.seat.SeatPlayer<Game, Action> p = c.player();
      if (p == null) {   // the game was started with a computer player this module does not have
        if (!computerUnavailableSaid) { computerUnavailableSaid = true; panelFlash(I18n.t("ui.ai.unavailable", c.playerId.isEmpty() ? c.level : c.playerId)); }
        return null;
      }
      if (computerSeatFor != g) ccue.seat.BotSteps.SHARED.reset();   // a new game: the computer plays on (Auto)
      computerSeat = p.seat(c.level); computerSeatFor = g; computerSeatLevel = c.level;
    }
    return computerSeat;
  }
  /** The side the computer plays in this game, for its reasons file. */
  static String computerSeatSide(Game g) { ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(g.options()); return c == null ? "" : c.side; }
  /** The computer's choice, applied here as a player's own action: with secure dice its roll comes from the service. */
  void computerAct(Action a) {
    if (game.diceGame() != null && needsRandom(a)) {
      Game copy = Game.replay(game.scenario, game.encodedHistory()); copy.applyRecorded(Action.decode(a.core()));   // legal? (throws if not)
      serviceRoll(Action.decode(a.core()), null); return;
    }
    actLocal(a);
  }
}
