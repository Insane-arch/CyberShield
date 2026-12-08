package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class CudaBenchmarkTrialCsvChecks {
    private static final String HEADER =
            "Configuration,Computers,Steps,BlockSize,Trial,CpuMs,GpuSpreadMs,GpuTotalMs,Speedup,Correctness";
    private static final String FIRST = "1,129,128,64,1,0.062500,0.125000,0.250000,0.2500,PASS";
    private static final String SECOND = "2,129,128,32,1,0.125000,0.250000,0.500000,0.2500,PASS";

    private CudaBenchmarkTrialCsvChecks() {}

    public static void main(String[] args) throws Exception {
        Path csv = Files.createTempFile("cybershield-trial-checks-", ".csv");
        try {
            checkReader(csv);
            checkTrialSchema(csv);
        } finally {
            Files.delete(csv);
        }
        if (List.of(args).contains("--native")) {
            checkNativeTrialCsv();
        }
        System.out.println("CUDA trial CSV checks passed.");
    }

    private static void checkReader(Path path) throws IOException {
        Files.writeString(path, "\ufeffOne,Two,Three\r\n\"x,y\",\"x\"\"y\",\r\n\"a\r\nb\",last,");
        require(CsvReader.read(path).equals(List.of(List.of("One", "Two", "Three"),
                List.of("x,y", "x\"y", ""), List.of("a\r\nb", "last", ""))), "quoted UTF-8 input");
        for (String invalid : List.of("\"unfinished", "abc\"def", "\"abc\" def")) {
            Files.writeString(path, invalid);
            try {
                CsvReader.read(path);
                throw new AssertionError("Accepted malformed quoted field: " + invalid);
            } catch (IOException expected) {
                require(expected.getMessage().contains("record 1"), "reported malformed record");
            }
        }
    }

    private static void checkTrialSchema(Path path) throws IOException {
        Files.writeString(path, HEADER + "\n" + FIRST + "\n" + SECOND);
        var rows = CudaBenchmarkTrialCsv.read(path);
        require(rows.size() == 2 && rows.get(1).configurationId() == 2
                && rows.get(0).gpuSpreadMilliseconds() == 0.125 && rows.get(1).workload().blockSize() == 32,
                "validated repeated network sizes in separate configurations");

        rejects(path, "Wrong,Header\n" + FIRST, "header");
        rejects(path, HEADER + "\n" + FIRST + ",extra", "columns");
        rejects(path, HEADER + "\n" + FIRST + "\n" + FIRST, "Duplicate");
        rejects(path, HEADER + "\n" + FIRST + "\n" + SECOND.replace("2,129", "1,129"), "Conflicting");
        rejects(path, HEADER + "\n" + FIRST.replace(",128,", ",127,"), "propagation budget");
        rejects(path, HEADER + "\n" + FIRST.replace(",1,0.062", ",0,0.062"), "trial number");
        rejects(path, HEADER + "\n" + FIRST.replace("0.062500", "NaN"), "finite");
        rejects(path, HEADER + "\n" + FIRST.replace("0.125000", "1.125000"), "exceeds");
        rejects(path, HEADER + "\n" + FIRST.replace("PASS", "FAIL"), "correctness");
    }

    private static void checkNativeTrialCsv() throws Exception {
        Path directory = Files.createTempDirectory("cybershield-native-trial-checks-");
        Path csv = directory.resolve("measured trial.csv");
        try {
            var config = new CudaBenchmarkConfig(3, 32, 0, 1, Optional.of(csv), Optional.empty());
            new CudaBenchmarkService(ProjectPaths.discover()).run(config, null);
            var rows = CudaBenchmarkTrialCsv.read(csv);
            require(rows.size() == 1 && rows.get(0).trialNumber() == 1
                    && rows.get(0).workload().equals(new CudaSimulationConfig(3, 2, 32)),
                    "native CSV round trip");
        } finally {
            Files.deleteIfExists(csv);
            Files.delete(directory);
        }
    }

    private static void rejects(Path path, String contents, String reason) throws IOException {
        Files.writeString(path, contents);
        try {
            CudaBenchmarkTrialCsv.read(path);
        } catch (IOException expected) {
            require(expected.getMessage().contains(reason), "diagnostic for " + reason);
            return;
        }
        throw new AssertionError("Accepted invalid trial export: " + reason);
    }

    private static void require(boolean valid, String label) {
        if (!valid) {
            throw new AssertionError(label);
        }
    }
}
