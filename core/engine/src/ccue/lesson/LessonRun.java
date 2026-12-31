package ccue.lesson;

import ccue.engine.LessonDice;
import java.util.*;

/**
 * A lesson being played: the step machine every game's tutorial shares (from CCN UE's {@code LessonGame}, the furthest
 * along, with CCA's and CCSB's "x+" lines; Mark, 31 Dec 2026: "apply what we've learnt from implementing lessons so far
 * for CCN. generic stuff should be core"). The game supplies its battlefield, its actions and its goals through the
 * hooks below; everything about steps, practice, tries, Back and Next is here, so each lesson behaves the same in every
 * game. What it carries from CCN's testers:
 * <ul>
 * <li>The battlefield is rebuilt from the lesson and the actions so far (Restart, Try again, Back); with the lesson's
 *     seed the steps' dice come out the same every time, and each Try it yourself rolls fresh dice when it is begun
 *     ({@link LessonDice}), from the very first roll when it starts at the beginning (vassal-module-issues #163).</li>
 * <li>A step accepts only its own actions; a practice step ({@code free:}) any action of its kinds, as often as the
 *     player likes (Mark, 19 Dec 2026).</li>
 * <li>Doing what the next step asks before pressing Next moves the lesson on instead of being refused (#151, #152,
 *     #178, #199); what the player did in the module a step early counts when the next step asks for it.</li>
 * <li>Back, the Undo arrow and Ctrl/Cmd+Z take back one action, as in a game, never past a roll or a card drawn
 *     (Mark, 19 Dec 2026); the lesson's Back goes to the step before, and Next then goes forward again over the steps
 *     already done to where the player was (#192).</li>
 * <li>The try counts as done the moment its goal is met, and the player may finish that turn as in a game
 *     (#171, #175); a try that begins with the other side's attack goes on while the player answers it.</li>
 * <li>The other side is answered by a fixed, simple policy, never a computer player (Guest Module rules).</li>
 * </ul>
 * G is the game's state, A its action.
 */
public abstract class LessonRun<G, A> {
  public enum Result { REFUSED, ACCEPTED, STEP_DONE, TRY_SUCCESS, TRY_OVER }

  public final Lesson lesson;
  public G game;
  /** Every action applied after the lesson's set-up (the player's, the lesson's own and the other side's answers). */
  public final List<A> applied = new ArrayList<>();
  /** The step on show (steps.size(): the try), the line of it reached and how many times that line has been made. */
  public int step, line, made;
  /** The step's actions are all made: its "done" text and Next are showing. */
  public boolean stepDone;
  /** The try: under way, and where it began (applied.size()). */
  public boolean trying; protected int tryFrom; protected boolean tryFixed;
  /** The try's goal is met and the player may still finish the turn it was met in: nothing more counts. */
  protected boolean playOn;
  /** The text the step asks for, said when a refused action is tried ("next": press Next). */
  public String hint = "";
  /** Pieces by the hex they start on ("x,y" -> id; Leaders under "L x,y"), for "@x,y" and "@Lx,y". */
  protected final Map<String, Integer> startIds = new HashMap<>();
  /** Where each step began (applied.size()). */
  protected final List<Integer> stepFrom = new ArrayList<>();
  /** How a wait pattern's "key:..." parts become words (the UI resolves them through its strings). */
  public java.util.function.UnaryOperator<String> resolveWait = x -> x;
  /** The step's wait lines seen so far (by index), and every signal seen during the try. */
  public final Set<Integer> waitsSeen = new HashSet<>();
  public final List<String> trySeen = new ArrayList<>();
  /** Exercises: how many times the try was begun, and how many hints were shown. */
  public int tries, hintsShown;
  /** The try's turns still to come, this one included. */
  public int turnsLeft = 1;
  /** The game's history size when the try began. */
  protected int tryStart;
  /** The dice, and the seed of the try begun last. */
  protected LessonDice dice; protected long trySeed;
  /** Where each try's seed comes from; tests may set it to repeat a try. */
  public static Random TRY_SEEDS = new Random();

