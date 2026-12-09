package cybershield;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/** Reads each archive artifact once so its fingerprint covers the bytes that were compared. */
final class ExperimentEvidence {
    private static final int MAX_FILE_BYTES = 65_536;
    private static final String INTEGRITY = "integrity.tsv";
    static final String EXECUTION = "execution.tsv";
    static final String CURRENT_EXECUTION_SCHEMA = "schema\tCYBERSHIELD_EXECUTION_V2";
    private static final String LEGACY_EXECUTION_SCHEMA = "schema\tCYBERSHIELD_EXECUTION_V1";

    private final Path directory;
    private final Map<String, byte[]> artifacts = new HashMap<>();

    ExperimentEvidence(Path directory) {
        this.directory = directory;
    }

    String text(String name) throws IOException {
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes(name))).toString();
    }

    List<String> lines(String name) throws IOException {
        return text(name).lines().toList();
    }

    void publish(ExperimentManifest manifest) throws IOException {
        var rows = inventory(manifest);
        Path temporary = Files.createTempFile(directory, ".integrity-", ".tmp");
        try {
            Files.write(temporary, rows);
            Files.move(temporary, directory.resolve(INTEGRITY));
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    void verify(ExperimentManifest manifest) throws IOException {
        String schema = lines(EXECUTION).stream().findFirst().orElse("");
        if (LEGACY_EXECUTION_SCHEMA.equals(schema)
                && Files.notExists(directory.resolve(INTEGRITY), LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        if (!CURRENT_EXECUTION_SCHEMA.equals(schema)) {
            throw new IOException("Archive has an unsupported " + EXECUTION + " schema.");
        }
        var recorded = lines(INTEGRITY);
        var observed = inventory(manifest);
        if (recorded.size() != observed.size() || !recorded.getFirst().equals(observed.getFirst())) {
            throw new IOException("Archive integrity record does not match the experiment identity or artifact count.");
        }
        for (int index = 1; index < observed.size(); index++) {
            if (!recorded.get(index).equals(observed.get(index))) {
                String artifact = observed.get(index).split("\t", 2)[0];
                throw new IOException("Archive fingerprint mismatch for " + artifact + ".");
            }
        }
    }

    private List<String> inventory(ExperimentManifest manifest) throws IOException {
        var fileNames = new ArrayList<>(List.of(ExperimentArchive.ARCHIVED_MANIFEST, EXECUTION,
                ExperimentArchive.COMMANDS, ExperimentArchive.JOURNAL));
        for (var entry : manifest.cases()) {
            fileNames.add(ExperimentArchive.csvName(entry));
        }
        var rows = new ArrayList<String>(fileNames.size() + 1);
        rows.add("CYBERSHIELD_EVIDENCE_V1\t" + manifest.id());
        var digest = sha256();
        for (String file : fileNames) {
            rows.add(file + "\t" + HexFormat.of().formatHex(digest.digest(bytes(file))));
        }
        return rows;
    }

    private byte[] bytes(String name) throws IOException {
        byte[] cached = artifacts.get(name);
        if (cached != null) {
            return cached;
        }
        Path file = directory.resolve(name);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Archive file is missing or not regular: " + name);
        }
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] data = input.readNBytes(MAX_FILE_BYTES + 1);
            if (data.length > MAX_FILE_BYTES) {
                throw new IOException("Archive file exceeds the size limit: " + name);
            }
            artifacts.put(name, data);
            return data;
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is required by the Java platform.", failure);
        }
    }
}
