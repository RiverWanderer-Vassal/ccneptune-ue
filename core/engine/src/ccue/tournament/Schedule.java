// SPDX-License-Identifier: LGPL-2.1-only
package ccue.tournament;

import java.util.*;

/**
 * A tournament schedule (file format {@code ccue-tournament/1}, docs/tournaments.md): who plays, which scenario each
 * round, with which sides and settings, and the results so far. Read from the organiser's JSON file; data only. A
 * schedule never changes once read: a new version of the file is a new Schedule.
 */
public final class Schedule {
  public static final String FORMAT = "ccue-tournament/1";
  public static final String TOP = "TOP", BOTTOM = "BOTTOM";

  public final String id, name, game, organiser, referee, updated, minVersion;
  /** The organiser's note shown with the schedule (e.g. what is still a placeholder), or null. */
  public final String note;
  /**
   * Where the tournament is run and how its players are known (Mark, 29 Dec 2026: "not all tourney are managed via
   * cc .net"): site ("commandsandcolors.net", "discord", or any other), the kind of player id ({@link #CCNET} or
   * {@link #DISCORD}), the sign-up page and the day sign-ups close (ISO date), each or null.
   */
  public final String site, idKind, signup, signupCloses;
  public static final String CCNET = "ccnet", DISCORD = "discord", CCNET_SITE = "commandsandcolors.net";
  /** Pairings or players not yet published by the organiser: the module shows them as placeholders. */
  public final boolean placeholder;
  public final Map<String, String> links;
  public final Standard standard;
  public final List<Stage> stages;
  public final List<Player> players;
  public final List<Round> rounds;
  public final List<Result> results;
  /** How results are reported: "open", "sealed" or "forum" (docs/tournaments.md, Mark 14 Dec 2026). */
  public final String reporting;
  public final boolean film;

  /**
   * The settings every game of the tournament is played with (a round may override them). A schedule may preset some
   * settings and leave the rest to the players, or preset them all (Mark, 30 Dec 2026: "they may be options-locked
   * (partially or entirely preset)"): {@code options} are switched on and locked, {@code off} switched off and locked,
   * {@code secureDice} and {@code touchMove} locked only when the schedule names them, and {@code lockAll} switches
   * every other option off and locks it.
   */
  public static final class Standard {
    /** Game option keys switched on, as the game names them. */
    public final List<String> options;
    /** Game option keys switched off and locked. */
    public final List<String> off;
    public final boolean secureDice, touchMove;
    /** Whether the schedule names secureDice / touchMove (else the players choose). */
    public final boolean secureDiceSet, touchMoveSet;
    /** Every option the schedule doesn't switch on is off and locked. */
    public final boolean lockAll;
    Standard(List<String> options, List<String> off, boolean secureDice, boolean secureDiceSet, boolean touchMove, boolean touchMoveSet, boolean lockAll) {
      this.options = options; this.off = off; this.secureDice = secureDice; this.secureDiceSet = secureDiceSet; this.touchMove = touchMove; this.touchMoveSet = touchMoveSet; this.lockAll = lockAll;
    }
    static Standard of(Map<String, Object> m, Standard base) {
      if (m.isEmpty() && base != null) return base;
      List<String> o = new ArrayList<>(base == null ? Collections.emptyList() : base.options);
      if (m.containsKey("options")) { o.clear(); o.addAll(strings(m.get("options"))); }
      List<String> f = new ArrayList<>(base == null ? Collections.emptyList() : base.off);
      if (m.containsKey("off")) { f.clear(); f.addAll(strings(m.get("off"))); }
      boolean sdSet = m.containsKey("secureDice") || base != null && base.secureDiceSet;
      boolean sd = m.containsKey("secureDice") ? bool(m.get("secureDice")) : base != null && base.secureDice;
      boolean tmSet = m.containsKey("touchMove") || base != null && base.touchMoveSet;
      boolean tm = m.containsKey("touchMove") ? bool(m.get("touchMove")) : base != null && base.touchMove;
      boolean all = m.containsKey("lockAll") ? bool(m.get("lockAll")) : base != null && base.lockAll;
      return new Standard(Collections.unmodifiableList(o), Collections.unmodifiableList(f), sd, sdSet, tm, tmSet, all);
    }
  }
  /** The option key a game uses for {@code secureDice} and {@code touchMove} in {@link Locks#value}. */
  public static final String SECURE_DICE = "SECURE_DICE", TOUCH_MOVE = "TOUCH_MOVE";

