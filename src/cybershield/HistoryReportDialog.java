package cybershield;

import java.awt.Component;
import java.awt.GridLayout;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

record HistoryReportDialog(HistoryExportFile.Format format, HistoryReportOptions options) {
    static HistoryReportDialog show(Component parent) {
        var formats = new JComboBox<>(new String[]{"Markdown (.md)", "Plain text (.txt)", "Print layout (.html)", "PDF via local browser (.pdf)"});
        var title = new JTextField(HistoryReportOptions.DEFAULT_TITLE, 25);
        var settings = new JCheckBox("Include settings", true);
        var rows = new JCheckBox("Include result rows", true);
        var form = new JPanel(new GridLayout(0, 1, 5, 5));
        JLabel formatLabel = new JLabel("Report format");
        formatLabel.setLabelFor(formats);
        JLabel titleLabel = new JLabel("Report title");
        titleLabel.setLabelFor(title);
        form.add(formatLabel);
        form.add(formats);
        form.add(titleLabel);
        form.add(title);
        form.add(settings);
        form.add(rows);
        if (JOptionPane.showConfirmDialog(parent, form, "Save run report", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return null;
        }
        var selected = switch(formats.getSelectedIndex()){
            case 0 -> HistoryExportFile.Format.MARKDOWN;
            case 1 -> HistoryExportFile.Format.TEXT;
            case 2 -> HistoryExportFile.Format.HTML;
            default -> HistoryExportFile.Format.PDF;
        };
        return new HistoryReportDialog(selected, new HistoryReportOptions(title.getText(), settings.isSelected(), rows.isSelected()));
    }
}
