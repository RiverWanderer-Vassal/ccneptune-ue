// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Side;

import ccnepue.engine.Action;
import ccnepue.engine.Decision;
import ccnepue.engine.Piece;
import ccnepue.engine.Seats;
import ccnepue.engine.Game;

/** What the view needs from its host (VASSAL, or the stand-alone window). */
public interface Controller {
  Game game();
  /** Before the panel draws the game: hidden hands' view of this computer's own cards brought up to date. */
  default void beforeRefresh() { }
  /** After each refresh (the game-over window, core GameOver). */
  default void afterRefresh() { }
  /** Player clocks (core PlayerClocks; standards "Player clocks"): a side's thinking time, or null (no clocks in this game). */
  default String clockText(ccue.engine.Side s) { return null; }
  default boolean clocksPaused() { return false; }
  default String clocksPausedBy() { return null; }
  /** Pause or resume both clocks (a click on a clock). */
  default void toggleClocks() { }
  /** Each second while a game shows, and after every refresh: the clocks follow the game. */
  default void afterClockTick() { }
  /** A log being stepped through (no card lands for its steps). */
  default boolean replayingLog() { return false; }
  /** Show the game-over window again (More… › Game over…). */
  default void showGameOver() { }
  /** The computer player's step bar (core BotStepBar: Pause, Next move, Auto, speed), or null with no computer player. */
  default ccue.ui.BotStepBar.Host botSteps() { return null; }
  /** May the local user act for this side? (Solo/hot-seat: both; observers: neither.) */
  boolean canAct(Side s);
  /** The side drawn at the bottom of the screen, whose hand is shown. */
  Side viewSide();
  /** Apply a local action and send it to the other players. Throws IllegalArgumentException if illegal. */
  void act(Action a);
  /** Ask to undo the last step (the host decides whether the opponent must agree). */
  void requestUndo();
  /** Back (core UndoRedo): can the last step be taken back here? */
  default boolean canUndo() { Game g = game(); return g != null && g.historySize() > 1 && !g.lastStepRevealed() && !g.touchMove(); }
  /** Why not (translated), or null / empty for nothing to say. */
  default String undoWhyNot() { return null; }
  /** A person on the other side is at this table online (hand corrections then ask them in a competitive game). */
  default boolean opponentPresent() { return false; }
  default boolean canRedo() { return false; }
  default int redoSteps() { return 0; }
  default void requestRedo() { }
  /** Propose an umpire override (the host gets the opponent's agreement when one is present). */
  void requestOverride(Action overrideAction);
  /** While an override of this kind ("MANUAL") waits for the other player's answer: that player's name; else null. */
  default String overrideAsked(String op) { return null; }
  /** Takes back a request still waiting for the other player's answer (their answer is then ignored). */
  default void withdrawOverride(String op) { }
  /** Display name of the player on a side, if known. */
  default String playerName(Side s) { return null; }
  /** Offer a change of side (VASSAL: player roster). */
  default void changeSide() { }
  /** Label for the local player's current side. */
  default String sideLabel() { return I18n.t("ui.browser.side.solo"); }
  /** The game was set out but not started (the scenario tour runs first): deal, set up and start it now. */
  default void startGame() { }
  /** Whether the scenario tour should be shown before this game starts (the tour setting). */
  default boolean tourWanted() { return true; }
  /** Tours are switched off for future games. */
  default boolean toursOff() { return false; }
  /** "Don't show these in future games" on a tour card: tours off (or back on) from the next game. */
  default void setToursOff(boolean off) { }
  /** True when the local player controls both sides. */
  default boolean isHotSeat() { return true; }
  /** Watching, not playing (the only case where the battlefield may be turned by hand). */
  default boolean isObserver() { return false; }
  /** The side of a player at the table by name (the pointer's colour and edge), or null. */
  default Side sideOfPlayer(String who) { return null; }
  /** Record video (FilmRecorder): this player's recorder for the game in hand, or null where films can't be made. */
  default FilmRecorder recorder() { return null; }
  /** Make the video of what has been recorded (GameFilm, in the background). */
  default void makeVideo() { }
  /** The map's photo button: the picture's file for this moment in the game's folder, or null before the first action. */
  default java.io.File photoFile() { return null; }
  /** Takes the photo of the battlefield now into the game's folder. */
  default void takePhoto() { }
  /** The map's report button once the game is over: Make a Game Report (a short report, the story, or a video). */
  default void gameReport() { }
  /** Another player is at this online table (Get the game from… can be used). */
  default boolean online() { return false; }
  /** More… › Get the game from…: this copy replaced by another player's. */
  default void getGame() { }
  /** More… › Join an open game…: the open games online. */
  default void joinGame() { }
  /** More… › Report an issue… (as Help's). */
  default void reportIssue() { }
  /** Videos can be made here (ffmpeg is installed). */
  default boolean canMakeVideo() { return false; }
  /** Save scenario (core standards): offered while a game is in hand; Game.beforeFirstCard says when it may be used. */
  default boolean canSaveScenario() { return false; }
  /** Save scenario: the battle as it stands, as one of the player's own scenarios. */
  default void saveScenario() { }
  /** Make a video of a whole game from a log or save the player picks. */
  default void videoFromLog() { }
  /** Open the dice service's record of a game in the browser. */
  default void openDiceAudit(String game) { }

  // ---------------------------------------------------------------- Epic team play (see Seats)
  /** The seats the local player holds on a side now ("OLCR": all; "" none). */
  default String seats(Side s) { return canAct(s) ? Seats.ALL : ""; }
  /** The local player's position at a side's table (O, F, L, C, R), or 0 if he has none there. */
  default char position(Side s) { return canAct(s) ? 'O' : 0; }
  /** May the local player answer this decision (through one of his seats)? */
  default boolean canActOn(Decision d) { return d != null && d.side != null && game() != null && Seats.meets(seats(d.side), Seats.forDecision(game(), d)); }
  /** May he end this step (Done ordering, end movement, end battles)? */
  default boolean canFinish(Decision d) { return d != null && d.side != null && game() != null && Seats.meets(seats(d.side), Seats.toFinish(game(), d)); }
  /** May he act on this piece for this decision? */
  default boolean canActPiece(Decision d, Piece p) { return p != null && canActOn(d) && Seats.pieceOk(game(), d, p, seats(d.side)); }
  /** More... > Seats: take an empty seat at one's army's table, or go back to one's own (VASSAL only). */
  default void seats() { }
  /** A game online at a Table (core table): More… offers the Table window. */
  default boolean onlineTable() { return false; }
  /** A line of sight thread shown to the other players (Cmd / Ctrl held, core LosThread): live only, never logged. */
  default void shareLos(ccnepue.engine.Board.Hex from, ccnepue.engine.Board.Hex to) { }
  /** May he see this side's hand (the Overall Commander's)? */
  default boolean canSeeHand(Side s) { return seats(s).indexOf('O') >= 0; }
  /** May this player change side s's pieces by hand now (the side plays in Manual, and this player holds it)? */
  default boolean canCorrect(Side s) { Game g = game(); return g != null && g.manual(s) && canAct(s) && canSeeHand(s) && !isObserver(); }
}