  // ---------------------------------------------------------------- the game's hooks

  /** The battlefield as the lesson sets it, rolling these dice (the lesson's options, hands and game lines). Only
   *  called for a lesson with a battlefield. */
  protected abstract G fresh(LessonDice dice);
  /** Every piece on the battlefield by the hex it starts on: "x,y" for a unit, "L x,y" for a Leader. */
  protected abstract void startIds(G g, Map<String, Integer> into);
  protected abstract A decode(String action);
  /** An action's text without anything the module adds for show (its "core"), as the patterns match it. */
  protected abstract String core(A a);
  /** Apply the action; the engine refuses an illegal one with an exception. */
  protected abstract void play(G g, A a);
  protected abstract int historySize(G g);
  /** The last action showed something that cannot be taken back (a roll, a card drawn). */
  protected boolean lastRevealed(G g) { return false; }
  /** A decision waits for the player's side. */
  protected abstract boolean playerAsked(G g);
  /** A decision waits for another side (none: the game is over or nobody is asked). */
  protected abstract boolean othersAsked(G g);
  protected abstract boolean over(G g);
  /** The side whose turn it is (compared with itself only). */
  protected abstract Object active(G g);
  protected abstract boolean playerActive(G g);
  /** The other side's answer by the fixed policy: pass, decline, the first choice. */
  protected abstract A answer(G g);
  /** A decision of the player's side the lesson answers itself (null: none): an empty reaction window passed, a fellow
   *  commander's decision in team play. */
  protected A playerAuto(G g) { return null; }
  /** The other side's decision is a card, order, move or combat decision: left for the lesson's own next action. */
  protected abstract boolean leftForLesson(G g);
  /** The lesson's next own action ("auto") answers the decision on show (a reply such as First Strike): left for it. */
  protected abstract boolean answersDecision(String pattern);
  /** The other side's decision begins its turn (its card to play): the try's turn is over, unless it lasts more turns. */
  protected abstract boolean otherTurnStarts(G g);
  /** In the try's turn the player has nothing left that could count (combat with no target left): Try again. */
  protected boolean tryStuck(G g) { return false; }
  /** A lesson's own "Done" for a phase the game has already left: skipped. */
  protected boolean phaseOver(G g, A a) { return false; }
  /** The player may make this action now at all (team play: another commander's decision is not his). */
  protected boolean mayAct(A a) { return true; }
  /** A goal or check of the game's own, as split words; throw IllegalArgumentException for one it does not know. */
  protected abstract boolean holdsGame(String cond, String[] w);
  /** The player's possible actions now (the tests play each step through with the first that fits; "x+" lines too). */
  public abstract List<A> candidates();

  // ---------------------------------------------------------------- set-up

