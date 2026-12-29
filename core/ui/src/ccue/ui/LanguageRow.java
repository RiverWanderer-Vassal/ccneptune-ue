package ccue.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Function;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * "Play in your language" (core standard; CCN UE, the 12 Days banner, Mark, 20 Dec 2026; for every module from the 29
 * Dec 2026 review): a row with each language the module speaks, by its own name; a click says, in that language, how to
 * switch Vassal to it (the module follows Vassal's language). Wraps to a second line in a narrow window, never cut off.
 */
public final class LanguageRow {
  private LanguageRow() {}
  /** Every UE module's languages: code and own name. */
  public static final String[][] LANGS = {{"en", "English"}, {"da", "Dansk"}, {"de", "Deutsch"}, {"es", "Espa\u00f1ol"}, {"fr", "Fran\u00e7ais"},
      {"it", "Italiano"}, {"ja", "\u65e5\u672c\u8a9e"}, {"ko", "\ud55c\uad6d\uc5b4"}, {"nl", "Nederlands"}, {"pl", "Polski"}, {"zh", "\u4e2d\u6587"}};

  /**
   * The row: head ("Play in your language:"), then each language; howIn(code) gives the how-to in that language (CCN:
   * ui.alpha.langHow with Settings.where()). Colours: back, head ink, link ink.
   */
  public static JComponent row(String head, String[][] langs, Function<String, String> howIn, Color back, Color headInk, Color linkInk) {
    JPanel row = new JPanel(new BrowserLook.WrapLayout(FlowLayout.CENTER, 9, 4)); row.setBackground(back);
    row.setBorder(new EmptyBorder(1, 8, 2, 8));
    JLabel h = new JLabel(head); h.setForeground(headInk); row.add(h);
    for (String[] l : langs) {
      JLabel a = new JLabel(l[1]); a.setName("lang." + l[0]); a.setForeground(linkInk);
      a.setFont(a.getFont().deriveFont(java.util.Map.of(java.awt.font.TextAttribute.UNDERLINE, java.awt.font.TextAttribute.UNDERLINE_ON)));
      a.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      a.addMouseListener(new MouseAdapter() { @Override public void mouseClicked(MouseEvent e) { howTo(row, howIn.apply(l[0]), l[1]); } });
      row.add(a);
    }
    return row;
  }
  /** The how-to, wrapped, under the language's own name. */
  public static void howTo(Component near, String how, String name) {
    JTextArea ta = new JTextArea(how, 0, 34); ta.setLineWrap(true); ta.setWrapStyleWord(true); ta.setEditable(false); ta.setOpaque(false);
    ta.setFont(UIManager.getFont("Label.font")); ta.setBorder(null); ta.setSize(380, 10);
    JOptionPane.showMessageDialog(near, ta, name, JOptionPane.INFORMATION_MESSAGE);
  }
}
