package cybershield;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HexFormat;
import java.util.List;

public final class ExperimentProvenanceChecks {
    public static void main(String[] args) throws Exception {
        var directory = Files.createTempDirectory("cybershield-provenance-");
        var upper = directory.resolve("Z.class");
        var lower = directory.resolve("a.class");
        var ignored = directory.resolve("README.txt");
        try {
            Files.write(lower, new byte[] {2});
            Files.write(upper, new byte[] {1});
            Files.write(ignored, new byte[] {3});
            var expected = ExperimentEvidence.sha256();
            for (var file : List.of(upper, lower)) {
                expected.update(file.getFileName().toString().getBytes(StandardCharsets.UTF_8));
                expected.update((byte) 0);
                expected.update(ExperimentEvidence.sha256().digest(Files.readAllBytes(file)));
            }
            var recorded = ExperimentProvenance.capture(directory, directory, false);
            if (!recorded.contains("compiledClassCount\t2") || !recorded.contains(
                    "compiledClassesSha256\t" + HexFormat.of().formatHex(expected.digest()))) {
                throw new AssertionError("Class fingerprints must use the serialized, case-sensitive path order.");
            }
        } finally {
            Files.deleteIfExists(ignored);
            Files.deleteIfExists(lower);
            Files.deleteIfExists(upper);
            Files.delete(directory);
        }
        System.out.println("PASS: Class fingerprints use platform-independent path order.");
    }
}