  protected LessonRun(Lesson l) { lesson = l; }
  /** Builds the battlefield and enters the first step (or an exercise's try): the game's constructor calls it last. */
  protected final void begin() {
    game = build();
    if (game != null) startIds(game, startIds);
    playPre();
    stepFrom.add(0);
    if (inTry()) startTry(); else enterStep();
  }
  G build() {
    if (lesson.inModule()) { dice = new LessonDice(lesson.seed); return null; }
    dice = new LessonDice(lesson.seed);
    if (tryFromStart()) dice.switchTo(trySeed);
    return fresh(dice);
  }
  void playPre() { if (game != null) for (String a : lesson.pre) { A x = decode(resolve(a)); if (!phaseOver(game, x)) play(game, x); } }
  /** Rebuild the game with the first n applied actions (Restart, Try again, Back). */
  public void rebuild(int n) {
    List<A> keep = new ArrayList<>(applied.subList(0, Math.min(n, applied.size())));
    applied.clear(); game = build();
    if (game == null) return;
    playPre();
    for (A a : keep) {
      if (inTry() && !tryFromStart() && applied.size() == tryFrom) dice.switchTo(trySeed);
      play(game, decode(core(a))); applied.add(a);
    }
    if (inTry() && !tryFromStart() && applied.size() <= tryFrom) dice.switchTo(trySeed);
  }
  boolean tryFromStart() { return inTry() && tryFixed && lesson.tryIt != null && "start".equals(lesson.tryIt.from); }
  /** "@x,y" (the unit that starts on x,y) and "@Lx,y" (the Leader) as piece numbers, also after a prefix ("TAC:CARD:@x,y"). */
  public String resolve(String pattern) {
    StringBuilder b = new StringBuilder();
    for (String f : pattern.split("\\|", -1)) {
      if (b.length() > 0) b.append('|');
      int k = f.indexOf(":@"); if (k > 0) { b.append(f, 0, k + 1); f = f.substring(k + 1); }
      if (f.startsWith("@L")) { Integer id = startIds.get("L " + f.substring(2)); b.append(id == null ? f : String.valueOf(id)); }
      else if (f.startsWith("@")) { Integer id = startIds.get(f.substring(1)); b.append(id == null ? f : String.valueOf(id)); }
      else b.append(f);
    }
    return b.toString();
  }
  /** The piece that started on "@x,y" / "@Lx,y", by number (null if none). */
  public Integer startId(String at) { return startIds.get(at.startsWith("@L") ? "L " + at.substring(2) : at.substring(1)); }

  // ---------------------------------------------------------------- Back for one action

  /** The player's actions in this step (or try) that can be taken back, oldest first: where the lesson stood before each
   *  (applied.size(), the game's history, the line, how often it was made, the try's turns left). */
  protected final Deque<int[]> taken = new ArrayDeque<>();
  void remember() { fwd = null; taken.addLast(new int[] { applied.size(), historySize(game), line, made, turnsLeft }); }
  public boolean canUndo() { return game != null && !taken.isEmpty() && !lastRevealed(game) && (!inTry() || trying); }
  /** The shortest history Back and Reset may go to. */
  public int undoFloor() { return game == null ? 0 : canUndo() ? taken.peekFirst()[1] : historySize(game); }
  /** Take back the player's last action (and the answers it brought). False when there is none to take back. */
  public boolean undo() {
    if (!canUndo()) return false;
    int[] t = taken.removeLast();
    rebuild(t[0]); line = t[2]; made = t[3]; turnsLeft = t[4];
    if (!inTry()) settle();
    return true;
  }
  /** The step's actions are made, its waits seen and, for a practice step, its condition holds. */
  protected void settle() {
    Lesson.Step st = current(); if (st == null) return;
    stepDone = line >= st.lines.size() && waitsMet() && (!st.isFree() || holds(st.until));
  }

  // ---------------------------------------------------------------- steps

