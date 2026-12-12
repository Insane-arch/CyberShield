
package cybershield;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

/**
 * CyberShield - CUDA Device Information Panel
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 */
public final class CudaDeviceInfoPanel extends JPanel {

    private static final Color NAVY = new Color(15, 23, 42);
    private static final Color CYAN = new Color(34, 211, 238);
    private static final Color GREEN = new Color(22, 163, 74);
    private static final Color RED = new Color(220, 38, 38);

    private final CudaDeviceInfoService service;

    private final JLabel status = new JLabel("Waiting for GPU detection...");
    private final JLabel runtime = new JLabel("CUDA runtime: --");
    private final JLabel driver = new JLabel("Driver API: --");
    private final JLabel deviceCount = new JLabel("Devices: --");

    private final JComboBox<String> deviceSelector = new JComboBox<>();

    private final JButton refreshButton = new JButton("Refresh GPU");

    private final JProgressBar memoryBar = new JProgressBar(0, 100);

    private final JTextArea rawOutput = new JTextArea();

    private final DefaultTableModel tableModel =
            new DefaultTableModel(
                    new String[]{"Specification", "Value"}, 0
            ) {
                @Override
                public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };

    private final JTable specificationTable =
            new JTable(tableModel);

    private CudaDeviceInfo.Inventory inventory;

    private SwingWorker<CudaDeviceInfoService.Result, Void> worker;

    public CudaDeviceInfoPanel(ProjectPaths paths) {

        service = new CudaDeviceInfoService(paths);

        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        setPreferredSize(new Dimension(900, 650));

        buildInterface();

        refreshButton.addActionListener(e -> refresh());

        deviceSelector.addActionListener(e -> showSelectedDevice());
    }

    private void buildInterface() {

        JPanel header = new JPanel(new BorderLayout(12, 10));

        header.setBackground(NAVY);

        header.setBorder(
                BorderFactory.createEmptyBorder(18, 20, 18, 20)
        );

        JLabel title = new JLabel("CUDA GPU Information");

        title.setFont(new Font("SansSerif", Font.BOLD, 25));
        title.setForeground(CYAN);

        status.setForeground(Color.WHITE);

        JPanel heading = new JPanel(new GridLayout(2, 1, 0, 8));
        heading.setOpaque(false);

        heading.add(title);
        heading.add(status);

        header.add(heading, BorderLayout.CENTER);
        header.add(refreshButton, BorderLayout.EAST);

        add(header, BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(8, 8));

        JPanel controls = new JPanel(new BorderLayout(8, 8));

        JPanel metadata = new JPanel(new GridLayout(1, 3, 10, 5));

        metadata.add(runtime);
        metadata.add(driver);
        metadata.add(deviceCount);

        controls.add(metadata, BorderLayout.NORTH);

        JPanel selector = new JPanel(new BorderLayout(10, 5));

        selector.add(new JLabel("Detected GPU:"), BorderLayout.WEST);
        selector.add(deviceSelector, BorderLayout.CENTER);

        controls.add(selector, BorderLayout.CENTER);

        memoryBar.setStringPainted(true);
        memoryBar.setString("GPU memory utilization: --");
        memoryBar.setForeground(GREEN);
        memoryBar.setPreferredSize(new Dimension(300, 25));

        controls.add(memoryBar, BorderLayout.SOUTH);

        content.add(controls, BorderLayout.NORTH);

        specificationTable.setRowHeight(27);
        specificationTable.setFillsViewportHeight(true);
        specificationTable.setShowVerticalLines(false);
        specificationTable.getTableHeader().setReorderingAllowed(false);

        specificationTable.getColumnModel()
                .getColumn(0).setPreferredWidth(330);

        specificationTable.getColumnModel()
                .getColumn(1).setPreferredWidth(450);

        rawOutput.setEditable(false);
        rawOutput.setFont(new Font("Monospaced", Font.PLAIN, 12));

        JTabbedPane tabs = new JTabbedPane();

        tabs.addTab(
                "GPU Specifications",
                new JScrollPane(specificationTable)
        );

        tabs.addTab(
                "Native Output",
                new JScrollPane(rawOutput)
        );

        content.add(tabs, BorderLayout.CENTER);

        add(content, BorderLayout.CENTER);

        JLabel footer = new JLabel(
                "CyberShield | Live CUDA hardware inspection"
        );

        footer.setForeground(DesktopAppearance.MUTED);

        add(footer, BorderLayout.SOUTH);

        deviceSelector.setEnabled(false);
    }

