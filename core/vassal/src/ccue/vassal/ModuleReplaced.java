package ccue.vassal;

import java.awt.Component;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * The module file was replaced while VASSAL had it open (docs/workflow.md, "Delivering the .vmod"; CCA Issus game, Mark
 * 19 Nov 2026). VASSAL reads a module's classes from the file when each is first used, so after the file changes a class
 * needed later fails with a {@code NoClassDefFoundError} over a {@code ZipException} ("invalid LOC header"), and that part
 * of the game silently does not happen. Not a bug to report: only a restart helps. A game's error handler asks
 * {@link #is} first and, if so, shows {@link #notice} instead of a report. Game-neutral: the game passes its words.
 */
public final class ModuleReplaced {
  private ModuleReplaced() {}
  private static final AtomicBoolean SHOWN = new AtomicBoolean();

  /** True when the error is a class that could not be read from a changed module file. */
  public static boolean is(Throwable thrown) {
    boolean noClass = false, zip = false;
    java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    for (Throwable t = thrown; t != null && seen.add(t); t = t.getCause()) {
      if (t instanceof NoClassDefFoundError || t instanceof ClassNotFoundException) noClass = true;
      if (t instanceof java.util.zip.ZipException || String.valueOf(t.getMessage()).contains("LOC header")) zip = true;
    }
    return noClass && zip;
  }

  /**
   * Once a session: the text in the chat (warn) and in a message over the window. The text says to save, quit the module
   * and open it again, never to quit Vassal (Mark, 22 Dec 2026: "Quit the module"); games copy {@link #WORDS} under the
   * key {@link #KEY}.
   */
  public static void notice(Component owner, String title, String text, Consumer<String> warn) {
    if (!SHOWN.compareAndSet(false, true)) return;
    SwingUtilities.invokeLater(() -> {
      if (warn != null) warn.accept(text);
      JOptionPane.showMessageDialog(owner, text, title, JOptionPane.WARNING_MESSAGE);
    });
  }

  /** The message's key in every game's strings. */
  public static final String KEY = "ui.bug.moduleReplaced";
  /** The message in the eleven languages (core v0.226.0), by language code. */
  public static final java.util.Map<String, String> WORDS;
  static {
    java.util.Map<String, String> m = new java.util.LinkedHashMap<>();
    m.put("en", "The module file was replaced while Vassal had it open (a new version was installed), so parts of the game can no longer load and rules may be skipped. Please save, quit the module and open it again; your game log reopens the game.");
    m.put("da", "Modulfilen blev erstattet, mens Vassal havde den åben (en ny version blev installeret), så dele af spillet kan ikke længere indlæses, og regler kan blive sprunget over. Gem, afslut modulet og åbn det igen; din spillog genåbner spillet.");
    m.put("de", "Die Moduldatei wurde ersetzt, während Vassal sie geöffnet hatte (eine neue Version wurde installiert). Teile des Spiels lassen sich nicht mehr laden, und Regeln könnten übersprungen werden. Bitte speichern, das Modul beenden und wieder öffnen; dein Spielprotokoll öffnet das Spiel wieder.");
    m.put("es", "El archivo del módulo se sustituyó mientras Vassal lo tenía abierto (se instaló una versión nueva), así que partes del juego ya no se pueden cargar y podrían saltarse reglas. Guarda, cierra el módulo y vuelve a abrirlo; el registro de la partida la reabre.");
    m.put("fr", "Le fichier du module a été remplacé pendant que Vassal l'avait ouvert (une nouvelle version a été installée) : des parties du jeu ne peuvent plus se charger et des règles risquent d'être sautées. Enregistrez, quittez le module et rouvrez-le ; le journal de la partie la rouvre.");
    m.put("it", "Il file del modulo è stato sostituito mentre Vassal lo aveva aperto (è stata installata una nuova versione), quindi parti del gioco non si caricano più e alcune regole potrebbero essere saltate. Salva, chiudi il modulo e riaprilo; il registro della partita la riapre.");
    m.put("ja", "Vassalで開いている間にモジュールファイルが置き換えられました（新しいバージョンがインストールされました）。ゲームの一部が読み込めず、ルールが飛ばされるおそれがあります。保存してモジュールを終了し、もう一度開いてください。ゲームログでゲームを再開できます。");
    m.put("ko", "Vassal이 열어 둔 동안 모듈 파일이 교체되었습니다(새 버전이 설치됨). 게임 일부를 더 이상 불러올 수 없고 규칙이 건너뛰어질 수 있습니다. 저장한 뒤 모듈을 종료하고 다시 여십시오. 게임 로그로 게임을 다시 열 수 있습니다.");
    m.put("nl", "Het modulebestand is vervangen terwijl Vassal het open had (er is een nieuwe versie geïnstalleerd), dus delen van het spel laden niet meer en regels kunnen worden overgeslagen. Sla op, sluit de module af en open hem opnieuw; je spellog opent het spel weer.");
    m.put("pl", "Plik modułu został zastąpiony, gdy Vassal miał go otwartego (zainstalowano nową wersję), więc części gry nie da się już wczytać i zasady mogą zostać pominięte. Zapisz, zamknij moduł i otwórz go ponownie; dziennik gry otworzy ją z powrotem.");
    m.put("zh", "Vassal 打开模块时，模块文件被替换了（安装了新版本），游戏的部分内容已无法加载，规则可能被跳过。请保存、退出模块并重新打开；游戏日志可以重新打开这局游戏。");
    WORDS = java.util.Collections.unmodifiableMap(m);
  }
}