  /**
   * What a tournament entry presets in the scenario browser: the side (from the player's game, or null when free or
   * drawn), and for each option key whether it is forced on, forced off, or left to the player. Built by
   * {@link #locks}; the game maps its own settings onto the keys.
   */
  public static final class Locks {
    /** TOP or BOTTOM when the side is set by the pairing; null when the player chooses (or the side is drawn). */
    public final String side;
    final Standard st;
    Locks(String side, Standard st) { this.side = side; this.st = st; }
    /** TRUE: switched on and locked; FALSE: switched off and locked; null: the player chooses. */
    public Boolean value(String key) {
      if (SECURE_DICE.equals(key) && st.secureDiceSet) return st.secureDice;
      if (TOUCH_MOVE.equals(key) && st.touchMoveSet) return st.touchMove;
      if (st.options.contains(key)) return Boolean.TRUE;
      if (st.off.contains(key)) return Boolean.FALSE;
      return st.lockAll ? Boolean.FALSE : null;
    }
    public boolean locked(String key) { return value(key) != null; }
    /** Every setting preset (lockAll), so the browser can say "all settings set by the tournament". */
    public boolean all() { return st.lockAll; }
    /** The option keys switched on and locked. */
    public List<String> on() { return st.options; }
  }
  /** The presets for a round: its standard, and the side when the player has a game with a set side. */
  public Locks locks(Round r, Slot sl) { return new Locks(sl == null ? null : sl.side, r == null ? standard : r.standard); }

  /**
   * The tournament's main page, linked from its heading in the browser (Mark, 30 Dec 2026): {@code links.main}, else
   * the sign-up page, else the forum thread; null when there is none.
   */
  public String mainPage() { String m = links.get("main"); return m != null ? m : signup != null ? signup : links.get("forum"); }

  /** The browser's heading tag for this tournament: "signup" (sign-ups open), "placeholder" or "tournament". */
  public String tag(String today) { return signupOpen(today) ? "signup" : placeholder ? "placeholder" : "tournament"; }

