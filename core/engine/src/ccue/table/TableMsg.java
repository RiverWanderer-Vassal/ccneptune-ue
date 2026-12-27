package ccue.table;

import java.util.*;

/**
 * One message at the table (spec "One owner per command"): a request to the host, or the host's answer to everyone.
 * Nothing changes on any computer until the host's {@link Kind#GRANT} arrives; a grant carries the whole next
 * {@link SeatRecord}, so a stale one (a lower version) is ignored. {@code from} is the sender's public tag ("" before
 * it is proven); {@code conn} is the sender's random connection id for this run of the module (never a VASSAL id).
 *
 * <p>{@link #encode()} is one line with no tabs, newlines or ESC; the VASSAL side wraps it in its own command.
 */
public final class TableMsg {
  public enum Kind {
    // a player to the host
    HELLO,        // name, module version, public key: I'm here (answered with a CHALLENGE)
    PROOF,        // challenge, signature: the tag is mine
    ALIVE,        // every 20 s while connected (not logged)
    READY,        // "1" or "0"
    ASK,          // key or "": I'd like this command (before the start: the host confirms by seating)
    TAKE,         // keys: an empty seat of my own army, during play (granted at the end of the turn)
    GIVE_UP,      // keys: one, several or all of mine (before the start at once; during play at the end of the turn)
    HAND_CIC,     // army, tag: the CiC hands the command cards to a player of his army (approved by the other CiC)
    TAKE_CIC,     // army: the CiC has been away 3 minutes; I'll take the cards (approved by the other CiC)
    APPROVE_CIC,  // army, "1" or "0": the opposing CiC (or the host) answers
    // the host only
    SEAT,         // tag, keys...: the host seats a player on exactly these commands ("" keys: an observer)
    LAYOUT,       // per side (1-4), "1" if the host plays too: a quick layout
    ROBOT,        // army, "1" or "0": VarRobot plays this whole army (phase 1)
    START,        // the game starts
    HAND_HOST,    // tag: the host role passes to this player
    // the host to everyone
    GRANT,        // the encoded next SeatRecord
    CHALLENGE,    // conn, nonce: prove your tag by signing this
    REFUSED,      // tag or conn, reason key, args...: the host said no (shown to that player only)
    CIC_PENDING,  // army, tag, ms left: a CiC change waits for the opposing CiC
    CIC_CLEARED   // army: no CiC change waiting
  }

  public final Kind kind; public final String from, conn; public final List<String> args;
  public TableMsg(Kind kind, String from, String conn, List<String> args) {
    this.kind = kind; this.from = from == null ? "" : from; this.conn = conn == null ? "" : conn;
    this.args = Collections.unmodifiableList(new ArrayList<>(args));
  }
  public TableMsg(Kind kind, String from, String conn, String... args) { this(kind, from, conn, Arrays.asList(args)); }
  public String arg(int i) { return i < args.size() ? args.get(i) : ""; }

  public String encode() {
    StringBuilder b = new StringBuilder("M1|").append(kind).append('|').append(SeatRecord.enc(from)).append('|').append(SeatRecord.enc(conn));
    for (String a : args) b.append('|').append(SeatRecord.enc(a));
    return b.toString();
  }
  public static TableMsg decode(String s) {
    String[] p = s.split("\\|", -1);
    if (p.length < 4 || !p[0].equals("M1")) throw new IllegalArgumentException("not a table message: " + s);
    List<String> a = new ArrayList<>(); for (int i = 4; i < p.length; i++) a.add(SeatRecord.dec(p[i]));
    return new TableMsg(Kind.valueOf(p[1]), SeatRecord.dec(p[2]), SeatRecord.dec(p[3]), a);
  }
  @Override public String toString() { return kind + " from " + from + " " + args; }
}
