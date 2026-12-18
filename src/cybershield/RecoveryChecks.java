package cybershield;

import java.nio.file.*;
import java.util.prefs.Preferences;

public final class RecoveryChecks {
    public static void main(String[] args)throws Exception{
        var prefs=Preferences.userRoot().node("CyberShieldChecks/"+java.util.UUID.randomUUID());
        var file=Files.createTempDirectory("settings").resolve("saved.properties");
        try{
            prefs.putInt("connect",1750);
            PreferenceBackup.save(prefs,file);
            prefs.putInt("connect",333);
            PreferenceBackup.apply(prefs,PreferenceBackup.read(file));
            if(prefs.getInt("connect",-1)!=1750)throw new AssertionError();
            Files.writeString(file,"\nconnect=-4\n",StandardOpenOption.APPEND);
            try{PreferenceBackup.read(file);throw new AssertionError();}
            catch(java.io.IOException expected){}
            var sample=ResourceMonitor.sample();
            if(sample.length!=6 || Long.parseLong(sample[2])<0)throw new AssertionError();
            System.out.println("Restore, invalid backup and telemetry passed. "+String.join(" | ",sample));
        }finally{prefs.removeNode();Files.deleteIfExists(file);Files.deleteIfExists(file.getParent());}
    }
}