  public boolean inTry() { return step >= lesson.steps.size(); }
  public Lesson.Step current() { return inTry() ? null : lesson.steps.get(step); }
  /** The seat the player holds now (the step's, the try's, or the lesson's). */
  public String seat() {
    String s = inTry() ? (lesson.tryIt == null ? null : lesson.tryIt.seat) : current().seat;
    return s != null ? s : lesson.seat;
  }
  protected void enterStep() {
    stepDone = false; line = 0; made = 0; waitsSeen.clear(); taken.clear();
    List<String> before = new ArrayList<>(early); early.clear();
    advanceAutos();
    Lesson.Step st = current();
    if (st != null && !st.waits.isEmpty()) for (String sig : before) for (int i = 0; i < st.waits.size(); i++) {
      if (waitsSeen.contains(i)) continue;
      boolean hit = false; for (String p : st.waits.get(i)) if (Lesson.signalMatches(sig, resolveWait.apply(p))) { hit = true; break; }
      if (hit) { waitsSeen.add(i); break; }
    }
    settle();
  }
  /** Signals the module gave during this step that it did not wait for (distinct, the latest 50): the next step counts them. */
  final LinkedHashSet<String> early = new LinkedHashSet<>();
  void early(String sig) { early.remove(sig); early.add(sig); if (early.size() > 50) early.remove(early.iterator().next()); }
  boolean waitsMet() { Lesson.Step st = current(); return st == null || waitsSeen.size() >= st.waits.size(); }
  /** A signal from the module (a button pressed, a window opened...): a wait line it fits is seen. In the try it is kept
   *  for "seen" goals. REFUSED when it means nothing here. */
  public Result signal(String sig) {
    if (inTry()) {
      if (!trying) return Result.REFUSED;
      trySeen.add(sig);
      if (goalMet()) { trying = false; playOn = true; return Result.TRY_SUCCESS; }
      return Result.ACCEPTED;
    }
    if (readLeadsOn(null, sig)) next();
    Lesson.Step st = current(); if (st == null) return Result.REFUSED;
    if (stepDone) { early(sig); return Result.REFUSED; }
    boolean hit = false;
    for (int i = 0; i < st.waits.size() && !hit; i++) {
      if (waitsSeen.contains(i)) continue;
      for (String p : st.waits.get(i)) if (Lesson.signalMatches(sig, resolveWait.apply(p))) { waitsSeen.add(i); hit = true; break; }
    }
    if (!hit) { early(sig); return Result.REFUSED; }
    settle();
    return stepDone ? Result.STEP_DONE : Result.ACCEPTED;
  }
  /** The try's next hint (null when there are no more). */
  public String nextHint() {
    Lesson.Try t = lesson.tryIt; if (t == null || hintsShown >= t.hints.size()) return null;
    return t.hints.get(hintsShown++);
  }
  protected void advanceAutos() {
    Lesson.Step st = current(); if (st == null) return;
    if (game == null) { settle(); return; }
    answerOthers(autoNext(st));
    while (line < st.lines.size() && (st.lines.get(line).auto || (st.lines.get(line).count < 0 && !asked(st.lines.get(line))))) {
      Lesson.Line ln = st.lines.get(line);
      if (ln.auto) for (int i = 0; i < Math.max(1, ln.count); i++) { A a = decode(resolve(ln.alternatives.get(0))); if (!phaseOver(game, a)) apply(a); }
      line++; made = 0;
      answerOthers(autoNext(st));
    }
    settle();
  }
  /** The game asks the player now for an action this line allows (an "x+" line goes on while it does). */
  boolean asked(Lesson.Line ln) {
    if (!playerAsked(game)) return false;
    for (A a : candidates()) if (fits(core(a), ln.alternatives)) return true;
    return false;
  }
  boolean fits(String core, List<String> patterns) { for (String p : patterns) if (Lesson.matches(core, resolve(p))) return true; return false; }
  boolean fitsFree(String core, Lesson.Step st, boolean anyWhen) {
    for (Lesson.Free f : st.free) if (fits(core, f.alternatives) && (anyWhen || f.when.isEmpty() || holds(f.when))) return true;
    return false;
  }
  /** An action applied; one the engine refuses leaves the lesson as it was (rebuilt), and the refusal is passed on. */
  protected void apply(A a) {
    try { play(game, a); }
    catch (RuntimeException e) { rebuild(applied.size()); throw e instanceof IllegalArgumentException ? (IllegalArgumentException) e : new IllegalArgumentException(e.toString(), e); }
    applied.add(a);
  }
  boolean playingOn() { return playOn && game != null && !tryOver(); }