    @Override
    public void addNotify() {

        super.addNotify();

        refresh();
    }

    @Override
    public void removeNotify() {

        if (worker != null) {

            worker.cancel(true);

            worker = null;
        }

        super.removeNotify();
    }

    /**
     * Retrieves hardware information without blocking
     * the Swing event dispatch thread.
     */
    public void refresh() {

        if (!SwingUtilities.isEventDispatchThread()) {

            SwingUtilities.invokeLater(this::refresh);

            return;
        }

        if (!isDisplayable() || worker != null) {
            return;
        }

        clearDisplay();

        status.setText("Detecting CUDA devices...");
        status.setForeground(CYAN);

        refreshButton.setEnabled(false);

        worker = new SwingWorker<>() {

            @Override
            protected CudaDeviceInfoService.Result doInBackground()
                    throws Exception {

                return service.retrieve();
            }

            @Override
            protected void done() {

                if (worker != this) {
                    return;
                }

                try {

                    if (!isCancelled()) {

                        displayResult(get());
                    }

                } catch (InterruptedException e) {

                    Thread.currentThread().interrupt();

                    displayFailure("GPU retrieval interrupted.");

                } catch (ExecutionException e) {

                    Throwable cause = e.getCause();

                    displayFailure(
                            cause == null
                                    ? e.getMessage()
                                    : cause.getMessage()
                    );

                } finally {

                    worker = null;

                    refreshButton.setEnabled(true);
                }
            }
        };

        worker.execute();
    }

    private void clearDisplay() {

        inventory = null;

        tableModel.setRowCount(0);

        deviceSelector.removeAllItems();
        deviceSelector.setEnabled(false);

        runtime.setText("CUDA runtime: --");
        driver.setText("Driver API: --");
        deviceCount.setText("Devices: --");

        memoryBar.setValue(0);
        memoryBar.setString("GPU memory utilization: --");

        rawOutput.setText("");
    }

    private void displayResult(
            CudaDeviceInfoService.Result result
    ) {

        rawOutput.setText(
                result.getRawOutput()
                + (
                    result.getRawError().isBlank()
                    ? ""
                    : "\n=== STANDARD ERROR ===\n"
                      + result.getRawError()
                )
        );

        rawOutput.setCaretPosition(0);

        if (!result.isReady()) {

            displayFailure(result.message());

            return;
        }

        inventory = result.inventory();

        runtime.setText(
                "CUDA runtime: " + inventory.runtimeVersion()
        );

        driver.setText(
                "Driver API: " + inventory.driverApiVersion()
        );

        deviceCount.setText(
                "Devices: " + inventory.deviceCount()
        );

        for (CudaDeviceInfo gpu : inventory.devices()) {

            deviceSelector.addItem(gpu.getDisplayName());
        }

        deviceSelector.setEnabled(true);

        deviceSelector.setSelectedIndex(0);

        status.setText(
                "READY | GPU information successfully retrieved"
        );

        status.setForeground(new Color(74, 222, 128));

        showSelectedDevice();
    }

    private void displayFailure(String message) {

        status.setText("UNAVAILABLE | GPU retrieval failed");

        status.setForeground(new Color(248, 113, 113));

        status.setToolTipText(message);

        tableModel.setRowCount(0);

        addRow("Error", message);

        deviceSelector.setEnabled(false);

        memoryBar.setForeground(RED);

        memoryBar.setString("GPU information unavailable");
    }