  /** A stage: "groups" (heats, each group one side), "swiss", "roundRobin", "knockout" or "ladder". */
  public static final class Stage {
    public final String kind, match, scoring, from; public final List<String> ties; public final int advance;
    Stage(Map<String, Object> m) {
      kind = str(m.get("stage")); match = or(str(m.get("match")), "single"); scoring = or(str(m.get("scoring")), "banners");
      from = str(m.get("from")); ties = strings(m.get("ties")); advance = num(m.get("advance"), 0);
    }
    public boolean bothSides() { return "bothSides".equals(match); }
  }
  public static final class Player {
    /** name: as the organiser lists them; ccnet: their commandsandcolors.net name if not the same; discord: their Discord name. */
    public final String name, group, discord, ccnet;
    Player(Map<String, Object> m) { name = str(m.get("name")); group = str(m.get("group")); discord = str(m.get("discord")); ccnet = str(m.get("ccnet")); }
    /** The player's id of a kind: their commandsandcolors.net name (else their listed name), or Discord name (or null). */
    public String id(String kind) { return DISCORD.equals(kind) ? discord : ccnet != null ? ccnet : name; }
  }
  /** A round: its scenario, dates, and its pairs (given, or made from the groups for a heat). */
  public static final class Round {
    public final String id, scenario, opens, due; public final int stage; public final boolean training;
    /** The round's own page (its article or forum topic), or null: the browser then links the battle's own page. */
    public final String page;
    /** For a heat: which side each group plays ({"Red":"TOP","White":"BOTTOM"}), and the heat's number from 1. */
    public final Map<String, String> groupSides; public final int heat;
    final List<Pair> given;
    public final Standard standard;
    Round(Map<String, Object> m, Standard base) {
      id = str(m.get("round")); scenario = str(m.get("scenario")); opens = str(m.get("opens")); due = str(m.get("due"));
      stage = num(m.get("stage"), 0); training = bool(m.get("training")); heat = num(m.get("heat"), 0); page = str(m.get("page"));
      Map<String, String> gs = new LinkedHashMap<>(); for (Map.Entry<String, Object> e : obj(m.get("groupSides")).entrySet()) gs.put(e.getKey(), up(str(e.getValue())));
      groupSides = Collections.unmodifiableMap(gs);
      List<Pair> ps = new ArrayList<>(); for (Object o : list(m.get("pairs"))) ps.add(new Pair(obj(o)));
      given = Collections.unmodifiableList(ps);
      standard = Standard.of(obj(m.get("standard")), base);
    }
  }
  /** Two players; game1 is the side player a takes in the first game (TOP, BOTTOM, or null: not yet drawn). */
  public static final class Pair {
    public final String a, b, game1;
    Pair(String a, String b, String game1) { this.a = a; this.b = b; this.game1 = game1; }
    Pair(Map<String, Object> m) {
      a = str(m.get("a")); b = str(m.get("b"));
      Object g = m.get("game1");
      game1 = g instanceof Map ? up(str(obj(g).get("a"))) : null;   // "die" or missing: drawn when they meet
    }
    public String other(String p) { return p.equals(a) ? b : p.equals(b) ? a : null; }
    public boolean has(String p) { return p.equals(a) || p.equals(b); }
  }
  /** One game's result: sides, banners and blocks lost, in the order a, b. */
  public static final class Result {
    public final String round, a, b, status, note; public final int game;
    public final String[] sides; public final int[] banners, blocksLost;
    Result(Map<String, Object> m) {
      round = str(m.get("round")); a = str(m.get("a")); b = str(m.get("b")); game = num(m.get("game"), 1);
      status = or(str(m.get("status")), "played"); note = str(m.get("note"));
      List<String> s = strings(m.get("sides")); sides = new String[] { s.size() > 0 ? up(s.get(0)) : null, s.size() > 1 ? up(s.get(1)) : null };
      banners = ints(m.get("banners")); blocksLost = ints(m.get("blocksLost"));
    }
    public Result(String round, int game, String a, String b, String sideA, String sideB, int bannersA, int bannersB, int lostA, int lostB) {
      this.round = round; this.game = game; this.a = a; this.b = b; status = "played"; note = null;
      sides = new String[] { sideA, sideB }; banners = new int[] { bannersA, bannersB }; blocksLost = new int[] { lostA, lostB };
    }
    /** Banners, blocks lost of player p in this game, or null if p did not play it. */
    public int[] of(String p) { int i = p.equals(a) ? 0 : p.equals(b) ? 1 : -1; return i < 0 ? null : new int[] { banners[i], blocksLost[i] }; }
  }

  private Schedule(Map<String, Object> m) {
    id = str(m.get("id")); name = or(str(m.get("name")), id); game = str(m.get("game"));
    organiser = str(m.get("organiser")); referee = or(str(m.get("referee")), organiser); updated = or(str(m.get("updated")), "");
    note = str(m.get("note")); minVersion = or(str(m.get("minVersion")), str(obj(m.get("standard")).get("minVersion"))); placeholder = bool(m.get("placeholder"));
    Map<String, String> l = new LinkedHashMap<>(); for (Map.Entry<String, Object> e : obj(m.get("links")).entrySet()) l.put(e.getKey(), str(e.getValue()));
    links = Collections.unmodifiableMap(l);
    standard = Standard.of(obj(m.get("standard")), null);
    List<Stage> st = new ArrayList<>(); for (Object o : list(m.get("structure"))) st.add(new Stage(obj(o))); stages = Collections.unmodifiableList(st);
    List<Player> pl = new ArrayList<>(); for (Object o : list(m.get("players"))) pl.add(new Player(obj(o))); players = Collections.unmodifiableList(pl);
    List<Round> rs = new ArrayList<>(); for (Object o : list(m.get("rounds"))) rs.add(new Round(obj(o), standard)); rounds = Collections.unmodifiableList(rs);
    List<Result> re = new ArrayList<>(); for (Object o : list(m.get("results"))) re.add(new Result(obj(o))); results = Collections.unmodifiableList(re);
    Map<String, Object> host = obj(m.get("host"));
    site = or(str(host.get("site")), CCNET_SITE);
    idKind = or(str(host.get("idKind")), CCNET_SITE.equalsIgnoreCase(site) ? CCNET : DISCORD);
    signup = or(str(host.get("signup")), null); signupCloses = or(str(host.get("signupCloses")), null);
    Map<String, Object> rep = obj(m.get("reporting"));
    reporting = or(str(rep.get("mode")), "forum"); film = bool(rep.get("film"));
  }

