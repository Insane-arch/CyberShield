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
        Files.delete(file);
        Files.delete(root);
        System.out.println("Portable preference checks passed");
    }
}
