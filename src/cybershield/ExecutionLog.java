package cybershield;

import java.awt.Font;
import javax.swing.JTextArea;

/** Bound only the visible transcript. Verification and exports use the complete process result. */
final class ExecutionLog extends JTextArea {
    static final int LIMIT = 128 * 1024;
    private static final String OMITTED = "[Earlier output omitted]\n";

    ExecutionLog(int rows, int columns) {
        super(rows, columns);
        setEditable(false);
        setMargin(new java.awt.Insets(8, 10, 8, 10));
        setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
    }

    @Override public void append(String text) {
        if (text == null || text.isEmpty()) return;
        if (text.length() > LIMIT - OMITTED.length() && getDocument().getLength() + text.length() > LIMIT) {
            setText(OMITTED + text.substring(text.length() - LIMIT + OMITTED.length()));
            return;
        }
        int length = getDocument().getLength();
        if (length + text.length() > LIMIT) {
            int trim = Math.max(length + text.length() - LIMIT + OMITTED.length(), LIMIT / 4);
            replaceRange(OMITTED, 0, Math.min(length, trim));
        }
        super.append(text);
    }

    @Override public void setText(String text) {
        super.setText(text != null && text.length() > LIMIT
                ? OMITTED + text.substring(text.length() - LIMIT + OMITTED.length()) : text);
    }
}