  /** Read a schedule file. Throws IllegalArgumentException, with the reason, if it is not one. */
  public static Schedule parse(String json) {
    Object o = JsonIn.parse(json);
    if (!(o instanceof Map)) throw new IllegalArgumentException("not a schedule: no object");
    Map<String, Object> m = obj(o);
    if (!FORMAT.equals(str(m.get("format")))) throw new IllegalArgumentException("not a schedule: format is not " + FORMAT);
    Schedule s = new Schedule(m);
    if (s.id == null || !s.id.matches("[A-Za-z0-9-]{2,16}")) throw new IllegalArgumentException("bad id: " + s.id);
    return s;
  }

  /** What is wrong with this schedule for this game (empty: it can be used). */
  public List<String> problems(TournamentRules r) {
    List<String> p = new ArrayList<>();
    if (!r.game().equalsIgnoreCase(game)) p.add("for " + game + ", not " + r.game());
    if (minVersion != null && newer(minVersion, r.version())) p.add("needs version " + minVersion + " or later");
    Set<String> names = new HashSet<>();
    for (Player x : players) { if (x.name == null || x.name.trim().isEmpty()) p.add("a player has no name"); else if (!names.add(x.name)) p.add("player listed twice: " + x.name); }
    Set<String> ids = new HashSet<>();
    for (Round x : rounds) {
      if (x.id == null || !ids.add(x.id)) p.add("round id missing or repeated: " + x.id);
      if (x.scenario == null || !r.hasScenario(x.scenario)) p.add(x.id + ": unknown scenario " + x.scenario);
      if (x.stage < 0 || x.stage >= Math.max(1, stages.size())) p.add(x.id + ": no stage " + x.stage);
      for (String sd : x.groupSides.values()) if (!TOP.equals(sd) && !BOTTOM.equals(sd)) p.add(x.id + ": side must be TOP or BOTTOM, not " + sd);
      for (Pair pr : x.given) {
        if (!names.contains(pr.a) && !pr.a.startsWith("winner:")) p.add(x.id + ": unknown player " + pr.a);
        if (!names.contains(pr.b) && !pr.b.startsWith("winner:")) p.add(x.id + ": unknown player " + pr.b);
        if (pr.game1 != null && !TOP.equals(pr.game1) && !BOTTOM.equals(pr.game1)) p.add(x.id + ": side must be TOP or BOTTOM, not " + pr.game1);
      }
      for (String o : x.standard.options) if (!r.knowsOption(o)) p.add(x.id + ": unknown option " + o);
      for (String o : x.standard.off) if (!r.knowsOption(o)) p.add(x.id + ": unknown option " + o);
    }
    for (String o : standard.options) if (!r.knowsOption(o)) p.add("unknown option " + o);
    for (String o : standard.off) if (!r.knowsOption(o)) p.add("unknown option " + o);
    if (signup != null && !signup.startsWith("https://")) p.add("sign-up page must be an https address");
    for (String l : links.values()) if (l != null && !l.startsWith("https://")) p.add("links must be https addresses");
    for (Round x : rounds) if (x.page != null && !x.page.startsWith("https://")) p.add(x.id + ": page must be an https address");
    if (!CCNET.equals(idKind) && !DISCORD.equals(idKind)) p.add("player id kind must be ccnet or discord, not " + idKind);
    for (Result x : results) if (round(x.round) == null) p.add("result for unknown round " + x.round);
    return p;
  }

