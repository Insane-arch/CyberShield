package cybershield;

import java.text.NumberFormat;
import java.text.ParsePosition;
import javax.swing.JFormattedTextField;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

final class CudaIntegerInput {
    private CudaIntegerInput() {}

    static void preserveUncommittedText(JSpinner spinner) {
        field(spinner).setFocusLostBehavior(JFormattedTextField.PERSIST);
    }

    static void commit(JSpinner spinner, String label) {
        String text = field(spinner).getText().strip();
        var position = new ParsePosition(0);
        Number value = NumberFormat.getIntegerInstance(spinner.getLocale()).parse(text, position);
        var model = (SpinnerNumberModel) spinner.getModel();
        int min = ((Number) model.getMinimum()).intValue();
        int max = ((Number) model.getMaximum()).intValue();
        if (value == null || position.getIndex() != text.length()
                || value.doubleValue() < min || value.doubleValue() > max) {
            throw new IllegalArgumentException(label + " must be a whole number from " + min + " to " + max + ".");
        }
        int selected = value.intValue();
        spinner.setValue(selected);
        field(spinner).setValue(selected);
    }

    private static JFormattedTextField field(JSpinner spinner) {
        return ((JSpinner.NumberEditor) spinner.getEditor()).getTextField();
    }
}
