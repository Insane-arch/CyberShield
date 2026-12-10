package cybershield;

import java.nio.file.*;
import java.util.Comparator;

/** Fast local checks for IPv4 validation and generated MPI configuration. */
public final class DesktopNetworkChecks {
    private DesktopNetworkChecks() {}
    public static void main(String[] args) throws Exception {
        require(DesktopNetwork.ipv4(" 172.20.10.2 ").equals("172.20.10.2"),"IPv4 normalization");
        for(String bad:new String[]{"", "127.0.0.1", "0.0.0.0", "256.1.1.1", "169.254.1.1", "224.0.0.1", "1.2.3", "1.2.3.x"}) {
            try { DesktopNetwork.ipv4(bad); throw new AssertionError("Accepted: "+bad); }
            catch(IllegalArgumentException expected) { }
        }
        Path root=Files.createTempDirectory("cybershield-network-check-");
        try {
            var addresses=DesktopNetwork.addresses();
            if(addresses.isEmpty()) {
                System.out.println("SKIP profile file checks: no active LAN IPv4 adapter.");
            } else {
                String local=addresses.getFirst().ip();
                String peer=local.equals("192.0.2.1")?"192.0.2.2":"192.0.2.1";
                var profile=DesktopNetwork.saveProfile(root,local,peer);
                require(Files.readAllLines(profile.machines()).equals(java.util.List.of(local,peer)),"Machines file content");
                require(profile.machines().startsWith(root.resolve("out/cluster-config")),"Generated profile is local output");
                var second=DesktopNetwork.saveProfile(root,local,peer);
                require(!profile.machines().equals(second.machines()),"Existing profile not overwritten");
                try { DesktopNetwork.saveProfile(root,local,local); throw new AssertionError("Accepted duplicate address"); }
                catch(IllegalArgumentException expected) { }
                System.out.println("PASS: generated profile and duplicate address rejection");
            }
        } finally { try(var files=Files.walk(root)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);} }
        System.out.println("NETWORK SETTINGS CHECKS: PASS");
    }
    private static void require(boolean result,String description){if(!result)throw new AssertionError(description);}
}