  /**
   * Are sign-ups open on this day (ISO date, e.g. "2027-01-05")? Only with a sign-up page, before it closes, while no
   * scored round has opened and no result is in.
   */
  public boolean signupOpen(String today) {
    if (signup == null || !results.isEmpty()) return false;
    if (signupCloses != null && today.compareTo(signupCloses) > 0) return false;
    for (Round r : rounds) if (!r.training && r.opens != null && today.compareTo(r.opens) >= 0) return false;
    return true;
  }
  /**
   * The listed player with this id of the schedule's kind (a commandsandcolors.net name, or a Discord name; case
   * ignored), or null. A module offers a player's games only to the person whose own id this is.
   */
  public Player playerById(String id) {
    if (id == null || id.trim().isEmpty()) return null;
    for (Player p : players) { String x = p.id(idKind); if (x != null && x.trim().equalsIgnoreCase(id.trim())) return p; }
    return null;
  }

  public Round round(String id) { for (Round x : rounds) if (x.id.equals(id)) return x; return null; }
  public Stage stage(Round r) { return stages.isEmpty() ? null : stages.get(Math.min(r.stage, stages.size() - 1)); }
  public Player player(String name) { for (Player x : players) if (x.name.equals(name)) return x; return null; }
  /** The groups in the order players list them. */
  public List<String> groups() { List<String> g = new ArrayList<>(); for (Player x : players) if (x.group != null && !g.contains(x.group)) g.add(x.group); return g; }
  public List<String> members(String group) { List<String> l = new ArrayList<>(); for (Player x : players) if (group.equals(x.group)) l.add(x.name); return l; }

  /**
   * A round's pairs: as given, else for a heat made from the two groups (player i of the first group against player
   * (i + heat - 1) of the second, so each heat meets someone new; Mark McGilchrist's mini-tournament heats), with
   * player a in the group that plays groupSides' first side.
   */
  public List<Pair> pairs(Round r) {
    if (!r.given.isEmpty() || r.training) return r.given;
    Stage st = stage(r);
    if (st == null || !"groups".equals(st.kind) || r.heat < 1 || r.groupSides.size() < 2) return Collections.emptyList();
    Iterator<Map.Entry<String, String>> it = r.groupSides.entrySet().iterator();
    Map.Entry<String, String> ga = it.next(), gb = it.next();
    List<String> A = members(ga.getKey()), B = members(gb.getKey());
    List<Pair> out = new ArrayList<>();
    if (A.isEmpty() || B.isEmpty()) return out;
    int n = Math.max(A.size(), B.size());
    for (int i = 0; i < n && i < A.size(); i++) {
      int j = (i + r.heat - 1) % B.size();
      out.add(new Pair(A.get(i), B.get(j), ga.getValue()));
    }
    return out;
  }

  /** The games a player has in a round: none if not paired (a bye, or not in it). */
  public List<Slot> slots(Round r, String player) {
    List<Slot> out = new ArrayList<>();
    for (Pair p : pairs(r)) {
      if (!p.has(player)) continue;
      boolean isA = p.a.equals(player);
      String g1 = p.game1 == null ? null : isA ? p.game1 : opposite(p.game1);
      out.add(new Slot(r, p, 1, player, p.other(player), g1));
      if (stage(r) != null && stage(r).bothSides()) out.add(new Slot(r, p, 2, player, p.other(player), g1 == null ? null : opposite(g1)));
    }
    return out;
  }
  /** One game a player is to play: which round, game number, opponent and side (null: drawn when they meet). */
  public static final class Slot {
    public final Round round; public final Pair pair; public final int game; public final String player, opponent, side;
    Slot(Round round, Pair pair, int game, String player, String opponent, String side) { this.round = round; this.pair = pair; this.game = game; this.player = player; this.opponent = opponent; this.side = side; }
  }
  /** The result of a slot's game, if reported. */
  public Result result(Slot s) {
    for (Result x : results) if (x.round.equals(s.round.id) && x.game == s.game && s.pair.has(x.a) && s.pair.has(x.b)) return x;
    return null;
  }
  /** The round a player plays now: the first round, in schedule order, with a game of theirs not yet reported. */
  public Round current(String player) {
    for (Round r : rounds) { if (r.training) continue; for (Slot s : slots(r, player)) if (result(s) == null) return r; }
    return null;
  }

