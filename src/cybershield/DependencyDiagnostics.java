package cybershield;

import java.awt.*;
import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import javax.swing.*;
import static cybershield.CudaDiagnosticResult.Check.*;
import static cybershield.CudaDiagnosticResult.Status.PASSED;

final class DependencyDiagnostics {
    private static final String REPAIR = "Extract a verified ZIP into a fresh directory or reinstall. Keep your data folder.";
    private static final CompletableFuture<String> CUDA = Distribution.BUNDLED
            ? CompletableFuture.supplyAsync(DependencyDiagnostics::cudaStatus)
            : CompletableFuture.completedFuture("");

    static void enable(JButton button, boolean idle) {
        if (!Distribution.BUNDLED) { button.setEnabled(idle); return; }
        button.putClientProperty("idle", idle);
        button.setEnabled(false);
        button.setToolTipText("Checking GPU and driver…");
        CUDA.thenAccept(reason -> SwingUtilities.invokeLater(() -> {
            button.setEnabled(reason.isEmpty() && Boolean.TRUE.equals(button.getClientProperty("idle")));
            button.setToolTipText(reason.isEmpty() ? null : reason);
        }));
    }

    static void refreshAfterProbe(Runnable action) {
        if (Distribution.BUNDLED) CUDA.thenRun(() -> SwingUtilities.invokeLater(action));
    }

    static String unavailable(ComparisonMode mode) {
        if (!Distribution.BUNDLED) return "";
        if (mode == ComparisonMode.CUDA_GPU) return CUDA.getNow("Checking GPU and driver…");
        if (mode == ComparisonMode.MPI_RANKS || mode == ComparisonMode.TCP_WORKERS) {
            if (!DesktopNetwork.isBackend(Distribution.RESOURCES.resolve("backend/out"))) return REPAIR;
            if (mode == ComparisonMode.MPI_RANKS) {
                try { MpjEnvironment.preferred(); }
                catch (IllegalArgumentException e) { return REPAIR; }
                if (!Files.isRegularFile(Distribution.RESOURCES.resolve("backend/out/mpi/cybershieldmpi/BatchSimulation.class")))
                    return REPAIR;
            }
        }
        return "";
    }

    private static String cudaStatus() {
        try {
            var service = new CudaDiagnosticService(ProjectPaths.discover());
            for (var check : java.util.List.of(GPU_INVENTORY, CUDA_SIMULATION)) {
                var result = service.run(check);
                if (result.status() != PASSED) return "CUDA unavailable. Check Tools → Dependencies. " + result.detail();
            }
            return "";
        } catch (Exception e) { return "CUDA unavailable. " + e.getMessage(); }
    }

    static String integrity(Path app) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256");
        var entries = Files.readAllLines(app.resolve("SHA256SUMS.txt"));
        if (entries.isEmpty()) throw new IOException("Empty manifest");
        int damaged = 0;
        String first = "";
        for (String line : entries) {
            String[] parts = line.split("  ",2);
            Path path = app.resolve(parts[1]).normalize();
            if (!path.startsWith(app)) throw new IOException("Invalid manifest path");
            try (var in = Files.newInputStream(path)) {
                digest.reset();
                in.transferTo(new java.security.DigestOutputStream(OutputStream.nullOutputStream(),digest));
                if (HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(parts[0])) continue;
            } catch (IOException ignored) { /* missing or unreadable */ }
            if (damaged++ == 0) first = path.toString();
        }
        return damaged == 0 ? entries.size() + " application files verified"
                : damaged + " missing or changed. First failure " + first + "\n" + REPAIR;
    }

    static String report() {
        var info = new StringBuilder();
        var os = (com.sun.management.OperatingSystemMXBean)ManagementFactory.getOperatingSystemMXBean();
        info.append("Java ").append(Runtime.version()).append(" • running at ").append(System.getProperty("java.home"))
            .append("\nCPU • ").append(os.getArch()).append(" • ").append(os.getAvailableProcessors())
            .append(" logical processors\nMemory • ").append(os.getFreeMemorySize() >> 20)
            .append(" MiB available of ").append(os.getTotalMemorySize() >> 20).append(" MiB\nData • ").append(Distribution.DATA);
        try { for (var address : DesktopNetwork.addresses()) info.append("\nIPv4 • ").append(address); }
        catch (IOException e) { info.append("\nCheck adapter settings • ").append(e.getMessage()); }
        var paths = ProjectPaths.discover();
        var core = DesktopNetwork.preferredBackend(paths.getProjectRoot());
        info.append("\n\nTCP • ").append(core == null ? REPAIR : "Coordinator and worker present • " + core);
        try {
            var mpj = MpjEnvironment.preferred();
            info.append("\nMPJ Express ").append(Distribution.BUNDLED ? "0.44" : "").append(" • ").append(mpj.home());
            if (core == null || !Files.exists(core.resolve("mpi/cybershieldmpi/BatchSimulation.class")))
                throw new IOException("MPI batch class missing");
            info.append("\nMPI batch classes present • ").append(core.resolve("mpi"));
        } catch (Exception e) { info.append("\nMPI unavailable • ").append(e.getMessage()).append("\n").append(REPAIR); }
        if (Distribution.BUNDLED) {
            info.append("\n\nSHA-256 • ");
            try { info.append(integrity(Distribution.RESOURCES.getParent())); }
            catch (Exception e) { info.append(e.getMessage()).append("\n").append(REPAIR); }
        }
        info.append("\n\nCUDA • ").append(paths.getCudaContainmentExecutable()).append("\n");
        try {
            var gpu = new CudaDeviceInfoService(paths).retrieve();
            info.append(gpu.getSummary()).append("\n");
            String problem = Distribution.BUNDLED ? CUDA.join() : cudaStatus();
            info.append(problem.isEmpty() ? "GPU simulation passed" :
                    problem + "\nUse CPU modes or check the NVIDIA driver and package integrity. Restart after repair.");
        } catch (Exception e) { info.append("Use CPU modes. ").append(e.getMessage()); }
        return info.toString();
    }

    static void install(JFrame owner,JMenu tools) {
        var item = tools.add("Dependencies…");
        item.addActionListener(event -> {
            var dialog = new JDialog(owner,"Dependencies",false);
            var output = new JTextArea("Checking installed components…");
            output.setEditable(false);
            output.setWrapStyleWord(true);
            output.setLineWrap(true);
            output.setMargin(new Insets(16,16,16,16));
            dialog.add(new JScrollPane(output));
            dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            dialog.setSize(Math.min(800,owner.getWidth()),Math.min(530,owner.getHeight()));
            dialog.setLocationRelativeTo(owner);
            dialog.setVisible(true);
            CompletableFuture.supplyAsync(DependencyDiagnostics::report).whenComplete((result,error) ->
                    SwingUtilities.invokeLater(() -> {
                        output.setText(error == null ? result : error.getMessage());
                        output.setCaretPosition(0);
                    }));
        });
    }
}
