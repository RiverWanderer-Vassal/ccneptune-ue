package ccue.ui;

/** A game's string lookup with arguments (its I18n.t): core's windows take one so their words are the game's, translated. */
@FunctionalInterface
public interface Strings {
  String t(String key, Object... args);
}
