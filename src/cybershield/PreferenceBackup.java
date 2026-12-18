package cybershield;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.*;
import javax.swing.*;

final class PreferenceBackup {
    private static final Map<String,String> DEFAULTS=Map.of("dark","true","compact","false",
            "reducedMotion","false","connect","5000","read","10000","backendDirectory","","mpjHome","","developerProject","");
    private static Properties snapshot(Preferences prefs){
        var data=new Properties();
        DEFAULTS.forEach((key,value)->data.setProperty(key,prefs.get(key,value)));
        return data;
    }
    static void save(Preferences prefs,Path file)throws IOException{
        try(var out=Files.newOutputStream(file,StandardOpenOption.CREATE_NEW)){
            snapshot(prefs).store(out,"CyberShield 3.0 settings");
        }
    }
    static Properties read(Path file)throws IOException{
        var data=new Properties();
        try(var in=Files.newInputStream(file)){
            byte[] bytes=in.readNBytes(65537);
            if(bytes.length>65536)throw new IOException("Backup exceeds 64 KiB.");
            data.load(new ByteArrayInputStream(bytes));
        }
        if(!data.keySet().equals(DEFAULTS.keySet()))throw new IOException("Choose a CyberShield 3.0 settings backup.");
        for(String key:List.of("dark","compact","reducedMotion"))
            if(!Set.of("true","false").contains(data.getProperty(key)))throw new IOException("Invalid "+key);
        for(String key:List.of("connect","read")){
            int ms=Integer.parseInt(data.getProperty(key));
            if(ms<1 || ms>3600000)throw new IOException("Invalid timeout.");
        }
        for(String key:List.of("backendDirectory","mpjHome","developerProject")){
            String value=data.getProperty(key);
            if(!value.isBlank() && (value.length()>Preferences.MAX_VALUE_LENGTH || !Path.of(value).isAbsolute()))
                throw new IOException("Invalid path for "+key);
        }
        return data;
    }
    static void apply(Preferences prefs,Properties data)throws BackingStoreException{
        var before=snapshot(prefs);
        try{
            data.forEach((k,v)->prefs.put(k.toString(),v.toString()));
            prefs.flush();
        }catch(BackingStoreException|RuntimeException failure){
            before.forEach((k,v)->prefs.put(k.toString(),v.toString()));
            prefs.flush();
            throw failure;
        }
    }
    static void install(JFrame frame,JMenu tools){
        for(boolean backup:new boolean[]{true,false}){
            var item=new JMenuItem(backup?"Back up settings…":"Restore settings backup…");
            item.addActionListener(e->{
                var chooser=new JFileChooser();
                chooser.setSelectedFile(new File("cybershield.properties"));
                if((backup?chooser.showSaveDialog(frame):chooser.showOpenDialog(frame))!=JFileChooser.APPROVE_OPTION)return;
                try{
                    var prefs=Preferences.userNodeForPackage(DesktopPreferences.class);
                    var file=chooser.getSelectedFile().toPath();
                    if(backup)save(prefs,file);
                    else{
                        var data=read(file);
                        var warning=new JTextArea("Restore only trusted files. These paths can supply executable code.\n\n"
                                +"Backend   "+data.getProperty("backendDirectory")+"\nMPJ   "+data.getProperty("mpjHome")
                                +"\nProject   "+data.getProperty("developerProject"),7,55);
                        warning.setEditable(false);
                        if(JOptionPane.showConfirmDialog(frame,new JScrollPane(warning),"Restore on next launch?",
                                JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
                        apply(prefs,data);
                    }
                    JOptionPane.showMessageDialog(frame,backup?"Settings backed up.":"Restart CyberShield to use the restored settings.");
                }catch(Exception failure){JOptionPane.showMessageDialog(frame,"Settings operation failed. "+failure.getMessage());}
            });
            tools.add(item);
        }
    }
}
