package cybershield;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/** On-demand operational guide. No tests or system commands are run from this menu. */
final class DesktopGuide {
    private DesktopGuide() {}
    static void install(JFrame frame, JTabbedPane workspaces) {
        JMenuBar bar = frame.getJMenuBar();
        if (bar == null) bar = new JMenuBar();
        JMenu tools = new JMenu("Tools");
        JMenuItem network = new JMenuItem("Update network endpoints…");
        network.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        network.addActionListener(e -> {
            for (int i=0;i<workspaces.getTabCount();i++) {
                if (workspaces.getComponentAt(i) instanceof DistributedDashboardPanel panel) {
                    workspaces.setSelectedIndex(i); panel.openNetworkSetup(); break;
                }
            }
        });
        ScenarioLab.install(frame,tools);
        DependencyDiagnostics.install(frame,tools);
        ResourceMonitor.install(frame,tools);
        PreferenceBackup.install(frame,tools);
        tools.add(network); bar.add(tools);
        JMenu help = new JMenu("Help");
        JMenuItem guide = new JMenuItem("Test guide…");
        guide.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0));
        guide.addActionListener(e -> show(frame));
        help.add(guide);
        JMenuItem shortcuts = new JMenuItem("Keyboard shortcuts");
        shortcuts.addActionListener(event -> JOptionPane.showMessageDialog(frame, """
                F1                    Test guide
                F11                   Fullscreen / restore (Esc to exit)
                Ctrl+Shift+M           Resource monitor
                Ctrl+L                Scenario laboratory
                Ctrl+K                Search commands
                Ctrl+Shift+P           Presentation
                Ctrl+Shift+F           Focus results
                Ctrl+B                Compact sidebar
                Ctrl+,                Settings
                Escape                Dismiss a notice or close a dialog
                Ctrl+Shift+N          Network endpoints
                Alt+1 through Alt+6   Select a workspace
                Left / Right          Inspect computers when the diagram has focus
                """, "Keyboard shortcuts", JOptionPane.INFORMATION_MESSAGE));
        help.add(shortcuts);
        JMenuItem about = new JMenuItem("About CyberShield");
        about.addActionListener(event -> JOptionPane.showMessageDialog(frame,
                "CyberShield " + System.getProperty("jpackage.app-version", "3.0") + " · Network Attack Containment Simulator\n"
                + "Muhammad Hamza Naseer · 247121\nSultan Majeed · 247187\nJava " + Runtime.version(),
                "About CyberShield", JOptionPane.PLAIN_MESSAGE));
        help.add(about);
        bar.add(help); frame.setJMenuBar(bar); frame.revalidate();
    }

    static void show(Component owner) {
        JTabbedPane pages = new JTabbedPane();
        if (Distribution.BUNDLED) {
            add(pages, "Start here", """
                    Open Tools → Dependencies for a GPU simulation, bundled file checks and local addresses.
                    Press Alt+1 through Alt+6 to change workspaces. F11 toggles fullscreen. Ctrl+K opens commands.

                    Run a synthetic scenario and review the results in History. CPU execution works without NVIDIA hardware.
                    Compare only compatible workloads. Check the verification result before comparing timings.

                    Use the local TCP and multicore MPI options on one computer. For another authorized laptop,
                    extract the Worker ZIP there. Start the TCP worker on the approved IPv4 adapter and share its
                    task port with the coordinator. Use the health port for diagnostics only.
                    """);
            try {
                String guide = java.nio.file.Files.readString(Distribution.RESOURCES.resolve("Installation-Guide.md"));
                add(pages,"Installation and recovery",guide.replaceAll("(?m)^#+ ", ""));
            } catch (java.io.IOException missing) {
                add(pages,"Recovery","Restore the installation guide from a verified release archive.");
            }
            display(owner,pages);
            return;
        }
        add(pages, "Start here", """
                CYBERSHIELD / TEST GUIDE

                1. Open CyberShield from the desktop project directory.
                2. Open Application overview to check dependencies. A file being present is not proof that the hardware or a remote service is running.
                3. Build the desktop with scripts/build-desktop.ps1 and start with scripts/run-desktop.ps1.
                4. Select a workspace using the sidebar or Alt+1 through Alt+6. Use Ctrl+B to collapse the sidebar.
                5. Run a test, check matching results, and inspect History and reports for supported completed runs.

                Do not run real malware or attack a live network. This is a simulation using synthetic network states.

                Coordinator: Hamza's laptop. Backend worker: Sultan's laptop.
                F1 opens this guide. Tools > Update network endpoints opens the network profile editor.
                """);
        add(pages, "Network / CPU", """
                NETWORK SIMULATION
                Select Chain, 7 computers, No defence, Sequential. Initialize network and press Next step or Run.
                The first node starts compromised; spread proceeds along the chain. At a stable state all seven are compromised.
                Reset and repeat with Isolate source: the expected total is one.
                Reset and repeat with Protect middle: the expected total is three for this seven-node chain.
                Repeat with Pooled Parallel; matching results are expected for identical settings.

                Select a node to inspect its neighbors. Use the arrow keys with the canvas focused.
                Zoom with + and −, drag the enlarged graph, and choose Fit to return to its default scale.

                CPU PARALLELISM
                Choose Chain, 100 computers, 99 steps, No defence.
                Run CPU simulation, then choose a supported parallel execution mode and repeat the same workload.
                Inspect final states and the network diagram. Expected compromised count: 100.
                Run CPU benchmark with worker counts 1,2,4 and three measured trials. Compare timing and verify the results before exporting CSV.
                """);
        add(pages, "CUDA", """
                CUDA / GPU
                On the NVIDIA laptop, use the installed CUDA Toolkit and compatible MSVC compiler.
                From the desktop project root in PowerShell:
                Remove-Item Env:JAVA_TOOL_OPTIONS -ErrorAction SilentlyContinue; cmd.exe /c scripts\\build-cuda.cmd sm_86

                sm_86 is the target for the RTX 3060 laptop used during this project; choose an appropriate architecture on other hardware.
                The build must pass. Verify out/CudaContainment.exe and out/CudaDeviceInfo.exe exist.
                Choose Refresh in Application overview to check local dependencies.
                Open CUDA / GPU. Select 100 computers, 99 steps, 128 threads per block. Run CUDA.
                Check all four scenario rows for CPU/GPU and expected-state agreement.
                Inspect GPU information, results and performance. Small workloads may be slower on the GPU due to overhead.
                """);
        add(pages, "TCP workers", """
                LOCAL TCP
                Compile the collaborator backend. Select its out class directory, not the desktop's compiled classes.
                Set the three hosts to 127.0.0.1, ports 5001,5002,5003; enable Launch three local loopback workers.
                Click Run distributed comparison. Expected matching totals: 100, 1, 50.

                PHYSICAL TCP
                Connect both laptops to the same authorized LAN. Find each Wi-Fi IPv4 using ipconfig.
                In Sultan's backend workspace, compile the backend if necessary. Set $workerIP to Sultan's actual IP and run:
                & .\\scripts\\start-lan-workers.ps1 -BindAddress $workerIP -Sessions 6
                Open Tools > Update network endpoints on Hamza. Select Hamza's actual adapter and enter Sultan's IP.
                Confirm matching worker ports; the local-workers checkbox must be off. Run distributed comparison.
                Expected: three verified tasks, 100/1/50. A successful TCP probe can consume a worker session.
                If blocked, use the Network changes page. Never disable Windows Firewall.
                """);
        add(pages, "MPI", """
                LOCAL MPI
                MPJ_HOME must refer to the MPJ Express 0.44 installation containing lib/starter.jar and lib/mpj.jar.
                From the project root, build with backend/scripts/build-mpj.ps1; temporarily clear JAVA_TOOL_OPTIONS if its stderr banner causes the build to fail.
                Select the collaborator out directory and two ranks, then Run local MPI batch.
                Expected: 12 matching tasks; sum 604.

                PHYSICAL MPI
                Both laptops need MPJ, compatible Java runtimes, matching backend revisions and identical absolute backend and MPJ paths (as in the verified deployment).
                Set JAVA_TOOL_OPTIONS to -Djava.net.preferIPv4Stack=true in each daemon terminal.
                On each laptop, boot the daemon: & "$env:MPJ_HOME\\bin\\mpjdaemon.bat" -boot
                Verify listeners: Get-NetTCPConnection -State Listen | Where-Object { $_.LocalPort -in @(40055,40052) }
                Update network endpoints on Hamza; ensure the machines file contains both current addresses. Select two ranks.
                Click Run physical MPI batch. Check launcher messages for both physical hosts, 12 matching tasks and aggregate 604.
                For independent physical rank placement, use the collaborator RankDemo with niodev, the same machines file and classpaths.
                A cluster mode label alone does not establish physical rank placement. No compute-only MPI speedup is inferred from launcher elapsed time.
                """);
        add(pages, "Network changes", """
                WHEN THE LAPTOPS CHANGE NETWORKS
                1. Confirm both are on the same authorized LAN/hotspot. Find the current IPv4 on each using ipconfig.
                2. Stop obsolete TCP workers and halt old MPJ daemons. Restart only after adjusting the setup.
                3. Tools > Update network endpoints: refresh local adapters, select the real Wi-Fi/Ethernet IPv4, enter the peer IP and apply.
                4. The GUI updates all three TCP hosts and writes a new machines file under out/cluster-config. No OS settings are changed.
                5. In Administrator PowerShell, adjust only the project's scoped firewall rules to the new addresses. Set $local and $peer to the real values first; use the correct trusted network profile.
                Get-NetFirewallRule -DisplayName "CyberShield MPI LAN" | Get-NetFirewallAddressFilter | Set-NetFirewallAddressFilter -LocalAddress $local -RemoteAddress $peer
                On the TCP worker laptop, update its existing CyberShield TCP Workers rule in the same way.
                If rules are missing, create scoped inbound rules only for the required TCP ports: 5001-5003 on the worker; for MPJ 40055,40052,40002 and the configured rank ports (the tested setup used 25000-40000).
                6. Update any temporary hostname mappings to the current peer IP if required. Use a fresh Java hostname check. Do not overwrite unrelated hosts entries or disable the firewall.
                7. Restart workers and MPI daemons on both devices. Check daemon connectivity with Test-NetConnection $peer -Port 40055; a successful check does not verify the full MPI protocol.
                8. Run TCP and physical MPI tests. If cancelled or timed out, inspect remote daemon/process state before another run.
                9. After the demonstration, halt daemons, stop the project workers, remove temporary project firewall rules and restore temporary hosts mappings.
                """);
        add(pages, "Compare / reports", """
                PERFORMANCE COMPARISON
                Configure a common workload, select supported modes, run comparison and inspect correctness before comparing times.
                The existing comparison workspace uses local MPI. Physical MPI measurements are available in Distributed > Performance.
                Computation-only, GPU transfer-inclusive and external process times have different scopes; do not present them as equivalent.
                Export CSV where available. Do not claim speedup without the actual measurements.

                HISTORY AND REPORTS
                Completed supported runs are stored in the history view. Select an entry, inspect its settings and results, and export CSV or save the report.
                Filter by local date, execution or verification. Select a benchmark result row, then Timing trend to compare matching settings.
                Preview shows plain text. Save report offers Markdown and plain text.
                Physical and local MPI use different history labels. Failed or cancelled operations must not be presented as successful evidence.
                """);
        display(owner,pages);
    }
    private static void display(Component owner, JTabbedPane pages) {
        DesktopAppearance.polishTables(pages);
        pages.setPreferredSize(new Dimension(850, 480));
        JOptionPane.showMessageDialog(owner, pages, "CyberShield — operational test guide", JOptionPane.PLAIN_MESSAGE);
    }
    private static void add(JTabbedPane pages, String title, String content) {
        JTextArea text = new JTextArea(content); text.setEditable(false); text.setLineWrap(true); text.setWrapStyleWord(true);
        text.setFont(new Font("Segoe UI", Font.PLAIN, 14)); text.setMargin(new Insets(16, 18, 16, 18)); text.setCaretPosition(0);
        pages.addTab(title, new JScrollPane(text));
    }
}
