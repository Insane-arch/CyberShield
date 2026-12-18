package cybershield;

import java.nio.file.Files;
final class DistributionChecks {
    public static void main(String[] args) throws Exception {
        var root = Files.createTempDirectory("portable folder ");
        var file = root.resolve("preferences.properties");
        var prefs = new Distribution.Portable(file);
        prefs.putBoolean("dark", false);
        prefs.put("name", "São Paulo");
        var restored = new Distribution.Portable(file);
        if (restored.getBoolean("dark", true) || !"São Paulo".equals(restored.get("name","")))
            throw new AssertionError("Preference round trip");
        restored.remove("name");
        if (new Distribution.Portable(file).get("name",null) != null) throw new AssertionError();
        var manifest = root.resolve("SHA256SUMS.txt");
        Files.writeString(file, "abc");
        Files.writeString(manifest, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad  " + file.getFileName());
        if (!DependencyDiagnostics.integrity(root).endsWith(" application files verified")) throw new AssertionError();
        Files.writeString(file, "changed");
        if (!DependencyDiagnostics.integrity(root).contains("changed")) throw new AssertionError();
        Files.delete(file);
        if (!DependencyDiagnostics.integrity(root).contains("missing")) throw new AssertionError();
        Files.delete(manifest);
        Files.delete(root);
        System.out.println("Portable preference checks passed");
    }
}
