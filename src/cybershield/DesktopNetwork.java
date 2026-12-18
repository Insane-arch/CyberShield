package cybershield;

import java.awt.*;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Local network profile editor; never changes operating-system configuration. */
final class DesktopNetwork {
    private DesktopNetwork() {}
    record Address(String ip, String adapter) {
        @Override public String toString() { return ip + "  |  " + adapter; }
    }
    record Profile(String local, String peer, Path machines) {}

    static List<Address> addresses() throws SocketException {
        var result = new ArrayList<Address>();
        var adapters = NetworkInterface.getNetworkInterfaces();
        if (adapters == null) return result;
        for (var adapter : Collections.list(adapters)) {
            if (!adapter.isUp() || adapter.isLoopback()) continue;
            for (var address : Collections.list(adapter.getInetAddresses())) {
                if (address instanceof Inet4Address && !address.isLinkLocalAddress()
                        && !address.isLoopbackAddress() && !address.isAnyLocalAddress())
                    result.add(new Address(address.getHostAddress(), adapter.getDisplayName()));
            }
        }
        result.sort(Comparator.comparingInt(a -> {
            String name = a.adapter().toLowerCase(Locale.ROOT);
            if (name.contains("vmware") || name.contains("virtual") || name.contains("vethernet")) return 2;
            return name.contains("wi-fi") || name.contains("wireless") || name.contains("ethernet") ? 0 : 1;
        }));
        return List.copyOf(result);
    }

    static String ipv4(String text) {
        String value = text.strip(); String[] parts = value.split("\\.", -1);
        if (parts.length != 4) throw new IllegalArgumentException("Enter four IPv4 octets, for example 192.168.1.5.");
        int[] octets = new int[4];
        for (int i=0; i<4; i++) {
            if (!parts[i].matches("[0-9]{1,3}")) throw new IllegalArgumentException("Invalid IPv4 address.");
            octets[i] = Integer.parseInt(parts[i]);
            if (octets[i] > 255) throw new IllegalArgumentException("IPv4 octets must be between 0 and 255.");
        }
        if (octets[0] == 0 || octets[0] == 127 || octets[0] >= 224 || (octets[0] == 169 && octets[1] == 254))
            throw new IllegalArgumentException("Choose a usable LAN unicast address, not loopback or link-local.");
        return octets[0]+"."+octets[1]+"."+octets[2]+"."+octets[3];
    }

    static Profile saveProfile(Path root, String local, String peer) throws IOException {
        local = ipv4(local); peer = ipv4(peer);
        if (local.equals(peer)) throw new IllegalArgumentException("Both devices must have different IPv4 addresses.");
        String selected = local;
        if (addresses().stream().noneMatch(a -> a.ip().equals(selected)))
            throw new IllegalArgumentException("The selected local IP is no longer active. Refresh network setup.");
        Path directory = (Distribution.BUNDLED ? Distribution.DATA : root).toAbsolutePath().normalize().resolve("out").resolve("cluster-config");
        Files.createDirectories(directory);
        Path file = Files.createTempFile(directory, "machines-", ".txt");
        Files.writeString(file, local + "\n" + peer + "\n", StandardCharsets.US_ASCII);
        return new Profile(local, peer, file);
    }

