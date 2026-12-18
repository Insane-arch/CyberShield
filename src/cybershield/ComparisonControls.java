package cybershield;

import java.awt.GridLayout;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Set;
import javax.swing.JCheckBox;
import javax.swing.JPanel;

final class ComparisonControls extends JPanel {
    private final EnumMap<ComparisonMode, JCheckBox> modes = new EnumMap<>(ComparisonMode.class);

    ComparisonControls() {
        super(new GridLayout(0, 4, 4, 2));
        for (var mode : ComparisonMode.values()) {
            var check = new JCheckBox(mode.toString(), mode.ordinal() <= ComparisonMode.THREAD_POOL_CPU.ordinal());
            modes.put(mode, check);
            add(check);
        }
        modes.get(ComparisonMode.SEQUENTIAL_CPU).setEnabled(false);
        modes.get(ComparisonMode.SEQUENTIAL_CPU).setToolTipText("Every comparison includes the sequential reference.");
    }

    Set<ComparisonMode> selectedModes() {
        var selected = EnumSet.noneOf(ComparisonMode.class);
        modes.forEach((mode, check) -> {
            if (check.isSelected()) {
                selected.add(mode);
            }
        });
        return selected;
    }

    void updateAvailability(ComparisonWorkload workload) {
        modes.forEach((mode, check) -> {
            if (mode == ComparisonMode.SEQUENTIAL_CPU) {
                return;
            }
            var incompatibility = mode.incompatibility(workload);
            String reason = DependencyDiagnostics.unavailable(mode);
            if (!reason.isEmpty()) incompatibility = java.util.Optional.of(reason);
            if (incompatibility.isPresent()) {
                check.setSelected(false);
            }
            check.setToolTipText(incompatibility.orElse(null));
            check.getAccessibleContext().setAccessibleDescription(incompatibility.orElse(null));
            check.setEnabled(incompatibility.isEmpty());
        });
    }
}
