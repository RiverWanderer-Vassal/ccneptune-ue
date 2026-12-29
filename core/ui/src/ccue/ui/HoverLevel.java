// SPDX-License-Identifier: LGPL-2.1-only
package ccue.ui;

/**
 * The hover pop-up over pieces, one choice of three (core standard "Hover: Full, Summary or None, and objective
 * hovers", from CCN UE; for every module from the 29 Dec 2026 review): Full (the whole hover card), Summary (army,
 * unit type and strength only; CCN playtest 3 Nov 2026) or None. Games that keep it as two ticks (CCN: TOOLTIPS and
 * HOVER_MINIMAL) map them with {@link #of} and back with {@link #full()}/{@link #summary()}; the classic key cycles
 * Full, Summary, None ({@link #next}). Objective markers have a hover option of their own, on by default.
 */
public enum HoverLevel {
  FULL, SUMMARY, NONE;
  /** From the two ticks: Summary wins when both are on. */
  public static HoverLevel of(boolean fullTick, boolean summaryTick) { return summaryTick ? SUMMARY : fullTick ? FULL : NONE; }
  /** The "full" tick for this level. */
  public boolean full() { return this == FULL; }
  /** The "summary" tick for this level. */
  public boolean summary() { return this == SUMMARY; }
  /** Any hover over pieces at all. */
  public boolean shown() { return this != NONE; }
  /** The classic key's next level: Full, Summary, None, Full. */
  public HoverLevel next() { return values()[(ordinal() + 1) % 3]; }
  /** The preference's index (0 Full, 1 Summary, 2 None), as CCN's ccnue.HOVER_PIECES stores it. */
  public static HoverLevel at(int i) { return i == 1 ? SUMMARY : i == 2 ? NONE : FULL; }
}