  /** The player's action: checked against the step (refused with what the step asks as the hint), or free in the try. */
  public Result act(A a) {
    if (game == null || !playerAsked(game)) { hint = ""; return Result.REFUSED; }
    if (!mayAct(a)) { hint = ""; return Result.REFUSED; }
    if (inTry()) {
      if (!trying && playingOn()) { apply(a); answerOthers(); if (!playingOn()) playOn = false; return Result.ACCEPTED; }
      if (!trying) { hint = ""; return Result.REFUSED; }
      remember();
      try { apply(a); } catch (RuntimeException e) { taken.removeLast(); throw e; }
      answerOthers();
      if (goalMet()) { trying = false; playOn = true; return Result.TRY_SUCCESS; }
      if (tryOver()) { trying = false; return Result.TRY_OVER; }
      return Result.ACCEPTED;
    }
    if (readLeadsOn(a, null)) next();
    Lesson.Step st = current();
    String core = core(a);
    String ask = st.todo.isEmpty() ? st.say : st.todo;
    if (st.isFree() && line >= st.lines.size()) {
      if (!fitsFree(core, st, false)) { hint = stepDone ? "next" : ask; return Result.REFUSED; }
      remember();
      try { apply(a); } catch (RuntimeException e) { taken.removeLast(); throw e; }
      answerOthers(true);
      settle();
      return stepDone ? Result.STEP_DONE : Result.ACCEPTED;
    }
    if (stepDone && !st.isRead() && step + 1 < lesson.steps.size() && !lesson.steps.get(step + 1).lines.isEmpty()) {
      Lesson.Step nx = lesson.steps.get(step + 1); hint = nx.todo.isEmpty() ? nx.say : nx.todo; return Result.REFUSED;
    }
    if (stepDone || st.isRead()) { hint = "next"; return Result.REFUSED; }
    if (line >= st.lines.size()) { hint = ask; return Result.REFUSED; }
    Lesson.Line ln = st.lines.get(line);
    if (!fits(core, ln.alternatives)) { hint = ask; return Result.REFUSED; }
    remember();
    try { apply(a); } catch (RuntimeException e) { taken.removeLast(); throw e; }
    if (ln.count < 0 && !asked(ln)) answerOthers(true);   // an "x+" line goes on past the other side's replies in between
    if (ln.count < 0 ? !asked(ln) : ++made >= ln.count) { line++; made = 0; }
    advanceAutos();
    return stepDone ? Result.STEP_DONE : Result.ACCEPTED;
  }
  /** The step is to read (or done) and the next step's first action (or signal) is this one: on to it. */
  public boolean readLeadsOn(A a, String sig) {
    if (inTry() || game == null) return false;
    Lesson.Step st = current();
    if (st == null || !(st.isRead() || stepDone) || step + 1 >= lesson.steps.size()) return false;
    Lesson.Step nx = lesson.steps.get(step + 1);
    if (a != null) {
      String core = core(a);
      if (st.isFree() && !st.isRead() && fitsFree(core, st, false)) return false;
      if (!nx.lines.isEmpty()) return !nx.lines.get(0).auto && fits(core, nx.lines.get(0).alternatives);
      return fitsFree(core, nx, false);
    }
    if (sig != null && nx.lines.isEmpty()) for (List<String> w : nx.waits) for (String p : w) if (Lesson.signalMatches(sig, resolveWait.apply(p))) return true;
    return false;
  }
  /** Whether {@link #act} would take this action now, without taking it. */
  public boolean wouldAccept(A a) { return wouldAccept(a, false); }
  /** anyWhen: a practice step's kind counts whatever its "when" (an action the step takes once the player has done more). */
  public boolean wouldAccept(A a, boolean anyWhen) {
    if (game == null || !playerAsked(game) || !mayAct(a)) return false;
    if (inTry()) return trying || playingOn();
    if (readLeadsOn(a, null)) return true;
    Lesson.Step st = current(); if (st == null) return false;
    String core = core(a);
    if (st.isFree() && line >= st.lines.size()) return fitsFree(core, st, anyWhen);
    if (stepDone || st.isRead() || line >= st.lines.size()) return false;
    return fits(core, st.lines.get(line).alternatives);
  }
  /** Next: on to the next step (or the try); after Back, forward to where the lesson was. */
  public void next() {
    if (inTry()) return;
    if (canForward()) { forward(); return; }
    if (game != null && step + 1 >= lesson.steps.size() && current().isFree()) answerOthers(false);
    step++; stepFrom.add(applied.size());
    if (inTry()) startTry(); else enterStep();
  }
  /** A read-only step, or one whose actions are made: Next is offered. */
  public boolean canNext() { Lesson.Step st = current(); return st != null && (st.isRead() || stepDone || canForward()); }

