// SPDX-License-Identifier: LGPL-2.1-or-later
package ccue.ui;

import ccue.tournament.Players;
import ccue.tournament.Schedule;
import ccue.tournament.SignupProof;
import java.awt.*;
import java.text.MessageFormat;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The scenario browser's tournament part (docs/standards.md, "By tournament"; from Medieval's pilot, 29-30 Dec 2026):
 * the bar above the preview for a tournament round (who this player is there and the step they need: sign in, their
 * commandsandcolors.net name, their code, Register…, Sign up…, Check again, the tournament's page, which of a
 * match's games), and the This round panel's words. The browser owns the list and the settings row: it calls
 * {@link #show} when a round is chosen, {@link #slot} for the player's game and {@link #panelHtml} for the panel.
 * Words come from the game ({@link Host#text}), English from {@link #EN} otherwise.
 */
public final class TournamentBar extends JPanel {
  /** The game's side. */
  public interface Host {
    /** The tournament part changed (a sign-in, a name entered, a check done, another game picked): show the round again. */
    void changed();
    /** The game's words for a key, or null (English then, {@link #EN}). */
    default String text(String key, Object... args) { return null; }
  }

  /** English for every key. */
  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.tourn.bye", "{0} has no game in this round." },
      { "ui.tourn.ccnetAsk", "Your user name on commandsandcolors.net, as it shows on your forum posts. On another computer the module finds it again by itself from your sign-up post, since that holds your code." },
      { "ui.tourn.ccnetTitle", "Your commandsandcolors.net name" },
      { "ui.tourn.changeCcnet", "Change…" },
      { "ui.tourn.checkAgain", "Check again" },
      { "ui.tourn.checkTip", "Looks again for your sign-up post, or for your name on the tournament's Discord list." },
      { "ui.tourn.checking", "Checking…" },
      { "ui.tourn.codeCopied", "Code copied ✓" },
      { "ui.tourn.codeTip", "Your code comes from your Discord sign-in: it is the same on every computer, and only you have it." },
      { "ui.tourn.copyCode", "Copy your code" },
      { "ui.tourn.due", "Due {0}." },
      { "ui.tourn.enterCcnet", "Enter your commandsandcolors.net name…" },
      { "ui.tourn.game", "Game:" },
      { "ui.tourn.gameN", "Game {0}" },
      { "ui.tourn.lineCopied", "Line copied ✓ paste it on Discord" },
      { "ui.tourn.locked", "{0} {1}: tournament settings" },
      { "ui.tourn.lockedAll", "{0} {1}: all settings set by the tournament" },
      { "ui.tourn.lockedSetting", "Set by the tournament" },
      { "ui.tourn.lockedSide", "The tournament sets your side" },
      { "ui.tourn.mainPage", "Tournament page…" },
      { "ui.tourn.mainPageTip", "Opens the tournament's main page: its rules, players and rounds." },
      { "ui.tourn.needsDice", "This tournament plays with dice rolled online: connect to the internet first" },
      { "ui.tourn.notIn", "You are not in this tournament's players: you can play its battles for practice." },
      { "ui.tourn.notInSignup", "You are not in this tournament's players yet: sign up on its page, or play its battles for practice." },
      { "ui.tourn.notPaired", "The pairings for this round are not out yet." },
      { "ui.tourn.organiser", "Organiser: {0}" },
      { "ui.tourn.pairings", "Pairings:" },
      { "ui.tourn.pendingPanel", "Your sign-up is in. Your games are offered here once the organiser publishes the players and pairings; meanwhile you can play the battles for practice." },
      { "ui.tourn.placeholder", "Placeholder pairings:" },
      { "ui.tourn.placeholderTag", "(placeholder)" },
      { "ui.tourn.register", "Register…" },
      { "ui.tourn.registerAgain", "Register again…" },
      { "ui.tourn.registerAsk", "The name you will play under in this tournament. The module copies a line with it and your code: paste it into the tournament's Discord channel. The first person to register a name keeps it." },
      { "ui.tourn.registerTitle", "Register for the tournament" },
      { "ui.tourn.reported", "This game's result is in." },
      { "ui.tourn.round.final", "Final" },
      { "ui.tourn.round.n", "Round {0}" },
      { "ui.tourn.round.sf", "Semi-finals" },
      { "ui.tourn.round.training", "Training" },
      { "ui.tourn.sideDrawn", "the side you draw" },
      { "ui.tourn.signIn", "Sign in with Discord…" },
      { "ui.tourn.signup", "Sign up…" },
      { "ui.tourn.signupTag", "(sign-ups open)" },
      { "ui.tourn.signupTip", "Opens the tournament's page, where you sign up with the organiser." },
      { "ui.tourn.tournamentTag", "(tournament)" },
      { "ui.tourn.training", "A training battle: play it with anyone, it does not count." },
      { "ui.tourn.whoNeedCcnet", "This tournament knows its players by their commandsandcolors.net name." },
      { "ui.tourn.whoNeedProof", "You are {0} on commandsandcolors.net. To play, add your code {1} to your sign-up post there, so the module can see the post is yours. A Tournament Director can also confirm you on Discord." },
      { "ui.tourn.whoNotListedCcnet", "Your commandsandcolors.net name {0} is not in this tournament's players." },
      { "ui.tourn.whoNotListedCcnetCode", "Your commandsandcolors.net name {0} is not in this tournament's players yet. Sign up on its page and put your code {1} in your post." },
      { "ui.tourn.whoNotListedDiscord", "Your Discord name {0} is not in this tournament's players." },
      { "ui.tourn.whoPending", "Sign-up found: your post as {0} has your code ✓ Pending until the organiser publishes the players and pairings; your games then appear here." },
      { "ui.tourn.whoPendingDiscord", "You registered as {0} ✓ Pending until the organiser publishes the players and pairings; your games then appear here." },
      { "ui.tourn.whoPlayerCcnet", "You play as {0} (your commandsandcolors.net name)." },
      { "ui.tourn.whoPlayerDiscord", "You play as {0} (your Discord sign-in)." },
      { "ui.tourn.whoPlayerUnconfirmed", "You play as {0} (not yet confirmed by the Tournament Director)." },
      { "ui.tourn.whoRegister", "This tournament is run on Discord. Register the name you play under: the module copies a line for you to post in the tournament's channel." },
      { "ui.tourn.whoRegistered", "You registered as {0}: you are not in the tournament's players yet." },
      { "ui.tourn.whoSignIn", "Sign in with Discord to play your tournament games." },
      { "ui.tourn.youPlay", "You play {0} against {1}." },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }

  final Players players;
  final Host host;
  /** The bar's parts (public for the games' screen checks). */
  public final JLabel who = new JLabel();
  public final JButton act = new ReadableButton(" ");
  public final JButton signup;
  public final JButton copy = new ReadableButton(" ");
  public final JButton check;
  public final JButton page;
  final JLabel gameLabel;
  public final JComboBox<String> game = new JComboBox<>();
  Runnable actRun, copyRun;
  volatile boolean checking;
  boolean filling;
  Schedule t; Schedule.Round r; String scenario, round;

  public TournamentBar(Players players, Host host) {
    super(new FlowLayout(FlowLayout.LEFT, 8, 0));
    this.players = players; this.host = host;
    signup = new ReadableButton(t("ui.tourn.signup"));
    check = new ReadableButton(t("ui.tourn.checkAgain"));
    page = new ReadableButton(t("ui.tourn.mainPage"));
    gameLabel = new JLabel(t("ui.tourn.game"));
    setOpaque(false); setVisible(false);
    add(who); add(act); add(signup); add(gameLabel); add(game); add(copy); add(check); add(page);
    page.setToolTipText(t("ui.tourn.mainPageTip"));
    page.addActionListener(e -> { String u = t == null ? null : t.mainPage(); if (u != null) players.browse.accept(u); });
    act.addActionListener(e -> { if (actRun != null) actRun.run(); });
    copy.addActionListener(e -> { if (copyRun != null) copyRun.run(); });
    check.setToolTipText(t("ui.tourn.checkTip"));
    check.addActionListener(e -> { if (t != null) check(t); });
    signup.setToolTipText(t("ui.tourn.signupTip"));
    signup.addActionListener(e -> { if (t != null && t.signup != null) players.browse.accept(t.signup); });
    game.addActionListener(e -> { if (!filling && t != null) host.changed(); });
  }

  /** The game's word for a key, else English. */
  public String t(String key, Object... args) {
    String v = null;
    try { v = host.text(key, args); } catch (RuntimeException ignored) { }
    if (v != null) return v;
    String p = EN.get(key);
    return p == null ? key : args.length == 0 ? p : MessageFormat.format(p.replace("'", "''"), args);
  }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  /** A round's name in the player's language: Training, Round 1, Semi-finals, Final. */
  public String roundLabel(String id) {
    if (id == null) return "";
    if (id.matches("R\\d+")) return t("ui.tourn.round.n", id.substring(1));
    switch (id.toLowerCase(Locale.ROOT)) {
      case "training": return t("ui.tourn.round.training");
      case "sf": return t("ui.tourn.round.sf");
      case "final": case "f": return t("ui.tourn.round.final");
      default: return id;
    }
  }
  /** The tournament's heading in the list: its name and state ("(sign-ups open)", "(placeholder)", "(tournament)"). */
  public String heading(Schedule s) { return s.name + "  " + t("ui.tourn." + s.tag(players.today.get()) + "Tag"); }

  /** The cup that marks tournaments: beside Tournament in the browser's Group by choice (Mark, 30 Dec 2026). */
  public static final String CUP = "\uD83C\uDFC6";
  /** The Group by choice's words with the cup in front ("🏆 Tournament"). Tournaments are listed only under that
   *  grouping, never mixed into the others (Mark, 30 Dec 2026: "not to mix the categories"). */
  public static String groupChoice(String words) { return CUP + " " + words; }
  /** The round to open a tournament at: the player's first round with a game not yet reported and not past its due
   *  date (organisers often list only the latest results), else the player's latest round (all played or past), else
   *  null (the first round then). */
  public Schedule.Round currentRound(Schedule s) {
    String me = players.me(s);
    if (me == null) return null;
    String today = players.today.get();
    Schedule.Round last = null;
    for (Schedule.Round x : s.rounds) {
      if (x.training) continue;
      List<Schedule.Slot> sl = s.slots(x, me);
      if (sl.isEmpty()) continue;
      last = x;
      if (s.result(sl.get(0)) != null) continue;
      if (x.due == null || today == null || x.due.compareTo(today) >= 0) return x;
    }
    return last;
  }

  /** Shows a tournament round (scenario code and the round's words), or hides the bar (t null). */
  public void show(Schedule s, Schedule.Round rd, String scenarioCode, String roundWords) {
    if (s == null || t == null || !s.id.equals(t.id)) copy.setText(" ");
    t = s; r = rd; scenario = scenarioCode; round = roundWords;
    fill();
  }
  public Schedule schedule() { return t; }
  public Schedule.Round round() { return r; }

  /** The game this player plays in the round, or null (training, not playing, no pairing yet). */
  public Schedule.Slot slot() {
    if (t == null || r == null || r.training) return null;
    String me = players.me(t);
    if (me == null) return null;
    List<Schedule.Slot> sl = t.slots(r, me);
    if (sl.isEmpty()) return null;
    return sl.get(Math.max(0, Math.min(sl.size() - 1, game.getSelectedIndex())));
  }
  /** What the round presets for this player's game (core Schedule.locks), or null outside a tournament game. */
  public Schedule.Locks locks() { Schedule.Slot sl = slot(); return sl == null ? null : t.locks(r, sl); }

  /** Asks for the player's commandsandcolors.net name, kept with their Discord sign-in. */
  void askCcnet() {
    String cur = players.ccnetName();
    List<String> found = t == null ? null : players.candidates.get(t.id);   // more than one post holds the code: offer those names
    Object[] choices = found == null || found.isEmpty() ? null : found.toArray();
    Object v = JOptionPane.showInputDialog(this, "<html><body style='width:380px'>" + t("ui.tourn.ccnetAsk") + "</body></html>", t("ui.tourn.ccnetTitle"), JOptionPane.QUESTION_MESSAGE, null, choices, choices != null ? choices[0] : cur == null ? "" : cur);
    if (v == null) return;
    players.setCcnetName(v.toString());
    host.changed();
  }
  /** Asks which name to register on the tournament's Discord, copies the line to post, and opens the channel. */
  void register() {
    Schedule s = t;
    String code = s == null ? null : players.code(s);
    if (code == null) return;
    String[] a = players.account.get();
    Object v = JOptionPane.showInputDialog(this, "<html><body style='width:380px'>" + t("ui.tourn.registerAsk") + "</body></html>", t("ui.tourn.registerTitle"), JOptionPane.QUESTION_MESSAGE, null, null, a == null || a[1] == null ? "" : a[1]);
    if (v == null || v.toString().trim().isEmpty()) return;
    String name = v.toString().trim().replaceAll("[<>@]", "");
    if (name.length() > 40) name = name.substring(0, 40);
    toClipboard(SignupProof.registerLine(s.id, name, code));
    copy.setText(t("ui.tourn.lineCopied"));
    if (s.signup != null) players.browse.accept(s.signup);
  }
  static void toClipboard(String text) {
    try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text), null); } catch (Exception ignored) { }
  }
  /** Looks again for the player's sign-up post or Discord registration, off the event thread. */
  void check(Schedule s) {
    if (checking) return;
    checking = true; check.setText(t("ui.tourn.checking")); check.setEnabled(false);
    Thread th = new Thread(() -> {
      try { players.check(s); }
      finally { SwingUtilities.invokeLater(() -> { checking = false; check.setText(t("ui.tourn.checkAgain")); check.setEnabled(true); host.changed(); }); }
    }, "UE tournament check");
    th.setDaemon(true); th.start();
  }

  /** Who is playing, and which game. */
  void fill() {
    filling = true;
    try {
      setVisible(t != null);
      if (t == null) return;
      Schedule s = t;
      String me = players.me(s);
      Players.Who w = players.who(s);
      boolean ccnet = Schedule.CCNET.equals(s.idKind);
      String code = players.code(s), text;
      copyRun = null;
      switch (w) {
        case SIGN_IN:
          text = t("ui.tourn.whoSignIn");
          act.setText(t("ui.tourn.signIn")); actRun = () -> players.signIn.accept(host::changed); break;
        case NEED_CCNET:
          text = t("ui.tourn.whoNeedCcnet");
          act.setText(t("ui.tourn.enterCcnet")); actRun = this::askCcnet; break;
        case NEED_PROOF:
          text = t("ui.tourn.whoNeedProof", esc(players.myId(s)), "<b>" + code + "</b>");
          act.setText(t("ui.tourn.changeCcnet")); actRun = this::askCcnet;
          copyRun = () -> { toClipboard(code); copy.setText(t("ui.tourn.codeCopied")); }; break;
        case PENDING:   // signed up (code in their post, or registered on Discord); the organiser hasn't published the players yet
          text = t(ccnet ? "ui.tourn.whoPending" : "ui.tourn.whoPendingDiscord", esc(players.myId(s)));
          act.setText(t("ui.tourn.changeCcnet")); actRun = ccnet ? this::askCcnet : null; break;
        case REGISTER:
          text = t("ui.tourn.whoRegister");
          act.setText(t("ui.tourn.register")); actRun = this::register; break;
        case NOT_LISTED:
          if (ccnet) {
            boolean open = players.signupOpen(s);
            text = t(open ? "ui.tourn.whoNotListedCcnetCode" : "ui.tourn.whoNotListedCcnet", esc(players.myId(s)), "<b>" + code + "</b>");
            act.setText(t("ui.tourn.changeCcnet")); actRun = this::askCcnet;
            if (open) copyRun = () -> { toClipboard(code); copy.setText(t("ui.tourn.codeCopied")); };
          } else if (players.registration(s) != null) {
            text = t("ui.tourn.whoRegistered", esc(players.myId(s)));
            act.setText(t("ui.tourn.registerAgain")); actRun = this::register;
          } else {
            text = t("ui.tourn.whoNotListedDiscord", esc(players.myId(s))); actRun = null;
          }
          break;
        default:
          text = t(ccnet ? "ui.tourn.whoPlayerCcnet" : players.unconfirmed(s) ? "ui.tourn.whoPlayerUnconfirmed" : "ui.tourn.whoPlayerDiscord", esc(me));
          act.setText(t("ui.tourn.changeCcnet")); actRun = ccnet ? this::askCcnet : null;
      }
      who.setText("<html><body style='width:360px'>" + text + "</body></html>");
      page.setVisible(s.mainPage() != null);
      act.setVisible(actRun != null);
      if (copyRun != null && !copy.getText().equals(t("ui.tourn.codeCopied"))) copy.setText(t("ui.tourn.copyCode"));
      if (w == Players.Who.REGISTER || w == Players.Who.NOT_LISTED && !ccnet) { copy.setVisible(copy.getText().equals(t("ui.tourn.lineCopied"))); copyRun = null; }
      else copy.setVisible(copyRun != null);
      copy.setToolTipText(t("ui.tourn.codeTip"));
      boolean pending = w == Players.Who.PENDING;
      boolean looks = !pending && (w == Players.Who.NEED_PROOF || w == Players.Who.REGISTER || w == Players.Who.NOT_LISTED || players.unconfirmed(s));
      check.setVisible(looks && code != null);
      // by itself, once per sign-in: when the tournament is opened, after a sign-in and after a name is entered (also
      // with no name yet, to find it from the post holding the player's code); Check again is for a post made since
      if (players.worthChecking(s) && !players.checked(s)) { check.setVisible(true); check(s); }
      signup.setVisible(!pending && w != Players.Who.PLAYER && w != Players.Who.REGISTER && players.signupOpen(s));
      int keep = Math.max(0, game.getSelectedIndex());
      List<Schedule.Slot> sl = me == null ? Collections.emptyList() : s.slots(r, me);
      game.removeAllItems();
      for (Schedule.Slot x : sl) game.addItem(t("ui.tourn.gameN", x.game));
      if (sl.size() > 1) game.setSelectedIndex(Math.min(keep, sl.size() - 1));
      game.setVisible(sl.size() > 1);
      gameLabel.setVisible(sl.size() > 1);
    } finally { filling = false; }
  }

  /** The This round panel's words (HTML, no html tags around it): the tournament, what this player plays, the round's pairings and results. */
  public String panelHtml() {
    if (t == null) return "";
    Schedule s = t;
    StringBuilder b = new StringBuilder("<div style='background:#efe3c4; padding:6px; border:1px solid #b59a5a'>");
    b.append("<b>").append(esc(s.name)).append("</b> · ").append(esc(round));
    if (s.organiser != null) b.append(" · ").append(esc(t("ui.tourn.organiser", s.organiser)));
    b.append("<br>");
    if (s.placeholder) b.append("<font color='#8a3b00'><b>").append(t("ui.tourn.placeholder")).append("</b>").append(s.note == null ? "" : " " + esc(s.note)).append("</font><br>");
    if (r.training) b.append(t("ui.tourn.training")).append("<br>");
    else {
      String me = players.me(s);
      Schedule.Slot sl = slot();
      if (me == null && players.who(s) == Players.Who.PENDING) b.append(t("ui.tourn.pendingPanel")).append("<br>");
      else if (me == null) b.append(t(players.signupOpen(s) ? "ui.tourn.notInSignup" : "ui.tourn.notIn")).append("<br>");
      else if (sl == null) b.append(t(s.pairs(r).isEmpty() ? "ui.tourn.notPaired" : "ui.tourn.bye", esc(me))).append("<br>");
      else {
        String side = sl.side == null ? t("ui.tourn.sideDrawn") : "<b>" + esc(players.rules.sideName(scenario, sl.side)) + "</b>";
        b.append(t("ui.tourn.youPlay", side, "<b>" + esc(sl.opponent) + "</b>"));
        if (r.due != null) b.append(" ").append(t("ui.tourn.due", esc(r.due)));
        b.append("<br>");
        if (s.result(sl) != null) b.append("<i>").append(t("ui.tourn.reported")).append("</i><br>");
      }
      List<Schedule.Pair> ps = s.pairs(r);
      if (!ps.isEmpty()) {
        b.append("<font size=2>").append(t("ui.tourn.pairings")).append(" ");
        List<String> l = new ArrayList<>();
        for (Schedule.Pair p : ps) {
          String a = esc(p.a), bb = esc(p.b);
          if (p.game1 != null) { a += " (" + esc(players.rules.sideName(scenario, p.game1)) + ")"; bb += " (" + esc(players.rules.sideName(scenario, Schedule.opposite(p.game1))) + ")"; }
          l.add(a + " v " + bb);
        }
        b.append(String.join(" · ", l)).append("</font><br>");
      }
    }
    b.append("</div><br>");
    return b.toString();
  }
}