    static Profile choose(Component parent, Path root, String previousPeer) {
        JComboBox<Address> local = new JComboBox<>();
        JTextField peer = new JTextField(previousPeer == null || previousPeer.equals("127.0.0.1") ? "" : previousPeer, 18);
        JLabel error = new JLabel(" "); error.setForeground(DesktopAppearance.ERROR);
        JButton refreshButton = new JButton("Refresh adapters");
        refreshButton.addActionListener(event -> {
            refreshButton.setEnabled(false);
            local.setEnabled(false);
            Address previous = (Address) local.getSelectedItem();
            error.setText("Reading adapters…");
            new SwingWorker<List<Address>, Void>() {
                @Override protected List<Address> doInBackground() throws SocketException {
                    return addresses();
                }

                @Override protected void done() {
                    try {
                        List<Address> active = get();
                        local.setModel(new DefaultComboBoxModel<>(active.toArray(Address[]::new)));
                        if (previous != null) {
                            active.stream().filter(address -> address.ip().equals(previous.ip())).findFirst()
                                    .ifPresent(local::setSelectedItem);
                        }
                        error.setText(active.isEmpty() ? "No active LAN IPv4 address found." : " ");
                    } catch (java.util.concurrent.ExecutionException failure) {
                        local.removeAllItems();
                        error.setText("Cannot inspect adapters: " + failure.getCause().getMessage());
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        error.setText("Adapter refresh interrupted.");
                    } finally {
                        local.setEnabled(true);
                        refreshButton.setEnabled(true);
                    }
                }
            }.execute();
        });
        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        JLabel localLabel = new JLabel("Local IPv4 address and adapter");
        localLabel.setLabelFor(local);
        JLabel peerLabel = new JLabel("Peer IPv4 address");
        peerLabel.setLabelFor(peer);
        form.add(localLabel);
        form.add(local);
        form.add(refreshButton);
        form.add(peerLabel);
        form.add(peer);
        JTextArea note = new JTextArea("Apply sets all three TCP hosts to the peer address and prepares a two-rank MPI machines file. Use an authorized LAN. See F1 for worker setup.", 4, 44);
        note.setWrapStyleWord(true); note.setLineWrap(true); note.setEditable(false); note.setOpaque(false);
        form.add(note);
        form.add(error);
        for (Component child : form.getComponents()) ((JComponent) child).setAlignmentX(Component.LEFT_ALIGNMENT);
        DesktopAppearance.polishTables(form);
        refreshButton.doClick(0);
        for (;;) {
            int result = JOptionPane.showConfirmDialog(parent, form, "Update network endpoints", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) return null;
            try {
                if (!local.isEnabled()) continue;
                Address selected = (Address)local.getSelectedItem();
                if (selected == null) throw new IllegalArgumentException("Select an active local adapter.");
                return saveProfile(root, selected.ip(), peer.getText());
            } catch (IOException | IllegalArgumentException failure) { error.setText(failure.getMessage()); }
        }
    }

    static Path preferredBackend(Path root) {
        if (Distribution.BUNDLED) {
            Path core = Distribution.RESOURCES.resolve("backend/out");
            return isBackend(core) ? core : null;
        }
        Path preferred = DesktopPreferences.backendDirectory();
        return preferred == null ? findBackend(root) : preferred;
    }

    static Path findBackend(Path root) {
        Path integrated = root.resolve("backend").resolve("out");
        if (isBackend(integrated)) return integrated;
        Path sibling = root.resolveSibling("CyberShield").resolve("out");
        if (!root.toAbsolutePath().normalize().resolve("out").equals(sibling.toAbsolutePath().normalize()) && isBackend(sibling)) return sibling;
        Path out = root.resolve("out");
        if (!Files.isDirectory(out)) return null;
        try (var dirs = Files.list(out)) {
            return dirs.filter(Files::isDirectory).filter(p -> p.getFileName().toString().startsWith("collaborator-"))
                    .map(p -> p.resolve("out")).filter(DesktopNetwork::isBackend)
                    .sorted(Comparator.comparing((Path p) -> Files.isRegularFile(p.resolve("mpi/cybershieldmpi/BatchSimulation.class"))).reversed()
                            .thenComparing(Path::toString)).findFirst().orElse(null);
        } catch (IOException e) { return null; }
    }
    static boolean isBackend(Path p) {
        return Files.isRegularFile(p.resolve("cybershield/WorkerServer.class")) && Files.isRegularFile(p.resolve("cybershield/MultiWorkerCoordinator.class"));
    }
}
