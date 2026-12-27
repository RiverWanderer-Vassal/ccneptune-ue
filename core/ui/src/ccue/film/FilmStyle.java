package ccue.film;

/** A film's style (Mark, 2 Dec 2026: basics are core standards for every module, "options can cover any significant
 *  variations in style"). Each game starts from its own defaults ({@link #cca()}, {@link #ccn()}), so CCA's films keep
 *  their look; Make video or -D properties may change any of them. */
public final class FilmStyle {
  /** How the battlefield tour shows each rule: in a box beside what it lights, or in the bottom panel, rising. */
  public enum Tour { BOX, PANEL }
  /** How a fight is shown: the battlefield zooms in on it (the close-up), or it is told whole in a contained panel
   *  beside it, as the Dresden Epic video's ({@link CombatPanel}; Mark, 3 Dec 2026). Every game's default is the zoom. */
  public enum Combat { ZOOM, PANEL }
  public Combat combat = Combat.ZOOM;
  public Callout.Look callout = Callout.Look.NOTICE;
  /** A lucky roll gets a callout (with its blocked-retreat losses counted in, Mark, 2 Dec 2026). */
  public boolean luckyCallout = true;
  public Tour tour = Tour.PANEL;
  /** Rolls told as what came of them, without dice counts, modifiers or faces (Mark, 2 Dec 2026). */
  public boolean plainProse = true;
  /** The end's figures rise under the headings (else shown at once). */
  public boolean scrollFigures = true;
  /** Rolling speeds in pixels a second at 864 lines (scaled with the film). */
  public double creditsPx = 30, figuresPx = 70;

  /** CCA's films as they are (0.1.27x): callouts as its own, the tour's rules in boxes, its commentary, still figures,
   *  credits at 60. */
  public static FilmStyle cca() {
    FilmStyle s = new FilmStyle(); s.callout = Callout.Look.CARD; s.luckyCallout = false; s.tour = Tour.BOX; s.plainProse = false; s.scrollFigures = false; s.creditsPx = 60; return s;
  }
  /** CCN's films (0.1.298): period notices, lucky rolls called out, the rules in the bottom panel, plain prose, scrolling
   *  figures, slow credits. */
  public static FilmStyle ccn() { return new FilmStyle(); }

  /** These defaults with any -D overrides: film.callout=notice|card, film.lucky=1|0, film.tour=panel|box, prose=1|0,
   *  film.figures=scroll|still, film.credits=&lt;px a second&gt;, film.combat=zoom|panel. */
  public FilmStyle withProperties() {
    String c = System.getProperty("film.callout"); if (c != null) callout = "card".equalsIgnoreCase(c) ? Callout.Look.CARD : Callout.Look.NOTICE;
    String l = System.getProperty("film.lucky"); if (l != null) luckyCallout = !"0".equals(l);
    String t = System.getProperty("film.tour"); if (t != null) tour = "box".equalsIgnoreCase(t) ? Tour.BOX : Tour.PANEL;
    String p = System.getProperty("prose"); if (p != null) plainProse = !"0".equals(p);
    String f = System.getProperty("film.figures"); if (f != null) scrollFigures = !"still".equalsIgnoreCase(f);
    String cb = System.getProperty("film.combat"); if (cb != null) combat = "panel".equalsIgnoreCase(cb) ? Combat.PANEL : Combat.ZOOM;
    String r = System.getProperty("film.credits"); if (r != null) try { creditsPx = Double.parseDouble(r); } catch (NumberFormatException ignored) { }
    return this;
  }
}