  /** The lesson as it stood before Back, and the step it was on: Next goes forward to it (#192). */
  List<A> fwd; List<Integer> fwdFrom; int fwdStep, fwdLine, fwdMade; Set<Integer> fwdWaits = new HashSet<>();
  public boolean canForward() { return fwd != null && game != null && !inTry() && step < fwdStep; }
  void forward() {
    int to = step + 1;
    List<A> all = fwd; List<Integer> from = fwdFrom; int last = fwdStep;
    step = to; while (stepFrom.size() > step) stepFrom.remove(stepFrom.size() - 1); stepFrom.add(from.get(to));
    early.clear();
    if (to < last || inTry()) {
      applied.clear(); applied.addAll(all.subList(0, from.get(to)));
      rebuild(applied.size());
      if (inTry()) { fwd = null; startTry(); return; }
      Set<Integer> waits = fwdWaits; int ln = fwdLine, md = fwdMade;
      enterStep();
      fwd = all; fwdFrom = from; fwdStep = last; fwdWaits = waits; fwdLine = ln; fwdMade = md;
      return;
    }
    applied.clear(); applied.addAll(all);
    rebuild(applied.size());
    stepDone = false; taken.clear(); waitsSeen.clear(); waitsSeen.addAll(fwdWaits); line = fwdLine; made = fwdMade;
    fwd = null;
    settle();
  }
  /** Start (or start again) the try: from the start, the set-up, or where the steps left the battlefield. */
  public void startTry() {
    Lesson.Try t = lesson.tryIt;
    if (t == null) { trying = false; playOn = false; return; }
    if (!tryFixed) { tryFrom = "start".equals(t.from) || "pre".equals(t.from) ? 0 : applied.size(); tryFixed = true; }
    trySeed = TRY_SEEDS.nextLong();
    tries++; trySeen.clear(); turnsLeft = t.turns; taken.clear();
    rebuild(tryFrom);
    if (game != null) { answerOthers(); tryStart = historySize(game); tryActive = active(game); }
    tryOwnTurn = false;
    trying = !"none".equals(t.goal); playOn = false;
  }
  /** Back (Mark, 19 Dec 2026: "lesson steps should have a back button surely? Including the final step."). */
  public boolean canBack() { return step > 0 && !lesson.steps.isEmpty(); }
  public void back() {
    if (!canBack()) return;
    if (game != null && (fwd == null || step >= fwdStep)) { fwd = new ArrayList<>(applied); fwdFrom = new ArrayList<>(stepFrom); fwdStep = Math.min(step, lesson.steps.size()); fwdWaits = new HashSet<>(waitsSeen); fwdLine = line; fwdMade = made; }
    step = Math.min(step, lesson.steps.size()) - 1;
    while (stepFrom.size() > step + 1) stepFrom.remove(stepFrom.size() - 1);
    trying = false; playOn = false; tryFixed = false; early.clear();
    rebuild(stepFrom.get(step)); enterStep();
    if (game == null) stepDone = true;
  }
  public void restartStep() { fwd = null; early.clear(); if (inTry()) { startTry(); return; } int from = stepFrom.get(step); rebuild(from); enterStep(); }
  public void restartLesson() { fwd = null; early.clear(); applied.clear(); step = 0; stepFrom.clear(); stepFrom.add(0); tryFrom = 0; tryFixed = false; trying = false; playOn = false; rebuild(0); if (inTry()) startTry(); else enterStep(); }