  /**
   * The option a game carries to say which tournament game it is, enough for either player's module to name both
   * players and their sides: TOURNAMENT:&lt;id&gt;:&lt;round&gt;:G&lt;n&gt;:P&lt;pair index in the round&gt;:&lt;side of the pair's a&gt;.
   * playerSide is the side the slot's player takes (the slot's own side, or the one drawn when the schedule leaves it open).
   */
  public String gameOption(Slot s, String playerSide) {
    String side = playerSide != null ? playerSide : s.side;
    String sideA = side == null ? "OPEN" : s.player.equals(s.pair.a) ? side : opposite(side);
    return "TOURNAMENT:" + id + ":" + s.round.id + ":G" + s.game + ":P" + pairIndex(s) + ":" + sideA;
  }
  public String gameOption(Slot s) { return gameOption(s, null); }
  int pairIndex(Slot s) { List<Pair> ps = pairs(s.round); for (int i = 0; i < ps.size(); i++) if (ps.get(i).a.equals(s.pair.a) && ps.get(i).b.equals(s.pair.b)) return i; return -1; }
  /** {tournament id, round id, game number, pair index, side of a} from a game's options, or null. */
  public static String[] fromOptions(Collection<String> options) {
    if (options != null) for (String o : options) if (o.startsWith("TOURNAMENT:")) {
      String[] f = o.split(":");
      if (f.length == 6 && f[3].startsWith("G") && f[4].startsWith("P")) return new String[] { f[1], f[2], f[3].substring(1), f[4].substring(1), f[5] };
    }
    return null;
  }
  /** The pair a game's option names, or null (a schedule that changed since, or another tournament's game). */
  public Pair pairOf(String[] f) {
    if (f == null || !id.equals(f[0]) || round(f[1]) == null) return null;
    List<Pair> ps = pairs(round(f[1]));
    int k = num(f[3]);
    return k >= 0 && k < ps.size() ? ps.get(k) : null;
  }
  /**
   * A finished game's result for the forum post, from its option and the figures by side (index 0 TOP, 1 BOTTOM), or
   * null if the option does not name a pair of this schedule.
   */
  public Result resultOf(String[] f, int[] bannersBySide, int[] blocksLostBySide) {
    Pair p = pairOf(f);
    if (p == null || (!TOP.equals(f[4]) && !BOTTOM.equals(f[4]))) return null;
    int ia = TOP.equals(f[4]) ? 0 : 1, ib = 1 - ia;
    return new Result(f[1], num(f[2]), p.a, p.b, f[4], opposite(f[4]), bannersBySide[ia], bannersBySide[ib], blocksLostBySide[ia], blocksLostBySide[ib]);
  }

  public static String opposite(String side) { return TOP.equals(side) ? BOTTOM : BOTTOM.equals(side) ? TOP : null; }
  /** Is version a newer than b (dotted numbers)? */
  public static boolean newer(String a, String b) {
    String[] x = a.split("[.\\-]"), y = (b == null ? "0" : b).split("[.\\-]");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
      if (p != q) return p > q;
    }
    return false;
  }

  // ---- reading helpers
  static int num(String s) { try { return Integer.parseInt(s.replaceAll("\\D", "")); } catch (RuntimeException e) { return 0; } }
  static String str(Object o) { return o == null ? null : o instanceof Double && (Double) o == Math.rint((Double) o) ? String.valueOf(((Double) o).longValue()) : String.valueOf(o); }
  static String or(String s, String d) { return s == null || s.isEmpty() ? d : s; }
  static String up(String s) { return s == null ? null : s.toUpperCase(Locale.ROOT); }
  static boolean bool(Object o) { return Boolean.TRUE.equals(o); }
  static int num(Object o, int d) { return o instanceof Number ? ((Number) o).intValue() : d; }
  static int[] ints(Object o) { List<Object> l = list(o); int[] r = new int[2]; for (int i = 0; i < 2 && i < l.size(); i++) r[i] = num(l.get(i), 0); return r; }
  @SuppressWarnings("unchecked") static Map<String, Object> obj(Object o) { return o instanceof Map ? (Map<String, Object>) o : Collections.emptyMap(); }
  @SuppressWarnings("unchecked") static List<Object> list(Object o) { return o instanceof List ? (List<Object>) o : Collections.emptyList(); }
  static List<String> strings(Object o) { List<String> r = new ArrayList<>(); for (Object x : list(o)) r.add(str(x)); return Collections.unmodifiableList(r); }
}
