// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Neptune game code, not LGPL.
package ccnepue.ui;
import ccue.engine.Msg;

import ccnepue.engine.*;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.*;
import javax.sound.sampled.*;

/**
 * Sound effects from the Neptune v5 module (card flip, dice, shuffle, oars), played as they are: the v5 sounds are MP3,
 * played through the jlayer decoder that VASSAL ships (no conversion; Mark, 12 Nov 2026). Driven by the new
 * log entries since the last screen refresh, so loading or rebuilding a game is silent.
 */
public final class Sounds {
  private Sounds() {}
  private static final Map<String, byte[]> DATA = new HashMap<>();
  private static int heard = -1;
  private static Game heardGame;

  /** Called on every refresh: plays the sounds for log entries added since last time (at most one of each per batch). */
  public static void update(Game g) {
    List<Msg> log = g.logMsgs();
    if (g != heardGame && heardGame != null && heard >= 0 && log.size() >= heard && log.size() - heard <= 30) heardGame = g;   // same game rebuilt by an action
    if (g != heardGame || heard < 0 || log.size() < heard || log.size() - heard > 30) { heardGame = g; heard = log.size(); return; }
    if (!ViewOptions.on(ViewOptions.Opt.SOUND)) { heard = log.size(); return; }
    Set<String> done = new HashSet<>();
    int delay = 0;
    for (int i = heard; i < log.size(); i++) {
      String k = log.get(i).key;
      if (k.equals("log.plays") || k.equals("log.draws")) delay = once(done, "flip.mp3", delay, 0);
      else if (k.equals("log.deckExhausted") || k.equals("log.spartacusReshuffle")) delay = once(done, "shuffle.mp3", delay, 0);
      else if (k.equals("log.moves") || k.equals("log.retreats") || k.equals("log.evadeStep") || k.equals("log.momentum") || k.equals("log.cavExtra") || k.equals("log.leaderEvades"))
        delay = once(done, "move_foot.mp3", delay, 0);
      else if (k.equals("log.roll") || k.equals("log.rollLeader") || k.equals("log.cardRoll") || k.equals("log.leaderCheck") || k.equals("log.marshCheck") || k.equals("log.rampageRoll") || k.equals("log.escape"))
        delay = once(done, "roll_dice.mp3", delay, 0);
    }
    heard = log.size();
  }
  private static int once(Set<String> done, String name, int delay, int gap) {
    if (!done.add(name)) return delay;
    int at = delay + gap; play(name, at); return at;
  }

  /** When the last sound already scheduled starts (ms clock): moves from a turn-based game's room wait for it (as CCA). */
  static volatile long pendingUntil;
  public static boolean pending() { return System.currentTimeMillis() < pendingUntil; }
  /** While a film is made (GameFilm): every sound is noted here on the film clock, {time, name, gain dB}, instead of played. */
  static volatile List<Object[]> film;
  /** No sound at all (a report made in a JVM of its own). */
  static volatile boolean muted;
  public static void play(String name, int delayMs) {
    if (muted) return;
    List<Object[]> f = film;
    if (f != null && ccue.show.Clock.filming()) { f.add(new Object[] { ccue.show.Clock.now() + Math.max(0, delayMs), name, -6f }); return; }
    pendingUntil = Math.max(pendingUntil, System.currentTimeMillis() + Math.max(0, delayMs) + 150);
    if (delayMs <= 0) { start(name); return; }
    javax.swing.Timer t = new javax.swing.Timer(delayMs, e -> start(name)); t.setRepeats(false); t.start();
  }
  private static void start(String name) {
    byte[] b = bytes(name); if (b == null) return;
    if (name.endsWith(".mp3")) {   // MP3: VASSAL's own decoder (javazoom jlayer, lib/jlayer-1.0.1.jar)
      new Thread(() -> {
        try { new javazoom.jl.player.Player(new ByteArrayInputStream(b)).play(); }
        catch (Exception | LinkageError ignored) { }   // no decoder (stand-alone) or no audio device: stay silent
      }, "ccnepue-sound").start();
      return;
    }
    new Thread(() -> {
      try (AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(b))) {
        Clip c = AudioSystem.getClip(); c.open(in);
        c.addLineListener(ev -> { if (ev.getType() == LineEvent.Type.STOP) c.close(); });
        c.start();
      } catch (Exception | LinkageError ignored) { }   // no audio device: stay silent
    }, "ccnepue-sound").start();
  }
  static synchronized byte[] bytes(String name) {
    return DATA.computeIfAbsent(name, n -> {
      try (InputStream in = Art.stream(n)) { return in == null ? null : in.readAllBytes(); } catch (Exception e) { return null; }
    });
  }
}
