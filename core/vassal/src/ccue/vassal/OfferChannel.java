package ccue.vassal;

/** A place a battle can be offered to an opponent, or joined from (core standard "Offer and Join"; CCN UE, Mark,
 *  28 Dec 2026: "Build Offer and Join … for v4 generally"; one shape agreed with the Yukibot thread, so that an offer can
 *  go out on every channel at once and the first opponent to arrive takes it). S is the game's scenario type. Rooms on
 *  the Vassal server, v4 rooms and a results site are each a channel. {@link OfferScreen} calls {@link #offer} on every
 *  ticked channel whose {@link #canPlay} is true, and on the first {@link Listener#seated} it calls {@link #lost} on all
 *  the others and {@link #chosen} on the one that won. */
public interface OfferChannel<S> {
  /** What a player shares, or picks from a list, to reach an offer: the channel and its text (a room name, a code). */
  final class Invitation {
    public final OfferChannel<?> channel; public final String text;
    public Invitation(OfferChannel<?> channel, String text) { this.channel = channel; this.text = text; }
    @Override public String toString() { return channel.name() + ": " + text; }
  }

  /** What a channel tells the Offer screen, from any thread (the screen moves to the event thread itself). */
  interface Listener {
    /** The offer is up: the invitation can be shared. */
    void opened(Invitation inv);
    /** An opponent arrived and takes the other side (the battle itself may wait for both players' draw). */
    void seated(String opponentName);
    /** The battle has begun on this board. */
    void begun();
    /** The offer or the join failed, or the channel was left; the reason in the player's words, null when withdrawn. */
    void failed(String reason);
  }

  /** A stable id, for remembering the player's tick (letters only). */
  String id();
  /** The channel's name, as the Offer screen lists it. */
  String name();
  /** Can this channel play the battle, with the player at this side (BOTTOM side = 0, TOP = 1)? */
  boolean canPlay(S sc, int side);
  /** Puts the battle up for an opponent, the player at the side given. */
  void offer(S sc, int side, Listener l);
  /** Joins an offer made on this channel, at the side given (as the channel numbers them: v4 rooms, 0 French, 1 Allies). */
  void join(Invitation inv, int side, Listener l);
  /** Takes the offer down (or leaves the channel's room, where it cannot be closed). */
  void withdraw();
  /** This channel's opponent arrived first and keeps the battle (called after every other channel is withdrawn): a
   *  channel that held anything back until then (v4 rooms: the battle on this board) goes on now. */
  default void chosen() { }
  /** Another channel's opponent arrived first: this offer is taken down, and nothing of the battle that follows may
   *  reach this channel (UE players: off Vassal's server, not back in its Main Room). Plain withdraw() by default. */
  default void lost() { withdraw(); }
}