  // ---------------------------------------------------------------- the other side

  protected void answerOthers() { answerOthers(false); }
  /** The next line to come is the lesson's own action (this step's next line, or the next step's first). */
  boolean autoNext(Lesson.Step st) {
    if (line < st.lines.size()) return st.lines.get(line).auto;
    if (step + 1 < lesson.steps.size()) { Lesson.Step nx = lesson.steps.get(step + 1); return !nx.lines.isEmpty() && nx.lines.get(0).auto; }
    return false;
  }
  boolean ownAnswerNext() {
    Lesson.Step st = current(); if (st == null) return false;
    Lesson.Line ln = line < st.lines.size() ? st.lines.get(line) : null;
    if (ln == null && step + 1 < lesson.steps.size() && !lesson.steps.get(step + 1).lines.isEmpty()) ln = lesson.steps.get(step + 1).lines.get(0);
    return ln != null && ln.auto && answersDecision(ln.alternatives.get(0));
  }
  /** keepPhase: stop at the other side's card, order, move or combat decision (a lesson action follows). */
  protected void answerOthers(boolean keepPhase) {
    for (int guard = 0; guard < 200 && game != null; guard++) {
      if (over(game)) return;
      if (playerAsked(game)) { A x = playerAuto(game); if (x == null) return; apply(x); continue; }
      if (!othersAsked(game)) return;
      if (keepPhase && leftForLesson(game)) return;
      if (keepPhase && ownAnswerNext()) return;
      if (inTry() && otherTurnStarts(game)) { if (turnsLeft <= 1) return; turnsLeft--; }
      apply(answer(game));
    }
  }

  // ---------------------------------------------------------------- goals

  /** The side whose turn it was as the try began, and whether the player's own turn has come since. */
  protected Object tryActive; protected boolean tryOwnTurn;
  /** The try is over: its turn has passed to the other side, or the game ended without the goal. */
  protected boolean tryOver() {
    if (game == null) return false;
    if (playerActive(game)) tryOwnTurn = true;
    boolean otherTurnOver = tryOwnTurn ? lesson.tryIt.turns <= 1 : !Objects.equals(active(game), tryActive);
    if (over(game) || !playerAsked(game) || !playerActive(game) && otherTurnOver) return true;
    return turnsLeft <= 1 && tryStuck(game);
  }
  public boolean goalMet() { return lesson.tryIt != null && holds(lesson.tryIt.goal); }
  /** A goal or check: parts joined with " and ", each with alternatives joined with " or "; "not C"; "none";
   *  "seen SIGNAL" (the module gave it during the try); "did PATTERN" (an action since the try, or step, began fits);
   *  anything else is the game's ({@link #holdsGame}). */
  public boolean holds(String cond) {
    for (String c : cond.split("\\s+and\\s+")) {
      boolean any = false; for (String o : c.split("\\s+or\\s+")) if (holds1(o.trim())) { any = true; break; }
      if (!any) return false;
    }
    return true;
  }
  protected boolean holds1(String c) {
    if (c.startsWith("not ")) return !holds1(c.substring(4).trim());
    String[] w = c.split("\\s+");
    switch (w[0]) {
      case "none": return true;
      case "did": {
        int from = trying ? tryFrom : stepFrom.isEmpty() ? 0 : stepFrom.get(Math.min(step, stepFrom.size() - 1));
        String p = resolve(w[1]);
        for (int i = Math.max(0, from); i < applied.size(); i++) if (Lesson.matches(core(applied.get(i)), p)) return true;
        return false;
      }
      case "seen": { String p = resolveWait.apply(c.substring(4).trim()); for (String s : trySeen) if (Lesson.signalMatches(s, p)) return true; return false; }
      default: if (game == null) return false;
    }
    return holdsGame(c, w);
  }
}
