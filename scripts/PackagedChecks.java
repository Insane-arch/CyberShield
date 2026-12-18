package cybershield;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.net.ServerSocket;
import java.nio.file.*;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.imageio.ImageIO;
import javax.swing.*;

public final class PackagedChecks {
    private static <T> T edt(Callable<T> code) throws Exception {
        var task = new FutureTask<>(code);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    private static AbstractButton button(Container parent, String label) {
        for (var child : parent.getComponents()) {
            if (child instanceof AbstractButton b && label.equals(b.getText())) return b;
            if (child instanceof Container nested) {
                var target = button(nested,label);
                if (target != null) return target;
            }
        }
        return null;
    }

    private static void capture(JFrame frame, String file) throws Exception {
        var image = new BufferedImage(frame.getWidth(),frame.getHeight(),BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try { frame.printAll(g); } finally { g.dispose(); }
        ImageIO.write(image,"png",Path.of(file).toFile());
    }

    private static void worker() throws Exception {
        int health;
        try (var a = new ServerSocket(0); var b = new ServerSocket(0)) {
            DesktopPreferences.PREFERENCES.putInt("worker.task",a.getLocalPort());
            DesktopPreferences.PREFERENCES.putInt("worker.health",health = b.getLocalPort());
        }
        CyberShieldWorker.main(new String[0]);
        var frame = edt(() -> (JFrame)java.util.Arrays.stream(Frame.getFrames())
                .filter(f -> f.getTitle().equals("CyberShield Worker")).findFirst().orElseThrow());
        try {
            edt(() -> { button(frame,"Start worker").doClick(); return null; });
            for (int i=0;i<100 && !edt(() -> button(frame,"Check connection").isEnabled());i++) Thread.sleep(100);
            if (!ClusterDashboard.check("127.0.0.1",health,1000).equals("Ready")) throw new AssertionError();
            edt(() -> {
                if (!button(frame,"Check connection").isEnabled()) throw new AssertionError("Health status");
                capture(frame,"worker-dark.png");
                button(frame,"Porcelain").doClick();
                return null;
            });
            Thread.sleep(300);
            edt(() -> {
                capture(frame,"worker-light.png");
                button(frame,"Stop").doClick();
                return null;
            });
            for (int i=0;i<100 && !edt(() -> button(frame,"Start worker").isEnabled());i++) Thread.sleep(100);
            if (!edt(() -> button(frame,"Start worker").isEnabled())) throw new AssertionError("Stop timeout");
            try { ClusterDashboard.check("127.0.0.1",health,500); throw new AssertionError("Orphan"); }
            catch (java.io.IOException expected) {}
            if (Distribution.preferences().getBoolean("dark",true)) throw new AssertionError("Theme persistence");
        } finally { edt(() -> { frame.dispose(); return null; }); }
    }

    public static void main(String[] args) throws Exception {
        if (!Distribution.PORTABLE) throw new AssertionError("Expected extracted portable package");
        String integrity = DependencyDiagnostics.integrity(Distribution.RESOURCES.getParent());
        if (args[0].equals("missing-mpi")) {
            if (!integrity.contains("missing") || DependencyDiagnostics.unavailable(ComparisonMode.MPI_RANKS).isBlank()
                    || !DependencyDiagnostics.unavailable(ComparisonMode.TCP_WORKERS).isBlank())
                throw new AssertionError("Missing MPJ should disable only MPI");
            ClusterChecks.main(new String[]{Distribution.RESOURCES.resolve("backend/out").toString()});
        } else if (args[0].equals("missing") || args[0].equals("no-gpu")) {
            if (args[0].equals("missing") != integrity.contains("missing")
                    || !DependencyDiagnostics.report().contains("CUDA unavailable"))
                throw new AssertionError("Unavailable GPU detection");
            var run = new JButton();
            DependencyDiagnostics.enable(run,true);
            if (edt(run::isEnabled)) throw new AssertionError("CUDA enabled");
            CpuSchedulingChecks.main(new String[0]);
        } else {
            if (!integrity.endsWith(" application files verified")) throw new AssertionError(integrity);
            System.out.println(integrity);
            if (args[0].equals("worker")) worker();
            else {
                String report = DependencyDiagnostics.report();
                if (args[0].equals("gpu") && !report.contains("GPU simulation passed"))
                    throw new AssertionError(report);
                System.out.println(report);
            }
        }
        System.out.println("Package check passed • " + args[0]);
    }
}