    private void showSelectedDevice() {

        if (inventory == null ||
                deviceSelector.getSelectedIndex() < 0) {

            return;
        }

        CudaDeviceInfo gpu = inventory.getDevice(
                deviceSelector.getSelectedIndex()
        );

        var memory = gpu.memory();

        var limits = gpu.executionLimits();

        var capabilities = gpu.capabilities();

        tableModel.setRowCount(0);

        addRow("GPU name", gpu.name());

        addRow("Device index", gpu.deviceIndex());

        addRow("Compute capability", gpu.computeCapability());

        addRow(
                "Compilation architecture",
                gpu.compilationArchitecture()
        );

        addRow(
                "Total global memory",
                format(memory.totalGlobalMemoryGiB(), "GiB")
        );

        addRow(
                "Available memory",
                format(memory.availableMemoryMiB(), "MiB")
        );

        addRow(
                "Used memory",
                format(memory.usedMemoryMiB(), "MiB")
        );

        addRow(
                "Memory usage",
                format(memory.memoryUsagePercent(), "%")
        );

        addRow(
                "Shared memory per block",
                format(memory.sharedMemoryPerBlockKiB(), "KiB")
        );

        addRow(
                "Constant memory",
                format(memory.constantMemoryKiB(), "KiB")
        );

        addRow(
                "Memory bus width",
                memory.memoryBusWidthBits() + " bits"
        );

        addRow(
                "L2 cache",
                format(memory.l2CacheMiB(), "MiB")
        );

        addRow(
                "Streaming multiprocessors",
                limits.streamingMultiprocessors()
        );

        addRow("Warp size", limits.warpSize());

        addRow(
                "Maximum threads per block",
                limits.maximumThreadsPerBlock()
        );

        addRow(
                "Maximum threads per SM",
                limits.maximumThreadsPerSm()
        );

        addRow(
                "Maximum warps per SM",
                limits.maximumWarpsPerSm()
        );

        addRow(
                "Theoretical resident thread limit",
                limits.theoreticalResidentThreadLimit()
        );

        addRow(
                "Registers per block",
                limits.registersPerBlock()
        );

        addRow(
                "Maximum block dimensions",
                limits.maximumBlockDimensions()
        );

        addRow(
                "Maximum grid dimensions",
                limits.maximumGridDimensions()
        );

        addRow(
                "Concurrent kernels",
                yesNo(capabilities.concurrentKernels())
        );

        addRow(
                "Unified addressing",
                yesNo(capabilities.unifiedAddressing())
        );

        addRow(
                "Managed memory",
                yesNo(capabilities.managedMemory())
        );

        addRow(
                "Asynchronous copy engines",
                capabilities.asynchronousCopyEngines()
        );

        addRow(
                "Integrated GPU",
                yesNo(capabilities.integratedGpu())
        );

        addRow(
                "Supported block sizes",
                gpu.supportedBlockSizes()
        );

        memoryBar.setValue(
                (int) Math.round(memory.memoryUsagePercent())
        );

        memoryBar.setForeground(GREEN);

        memoryBar.setString(
                String.format(
                        Locale.ROOT,
                        "GPU memory utilization: %.2f%%",
                        memory.memoryUsagePercent()
                )
        );

        status.setToolTipText(null);
    }

    private void addRow(String name, Object value) {

        tableModel.addRow(new Object[]{name, value});
    }

    private static String format(double value, String unit) {

        return String.format(
                Locale.ROOT, "%.2f %s", value, unit
        );
    }

    private static String yesNo(boolean value) {

        return value ? "YES" : "NO";
    }

    /**
     * Standalone development preview.
     *
     * This panel will later be embedded in the
     * existing CyberShieldGUI window.
     */
    public static void main(String[] args) {

        ProjectPaths paths = ProjectPaths.discover();

        SwingUtilities.invokeLater(() -> {

            try {

                UIManager.setLookAndFeel(
                        UIManager.getSystemLookAndFeelClassName()
                );

            } catch (Exception ignored) {

                // Continue with the default Swing theme.
            }

            JFrame frame = new JFrame(
                    "CyberShield - CUDA GPU Information"
            );

            frame.setDefaultCloseOperation(
                    JFrame.DISPOSE_ON_CLOSE
            );

            frame.setContentPane(
                    new CudaDeviceInfoPanel(paths)
            );

            frame.pack();

            frame.setMinimumSize(new Dimension(700, 450));

            frame.setLocationRelativeTo(null);

            frame.setVisible(true);
        });
    }
}
