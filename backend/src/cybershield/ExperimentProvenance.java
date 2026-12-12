package cybershield;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;

/** Captures checkout and runnable artifact identities independently. */
final class ExperimentProvenance {
    private ExperimentProvenance() {
    }

    static List<String> capture(Path root, Path classes, boolean usesMpj) throws IOException, InterruptedException {
        var rows = new ArrayList<String>();
        rows.add("checkoutRevision\t" + revision(root));
        String status = git(root, "status", "--porcelain=v1", "--untracked-files=normal");
        rows.add("checkoutState\t" + (status == null ? "unknown" : status.isEmpty() ? "clean" : "dirty"));
        try (var paths = Files.walk(classes)) {
            var files = paths.filter(path -> path.toString().endsWith(".class") && Files.isRegularFile(path))
                    .sorted(Comparator.comparing(path -> artifactName(classes, path))).toList();
            var bundle = ExperimentEvidence.sha256();
            for (Path file : files) {
                String relative = artifactName(classes, file);
                bundle.update(relative.getBytes(StandardCharsets.UTF_8));
                bundle.update((byte) 0);
                bundle.update(digest(file));
            }
            rows.add("compiledClassCount\t" + files.size());
            rows.add("compiledClassesSha256\t" + HexFormat.of().formatHex(bundle.digest()));
        }
        if (usesMpj) {
            rows.add("mpjDevice\tmulticore");
            String home = System.getenv("MPJ_HOME");
            Path library = home == null || home.isBlank() ? null : Path.of(home).resolve("lib");
            rows.add("mpjStarterSha256\t" + artifact(library, "starter.jar"));
            rows.add("mpjLibrarySha256\t" + artifact(library, "mpj.jar"));
            rows.add("mpjImplementationVersion\t" + version(library));
        }
        return List.copyOf(rows);
    }

    private static String artifactName(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    static String revision(Path root) throws InterruptedException {
        String value = git(root, "rev-parse", "--verify", "HEAD");
        return value != null && value.strip().matches("[a-f0-9]{40}|[a-f0-9]{64}") ? value.strip() : "unknown";
    }

    private static String git(Path root, String... args) throws InterruptedException {
        Process process = null;
        Path scratch = null;
        try {
            scratch = Files.createTempFile("cybershield-git-", ".txt");
            var command = new ArrayList<>(List.of("git"));
            command.addAll(List.of(args));
            process = new ProcessBuilder(command).directory(root.toFile())
                    .redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(scratch.toFile()).start();
            if (process.waitFor(2, TimeUnit.SECONDS) && process.exitValue() == 0) {
                try (var input = Files.newInputStream(scratch)) {
                    return new String(input.readNBytes(100), StandardCharsets.UTF_8);
                }
            }
        } catch (IOException ignored) {
            // Git metadata is optional in exported source trees.
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
            if (scratch != null) {
                try {
                    Files.deleteIfExists(scratch);
                } catch (IOException failure) {
                    scratch.toFile().deleteOnExit();
                }
            }
        }
        return null;
    }

    private static byte[] digest(Path file) throws IOException {
        var digest = ExperimentEvidence.sha256();
        try (var input = new java.security.DigestInputStream(Files.newInputStream(file), digest)) {
            input.transferTo(java.io.OutputStream.nullOutputStream());
        }
        return digest.digest();
    }

    private static String artifact(Path library, String name) throws IOException {
        Path path = library == null ? null : library.resolve(name);
        return path == null || !Files.isRegularFile(path) ? "unavailable" : HexFormat.of().formatHex(digest(path));
    }

    private static String version(Path library) {
        if (library != null) {
            try (var jar = new JarFile(library.resolve("mpj.jar").toFile())) {
                var manifest = jar.getManifest();
                String value = manifest == null ? null : manifest.getMainAttributes().getValue("Implementation-Version");
                if (value != null && value.matches("[A-Za-z0-9._+-]{1,80}")) {
                    return value;
                }
            } catch (IOException ignored) {
                // The launcher reports missing or unreadable runtime files per case.
            }
        }
        return "unavailable";
    }
}
