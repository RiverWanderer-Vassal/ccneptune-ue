package ccue.table;

import ccue.table.TableMsg.Kind;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * The table, as one computer sees it (spec "Multiplayer table setup for the UE modules", Mark, 22 Nov 2026). Every
 * player's module runs one. Only the host's decides: a request from anyone (the host's own included) becomes the next
 * {@link SeatRecord}, which goes to everyone as a {@link Kind#GRANT}; the others only ever take the newest grant. In an
 * offline game (email or solo) there is no host and no approval: the player's own requests are granted at once.
 *
 * <p>It knows nothing of VASSAL: messages go out through {@code send} (the VASSAL side wraps them in a command sent to
 * the room, not logged) and come in through {@link #receive}; time comes from {@code clock}, so the tests run the
 * three-minute and two-minute timers in an instant. {@link #tick()} is called about once a second and
 * {@link #turnEnded()} when a turn ends (seat changes asked for during play are granted then).
 *
 * <p>The rules go by army, not by total (spec "Rules go by army"): {@link #mode} and {@link #mayControl}.
 */
public final class TableHost {
  public static final long ALIVE_MS = 20_000, AWAY_MS = 45_000, HOST_GONE_MS = 120_000, CIC_TAKE_MS = 180_000, CIC_APPROVE_MS = 120_000;

  /** How an army is played: one player holds everything; two play free-form (both move any piece, the CiC included);
   *  three or more own sections (each moves only his own; the CiC also moves the sections nobody holds). */
  public enum Mode { SOLE, FREE, SECTIONS }

  /** Told of a CiC handover (a distinct event, spec "Fair play": the secure-hands client attaches here). */
  public interface CicHandover { void handedOver(String army, String fromTag, String toTag); }

  private final TableGame game; private final Identity me; private final String conn, myName, myModule;
  private final LongSupplier clock; private final Consumer<TableMsg> send;
  private final SecureRandom random = new SecureRandom();
  private SeatRecord record;
  private final Map<String, Long> seen = new HashMap<>();
  private final Map<String, String> connOf = new HashMap<>();          // proven tag -> its connection
  private final Map<String, TableMsg> hellos = new HashMap<>();        // conn -> its hello (host)
  private final Map<String, String> challenges = new HashMap<>();      // conn -> nonce (host)
  private final List<TableMsg> queued = new ArrayList<>();             // granted at the end of the turn (host)
  private final Map<String, Pending> pending = new HashMap<>();        // army -> a CiC change waiting (host)
  private final Map<String, String[]> pendingView = new HashMap<>();   // army -> {tag, until} as broadcast (everyone)
  private final Map<String, Former> former = new HashMap<>();          // army -> a CiC away after a handover (host)
  private long lastAlive = Long.MIN_VALUE / 2;
  private boolean joined;

  public final List<Consumer<SeatRecord>> onRecord = new CopyOnWriteArrayList<>();
  /** Events, on the deciding computer only (it writes them to the log, which everyone gets, and the .seats file). */
  public final List<Consumer<TableEvent>> onEvent = new CopyOnWriteArrayList<>();
  /** The host's refusals of this player's own requests: a UI text key and its arguments. */
  public final List<Consumer<List<String>>> onRefused = new CopyOnWriteArrayList<>();
  public final List<CicHandover> onCicHandover = new CopyOnWriteArrayList<>();

  private static final class Pending { final String tag; final long since; final boolean voluntary; Pending(String t, long s, boolean v) { tag = t; since = s; voluntary = v; } }
  private static final class Former { final String tag; final Set<String> sections; Former(String t, Set<String> s) { tag = t; sections = s; } }

  public TableHost(TableGame game, Identity me, String myName, String myModule, LongSupplier clock, Consumer<TableMsg> send) {
    this.game = game; this.me = me; this.myName = myName; this.myModule = myModule == null ? "" : myModule; this.clock = clock; this.send = send;
    byte[] b = new byte[8]; random.nextBytes(b); StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x & 0xff)); conn = s.toString();
    record = SeatRecord.empty("", false);   // nobody decides until this computer hosts, joins or goes offline
  }

  // ---------------------------------------------------------------- opening a table

  /** A new online game: I am the host, seated as an observer until I seat myself. */
  public void hostNew() {
    connOf.put(me.tag(), conn); seen.put(me.tag(), now()); joined = true;
    SeatRecord r = new SeatRecord(record.version + 1, me.tag(), false, false, Collections.singletonList(myRow(Collections.emptyList())));
    grant(r, new TableEvent(TableEvent.Kind.HOST, r.version, myName));
  }
  /** An offline game (email, solo, a log): no host and no approval; whoever loads it seats himself, both armies if he likes. */
  public void offline(SeatRecord saved) {
    connOf.put(me.tag(), conn); seen.put(me.tag(), now()); joined = true;
    SeatRecord base = saved == null ? SeatRecord.empty("", true) : saved;
    List<SeatRecord.Row> rows = new ArrayList<>(base.rows);
    if (base.row(me.tag()) == null) rows.add(myRow(Collections.emptyList()));
    accept(new SeatRecord(Math.max(base.version, record.version) + 1, "", base.started, true, rows), true);
  }
  /** A save reloaded online by me: I am host until I hand it over; every seat is kept for its player's return. */
  public void hostSaved(SeatRecord saved) {
    connOf.put(me.tag(), conn); seen.put(me.tag(), now()); joined = true;
    List<SeatRecord.Row> rows = new ArrayList<>(saved.rows);
    if (saved.row(me.tag()) == null) rows.add(myRow(Collections.emptyList()));
    else rows.set(rows.indexOf(saved.row(me.tag())), saved.row(me.tag()).named(myName, myModule));
    SeatRecord r = new SeatRecord(Math.max(saved.version, record.version) + 1, me.tag(), saved.started, false, rows);
    grant(r, new TableEvent(TableEvent.Kind.HOST, r.version, myName));
  }
  /** Joining a table in the room: say hello (the host challenges, the proof seats me back or adds me as an observer). */
  public void join() { joined = true; seen.put(me.tag(), now()); send.accept(msg(Kind.HELLO, myName, myModule, me.publicKey())); }

  private SeatRecord.Row myRow(Collection<String> holds) { return new SeatRecord.Row(me.tag(), myName, holds, false, false, myModule, ""); }

  // ---------------------------------------------------------------- what everyone can ask

  public SeatRecord record() { return record; }
  public String myTag() { return me.tag(); }
  public String connection() { return conn; }
  public boolean isHost() { return record.isHost(me.tag()); }
  /** Whether this computer decides: the host's, or anyone's in an offline game. */
  public boolean decider() { return record.offline || isHost(); }
  public long now() { return clock.getAsLong(); }

  /** Ask for something: decided here if this computer decides, else sent to the host. */
  public void request(Kind k, String... args) {
    TableMsg m = msg(k, args);
    if (decider()) handle(m, false); else send.accept(m);
  }
  private TableMsg msg(Kind k, String... args) { return new TableMsg(k, me.tag(), conn, args); }

  public Mode mode(String army) {
    int n = record.playing(army).size();
    return n <= 1 ? Mode.SOLE : n == 2 ? Mode.FREE : Mode.SECTIONS;
  }
  /** May this player move the pieces of this command of this army? */
  public boolean mayControl(String tag, String army, String command) {
    SeatRecord.Row r = record.row(tag); if (r == null) return false;
    boolean plays = false; for (String k : r.holds) if (TableGame.armyOf(k).equals(army)) plays = true;
    if (!plays) return false;
    if (record.offline || mode(army) != Mode.SECTIONS) return true;
    if (r.holds.contains(TableGame.key(army, command))) return true;
    TableGame.Army a = army(army);
    return a != null && record.holder(army, command) == null && r.holds.contains(TableGame.key(army, a.cic().id));
  }
  /** The commands of an army this player controls (his own, and the unheld sections when he is its CiC). */
  public Set<String> controls(String tag, String army) {
    Set<String> s = new LinkedHashSet<>(); TableGame.Army a = army(army); if (a == null) return s;
    for (TableGame.Command c : a.commands) if (mayControl(tag, army, c.id)) s.add(c.id);
    return s;
  }
  public boolean present(String tag) {
    if (tag.equals(me.tag())) return true;
    if (record.offline) return false;
    Long t = seen.get(tag); return t != null && now() - t < AWAY_MS;
  }
  /** How long since we last heard from this player (ms); Long.MAX_VALUE if never. */
  public long awayFor(String tag) { if (tag.equals(me.tag())) return 0; Long t = seen.get(tag); return t == null ? Long.MAX_VALUE : now() - t; }
  /** The CiC an army waits for (online, the CiC's player away), or null. */
  public String waitingFor(String army) {
    SeatRecord.Row c = cicRow(army);
    return c != null && !c.robot && !record.offline && !present(c.tag) ? c.name : null;
  }
  public boolean hostPresent() { return record.offline || present(record.host); }
  /** The player waiting to take an army's command cards, or null. */
  public String cicPending(String army) { String[] p = pendingView.get(army); return p == null ? null : p[0]; }
  public boolean mayTakeCic(String army) {
    SeatRecord.Row c = cicRow(army), mine = record.row(me.tag());
    return record.started && !record.offline && c != null && !c.robot && mine != null && army.equals(mine.army()) && c != mine && awayFor(c.tag) >= CIC_TAKE_MS && cicPending(army) == null;
  }
  public boolean mayApproveCic(String army) { return cicPending(army) != null && approver(army, me.tag()); }

  /** Why the host may not start yet: UI text keys with their arguments (empty: Start lights). */
  public List<List<String>> startBlockers() {
    List<List<String>> b = new ArrayList<>();
    for (TableGame.Army a : game.armies()) if (record.holder(a.id, a.cic().id) == null) b.add(Arrays.asList("table.block.cic", a.name));
    SeatRecord.Row host = record.row(record.host);
    String version = host == null ? myModule : host.module;
    for (SeatRecord.Row r : record.rows) {
      if (r.robot || !r.seated()) continue;
      if (!r.ready) b.add(Arrays.asList("table.block.ready", r.name));
      if (!r.module.equals(version)) b.add(Arrays.asList("table.block.version", r.name, r.module, version));
    }
    return b;
  }
  public boolean canStart() { return !record.started && startBlockers().isEmpty(); }

  // ---------------------------------------------------------------- the wire

  /** A message from another computer. */
  public void receive(TableMsg m) {
    if (!m.from.isEmpty() && m.conn.equals(connOf.get(m.from))) seen.put(m.from, now());
    switch (m.kind) {
      case GRANT: {
        SeatRecord r; try { r = SeatRecord.decode(m.arg(0)); } catch (RuntimeException e) { return; }
        if (!r.host.isEmpty()) { connOf.putIfAbsent(r.host, m.conn); if (m.conn.equals(connOf.get(r.host)) || m.from.equals(r.host)) seen.put(r.host, now()); }
        accept(r, false); return;
      }
      case CHALLENGE:
        connOf.putIfAbsent(m.from, m.conn); seen.put(m.from, now());
        if (m.arg(0).equals(conn)) send.accept(msg(Kind.PROOF, m.arg(1), me.sign(m.arg(1))));
        else if (!decider()) challenges.put(m.arg(0), m.arg(1));   // everyone checks proofs, to know who is here
        return;
      case HELLO:
        if (!decider()) { hellos.put(m.conn, m); return; }
        break;
      case PROOF:
        if (!decider()) {
          TableMsg h = hellos.remove(m.conn); String n = challenges.remove(m.conn);
          if (h != null && n != null && n.equals(m.arg(0)) && Identity.verify(m.from, h.arg(2), n, m.arg(1))) {
            String was = connOf.get(m.from);
            if (was == null || was.equals(m.conn) || !present(m.from)) { connOf.put(m.from, m.conn); seen.put(m.from, now()); }   // a second copy: the host refuses it
          }
          return;
        }
        break;
      case REFUSED:
        if (m.arg(0).equals(me.tag()) || m.arg(0).equals(conn)) { List<String> why = new ArrayList<>(m.args.subList(1, m.args.size())); for (Consumer<List<String>> c : onRefused) c.accept(why); }
        return;
      case CIC_PENDING: pendingView.put(m.arg(0), new String[] { m.arg(1), m.arg(2) }); fireRecord(); return;
      case CIC_CLEARED: pendingView.remove(m.arg(0)); fireRecord(); return;
      case ALIVE: return;
      default:
    }
    if (decider()) handle(m, false);
  }

  /** A record seen before the host's grant (a late arrival's copy from the game's sync): shown, never decided on. */
  public void preview(SeatRecord r) { if (!decider()) accept(r, false); }

  /** A grant: the newer version wins (a stale grant is ignored). */
  private void accept(SeatRecord r, boolean force) {
    if (!force && r.version <= record.version) return;
    record = r;
    for (String a : new ArrayList<>(pendingView.keySet())) if (cicRow(a) == null) pendingView.remove(a);
    fireRecord();
  }
  private void fireRecord() { for (Consumer<SeatRecord> c : onRecord) c.accept(record); }

  private void grant(SeatRecord r, TableEvent... events) {
    accept(r, true);
    if (!r.offline) send.accept(msg(Kind.GRANT, r.encode()));
    for (TableEvent e : events) for (Consumer<TableEvent> c : onEvent) c.accept(e);
  }
  private void refuse(TableMsg m, String reason, String... args) {
    List<String> a = new ArrayList<>(); a.add(m.from.isEmpty() ? m.conn : m.from); a.add(reason); a.addAll(Arrays.asList(args));
    if (m.from.equals(me.tag()) && m.conn.equals(conn)) { for (Consumer<List<String>> c : onRefused) c.accept(a.subList(1, a.size())); }
    else send.accept(new TableMsg(Kind.REFUSED, me.tag(), conn, a));
    SeatRecord.Row r = record.row(m.from);
    for (Consumer<TableEvent> c : onEvent) c.accept(new TableEvent(TableEvent.Kind.REFUSED, record.version, r == null ? m.from : r.name, reason));
  }

  // ---------------------------------------------------------------- the host's decisions

  private boolean mine(TableMsg m) { return m.from.equals(me.tag()) && m.conn.equals(conn); }
  private boolean proven(TableMsg m) { return mine(m) || (!m.from.isEmpty() && m.conn.equals(connOf.get(m.from)) && record.row(m.from) != null); }
  private boolean fromHost(TableMsg m) { return mine(m) && decider(); }

  private void handle(TableMsg m, boolean dequeued) {
    switch (m.kind) {
      case HELLO: {
        hellos.put(m.conn, m);
        byte[] b = new byte[16]; random.nextBytes(b); String nonce = Base64.getEncoder().encodeToString(b);
        challenges.put(m.conn, nonce);
        send.accept(msg(Kind.CHALLENGE, m.conn, nonce));
        return;
      }
      case PROOF: { proof(m); return; }
      default:
    }
    if (!proven(m)) { refuse(m, "table.refused.unknown"); return; }
    SeatRecord.Row who = record.row(m.from);
    boolean play = record.started && !record.offline;
    switch (m.kind) {
      case READY:
        if (record.started) return;
        grant(record.withRow(who.ready(m.arg(0).equals("1"))), new TableEvent(TableEvent.Kind.READY, record.version + 1, who.name, m.arg(0)));
        return;
      case ASK: {
        if (record.started) { refuse(m, "table.refused.started"); return; }
        String k = m.arg(0);
        if (!k.isEmpty() && !valid(k)) { refuse(m, "table.refused.bad"); return; }
        grant(record.withRow(who.asked(k)));
        return;
      }
      case TAKE: {
        if (!play) { if (!m.args.isEmpty()) handle(new TableMsg(Kind.ASK, m.from, m.conn, m.arg(0)), false); return; }
        String army = who.army();
        for (String k : m.args) if (!valid(k) || !TableGame.armyOf(k).equals(army) || owner(k) != null) { refuse(m, "table.refused.notFree", label(k)); return; }
        if (!dequeued) { queued.add(m); return; }
        Set<String> h = new LinkedHashSet<>(who.holds); h.addAll(m.args);
        grant(record.withRow(who.holds(h)), new TableEvent(TableEvent.Kind.TOOK, record.version + 1, who.name, labels(m.args)));
        return;
      }
      case GIVE_UP: {
        for (String k : m.args) if (!who.holds.contains(k)) { refuse(m, "table.refused.notYours", label(k)); return; }
        if (play) for (String k : m.args) if (isCicKey(k)) { refuse(m, "table.refused.cicKeeps"); return; }
        if (play && !dequeued) { queued.add(m); return; }
        Set<String> h = new LinkedHashSet<>(who.holds); h.removeAll(m.args);
        grant(record.withRow(who.holds(h)), new TableEvent(TableEvent.Kind.GAVE_UP, record.version + 1, who.name, labels(m.args)));
        return;
      }
      case HAND_CIC: {
        String army = m.arg(0), to = m.arg(1); SeatRecord.Row c = cicRow(army), t = record.row(to);
        if (!play || c != who || t == null || t == who || t.robot || !present(to) || (t.army() != null && !t.army().equals(army))) { refuse(m, "table.refused.bad"); return; }
        ask(army, to, true);
        return;
      }
      case TAKE_CIC: {
        String army = m.arg(0); SeatRecord.Row c = cicRow(army);
        if (!play || c == null || c.robot || who == c || !army.equals(who.army()) || awayFor(c.tag) < CIC_TAKE_MS) { refuse(m, "table.refused.cicHere"); return; }
        if (pending.containsKey(army)) { refuse(m, "table.refused.cicAsked"); return; }
        ask(army, who.tag, false);
        return;
      }
      case APPROVE_CIC: {
        String army = m.arg(0); Pending p = pending.get(army);
        if (p == null) return;
        if (!approver(army, m.from)) { refuse(m, "table.refused.notApprover"); return; }
        if (m.arg(1).equals("1")) handOver(army, p);
        else { pending.remove(army); pendingView.remove(army); send.accept(msg(Kind.CIC_CLEARED, army));
          for (Consumer<TableEvent> c : onEvent) c.accept(new TableEvent(TableEvent.Kind.CIC_DECLINED, record.version, armyName(army), nameOf(p.tag))); fireRecord(); }
        return;
      }
      default:
    }
    // the host's own
    if (!fromHost(m)) { refuse(m, "table.refused.hostOnly"); return; }
    switch (m.kind) {
      case SEAT: {
        String tag = m.arg(0); SeatRecord.Row t = record.row(tag);
        List<String> keys = new ArrayList<>(); for (String k : m.args.subList(1, m.args.size())) if (!k.isEmpty()) keys.add(k);
        if (t == null) { refuse(m, "table.refused.bad"); return; }
        String army = null;
        for (String k : keys) { if (!valid(k)) { refuse(m, "table.refused.bad"); return; } if (army != null && !army.equals(TableGame.armyOf(k)) && !record.offline) { refuse(m, "table.refused.oneArmy"); return; } army = TableGame.armyOf(k); }
        if (play) {
          // the CiC keeps the command cards while he is here; one away three minutes may be replaced by the host
          for (String k : keys) { SeatRecord.Row o = owner(k); if (isCicKey(k) && o != null && o != t && present(o.tag)) { refuse(m, "table.refused.cicKeeps"); return; } }
          for (String k : t.holds) if (isCicKey(k) && !keys.contains(k)) { refuse(m, "table.refused.cicKeeps"); return; }
          boolean cicNow = false; for (String k : keys) if (isCicKey(k) && owner(k) != t) cicNow = true;
          if (!cicNow && !dequeued) { queued.add(m); return; }
        }
        String cicFrom = null;
        List<SeatRecord.Row> rows = new ArrayList<>();
        for (SeatRecord.Row r : record.rows) {
          if (r.tag.equals(tag)) { rows.add(keys.isEmpty() ? r.observer() : r.holds(keys).asked("")); continue; }
          Set<String> h = new LinkedHashSet<>(r.holds); for (String k : keys) if (h.remove(k) && isCicKey(k)) cicFrom = r.tag;
          rows.add(h.size() == r.holds.size() ? r : r.holds(h));
        }
        SeatRecord next = record.with(rows);
        List<TableEvent> ev = new ArrayList<>(); ev.add(new TableEvent(TableEvent.Kind.SEATED, next.version, t.name, labels(keys)));
        if (play && cicFrom != null) ev.add(new TableEvent(TableEvent.Kind.CIC_HANDOVER, next.version, armyName(army), nameOf(cicFrom), t.name));
        grant(next, ev.toArray(new TableEvent[0]));
        if (play && cicFrom != null) for (CicHandover h : onCicHandover) h.handedOver(army, cicFrom, tag);
        return;
      }
      case LAYOUT: {
        if (record.started) { refuse(m, "table.refused.started"); return; }
        SeatRecord next = Layouts.fill(record, game, Integer.parseInt(m.arg(0)), m.arg(1).equals("1"));
        List<TableEvent> ev = new ArrayList<>();
        for (SeatRecord.Row r : next.rows) { SeatRecord.Row o = record.row(r.tag); if (o == null || !o.holds.equals(r.holds)) ev.add(new TableEvent(TableEvent.Kind.SEATED, next.version, r.name, labels(r.holds))); }
        grant(next, ev.toArray(new TableEvent[0]));
        return;
      }
      case ROBOT: {
        String army = m.arg(0); TableGame.Army a = army(army); boolean on = m.arg(1).equals("1");
        if (a == null) { refuse(m, "table.refused.bad"); return; }
        if (play && !dequeued) { queued.add(m); return; }
        String rt = SeatRecord.robotTag(army);
        List<SeatRecord.Row> rows = new ArrayList<>();
        Set<String> all = new LinkedHashSet<>(); for (TableGame.Command c : a.commands) all.add(TableGame.key(army, c.id));
        for (SeatRecord.Row r : record.rows) {
          if (r.tag.equals(rt)) continue;
          if (!on) { rows.add(r); continue; }
          Set<String> h = new LinkedHashSet<>(r.holds); h.removeAll(all); rows.add(h.size() == r.holds.size() ? r : r.holds(h));
        }
        if (on) rows.add(new SeatRecord.Row(rt, "VarRobot", all, true, true, "", ""));
        SeatRecord next = record.with(rows);
        grant(next, new TableEvent(TableEvent.Kind.ROBOT, next.version, a.name, on ? "1" : "0"));
        return;
      }
      case START: {
        if (!canStart()) { refuse(m, "table.refused.notReady"); return; }
        SeatRecord next = record.startedNow();
        grant(next, new TableEvent(TableEvent.Kind.STARTED, next.version));
        return;
      }
      case HAND_HOST: {
        SeatRecord.Row t = record.row(m.arg(0));
        if (t == null || t.robot || !present(t.tag) || record.offline) { refuse(m, "table.refused.bad"); return; }
        SeatRecord next = record.withHost(t.tag);
        grant(next, new TableEvent(TableEvent.Kind.HOST, next.version, t.name));
        return;
      }
      default:
    }
  }

  private void proof(TableMsg m) {
    TableMsg hello = hellos.get(m.conn); String nonce = challenges.get(m.conn);
    if (hello == null || nonce == null || !nonce.equals(m.arg(0)) || !Identity.verify(m.from, hello.arg(2), nonce, m.arg(1))) { refuse(m, "table.refused.proof"); return; }
    challenges.remove(m.conn); hellos.remove(m.conn);
    String was = connOf.get(m.from);
    if (m.from.equals(me.tag()) || (was != null && !was.equals(m.conn) && present(m.from))) { refuse(m, "table.refused.twice"); return; }
    connOf.put(m.from, m.conn); seen.put(m.from, now());
    SeatRecord.Row r = record.row(m.from);
    String name = hello.arg(0), module = hello.arg(1);
    if (r == null) {
      SeatRecord next = record.withRow(new SeatRecord.Row(m.from, name, Collections.emptyList(), false, false, module, ""));
      grant(next, new TableEvent(TableEvent.Kind.JOINED, next.version, name));
      return;
    }
    SeatRecord next = record.withRow(r.named(name, module));
    grant(next, new TableEvent(TableEvent.Kind.BACK, next.version, name, labels(r.holds)));
    for (Map.Entry<String, Former> e : new ArrayList<>(former.entrySet())) if (e.getValue().tag.equals(m.from)) {
      // the old CiC back after a handover: on the sections the new CiC held before (at the end of the turn)
      String army = e.getKey(); SeatRecord.Row c = cicRow(army);
      former.remove(army);
      if (c == null) continue;
      List<String> back = new ArrayList<>(); for (String s : e.getValue().sections) if (c.holds.contains(s)) back.add(s);
      Set<String> mine = new LinkedHashSet<>(record.row(m.from).holds); mine.addAll(back);
      TableMsg seat = new TableMsg(Kind.SEAT, me.tag(), conn, prepend(m.from, mine));
      if (record.started) queued.add(seat); else handle(seat, true);
      for (Consumer<TableEvent> cb : onEvent) cb.accept(new TableEvent(TableEvent.Kind.CIC_RETURN, record.version, armyName(army), name, labels(back)));
    }
  }
  private static List<String> prepend(String a, Collection<String> rest) { List<String> l = new ArrayList<>(); l.add(a); l.addAll(rest); return l; }

  private void ask(String army, String tag, boolean voluntary) {
    pending.put(army, new Pending(tag, now(), voluntary));
    String until = String.valueOf(now() + CIC_APPROVE_MS);
    pendingView.put(army, new String[] { tag, until });
    send.accept(msg(Kind.CIC_PENDING, army, tag, until));
    for (Consumer<TableEvent> c : onEvent) c.accept(new TableEvent(TableEvent.Kind.CIC_ASKED, record.version, armyName(army), nameOf(tag)));
    fireRecord();
  }
  /** The opposing CiC (any other army's, a human's) or the host may approve a CiC change. */
  private boolean approver(String army, String tag) {
    if (record.isHost(tag)) return true;
    for (TableGame.Army a : game.armies()) if (!a.id.equals(army)) { SeatRecord.Row c = cicRow(a.id); if (c != null && !c.robot && c.tag.equals(tag)) return true; }
    return false;
  }
  private void handOver(String army, Pending p) {
    pending.remove(army); pendingView.remove(army); send.accept(msg(Kind.CIC_CLEARED, army));
    SeatRecord.Row old = cicRow(army), nw = record.row(p.tag);
    if (old == null || nw == null) { fireRecord(); return; }
    Set<String> prior = new LinkedHashSet<>(); for (String k : nw.holds) if (TableGame.armyOf(k).equals(army)) prior.add(k);
    Set<String> nh = new LinkedHashSet<>(prior); for (String k : old.holds) if (TableGame.armyOf(k).equals(army)) nh.add(k);
    Set<String> oh = new LinkedHashSet<>(old.holds); oh.removeIf(k -> TableGame.armyOf(k).equals(army));
    if (p.voluntary) oh.addAll(prior); else former.put(army, new Former(old.tag, prior));
    List<SeatRecord.Row> rows = new ArrayList<>();
    for (SeatRecord.Row r : record.rows) rows.add(r == old ? r.holds(oh) : r == nw ? r.holds(nh) : r);
    SeatRecord next = record.with(rows);
    grant(next, new TableEvent(TableEvent.Kind.CIC_HANDOVER, next.version, armyName(army), old.name, nw.name));
    for (CicHandover h : onCicHandover) h.handedOver(army, old.tag, nw.tag);
  }

  // ---------------------------------------------------------------- time and turns

  /** About once a second: heartbeats, the host's succession and the CiC approval timer. */
  public void tick() {
    long t = now();
    if (record.offline || !joined) return;
    seen.put(me.tag(), t);
    if (t - lastAlive >= ALIVE_MS) { lastAlive = t; send.accept(msg(Kind.ALIVE)); }
    if (decider()) for (Map.Entry<String, Pending> e : new ArrayList<>(pending.entrySet())) if (t - e.getValue().since >= CIC_APPROVE_MS) handOver(e.getKey(), e.getValue());
    if (!record.host.isEmpty() && !isHost() && awayFor(record.host) >= HOST_GONE_MS) {
      // the host is gone: the role passes to the first connected CiC in the seat list (the same on every computer)
      String next = null;
      for (SeatRecord.Row r : record.rows) if (!r.robot && present(r.tag)) { boolean cic = false; for (String k : r.holds) if (isCicKey(k)) cic = true; if (cic) { next = r.tag; break; } }
      if (me.tag().equals(next)) {
        SeatRecord r = record.withHost(me.tag());
        grant(r, new TableEvent(TableEvent.Kind.HOST, r.version, myName));
      }
    }
  }
  /** A turn ended: the seat changes asked for during it are granted now, in order. */
  public void turnEnded() {
    if (!decider()) return;
    List<TableMsg> q = new ArrayList<>(queued); queued.clear();
    for (TableMsg m : q) handle(m, true);
  }
  /** Seat changes waiting for the end of the turn (host). */
  public int queuedCount() { return queued.size(); }

  // ---------------------------------------------------------------- helpers

  private TableGame.Army army(String id) { for (TableGame.Army a : game.armies()) if (a.id.equals(id)) return a; return null; }
  private boolean valid(String k) { TableGame.Army a = army(TableGame.armyOf(k)); return a != null && a.command(TableGame.commandOf(k)) != null; }
  private boolean isCicKey(String k) { TableGame.Army a = army(TableGame.armyOf(k)); return a != null && a.cic().id.equals(TableGame.commandOf(k)); }
  private SeatRecord.Row owner(String k) { for (SeatRecord.Row r : record.rows) if (r.holds.contains(k)) return r; return null; }
  public SeatRecord.Row cicRow(String army) { TableGame.Army a = army(army); return a == null ? null : record.holder(army, a.cic().id); }
  private String armyName(String id) { TableGame.Army a = army(id); return a == null ? id : a.name; }
  private String nameOf(String tag) { SeatRecord.Row r = record.row(tag); return r == null ? tag : r.name; }
  /** A command's seat name, e.g. "Macedonian Left". */
  public String label(String k) { TableGame.Army a = army(TableGame.armyOf(k)); TableGame.Command c = a == null ? null : a.command(TableGame.commandOf(k)); return c == null ? k : c.name; }
  private String labels(Collection<String> keys) { List<String> l = new ArrayList<>(); for (String k : keys) l.add(label(k)); return String.join(" & ", l); }
}
