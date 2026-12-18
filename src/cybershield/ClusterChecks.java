package cybershield;

import java.net.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

public final class ClusterChecks {
    public static void main(String[] args)throws Exception{
        int task,health;
        try(var first=new ServerSocket(0);var second=new ServerSocket(0)){
            task=first.getLocalPort();health=second.getLocalPort();
        }
        Process worker=CyberShieldWorker.launch(Path.of(args[0]),"127.0.0.1",task,health);
        try{
            for(int i=0;i<50;i++){
                if(!worker.isAlive())throw new AssertionError("Worker exited");
                try{
                    if(!ClusterDashboard.check("127.0.0.1",health,1000).equals("Ready"))throw new AssertionError();
                    break;
                }catch(ConnectException waiting){if(i==49)throw waiting;Thread.sleep(100);}
            }
            if(!ClusterDashboard.check("127.0.0.1",health,1000).equals("Ready"))throw new AssertionError();
        }finally{
            worker.destroy();
            if(!worker.waitFor(3,TimeUnit.SECONDS))worker.destroyForcibly().waitFor();
        }
        try{ClusterDashboard.check("127.0.0.1",health,500);throw new AssertionError();}
        catch(java.io.IOException expected){}
        System.out.println("Dedicated health checks and worker cleanup passed.");
    }
}
