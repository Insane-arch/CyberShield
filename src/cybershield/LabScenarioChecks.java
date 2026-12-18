package cybershield;

import java.nio.file.*;
import java.util.*;

public final class LabScenarioChecks {
    static void check(boolean ok){if(!ok) throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        var dir=Files.createTempDirectory("scenarios");
        for(String shape:List.of("Chain","Ring","Star")){
            var graph=LabScenario.template(shape,9);
            var file=dir.resolve(shape);
            graph.save(file);
            check(LabScenario.load(file).equals(graph));
            var parallel=new LabScenario(shape,graph.nodes(),graph.links(),1,0,0,9,LabScenario.Mode.Pooled);
            var result=graph.run();
            check(result.compromised()==9 && result.frames().equals(parallel.run().frames()));
            check(result.frames().getFirst().equals(Set.of(1)));
            var ranking=graph.advise();
            check(ranking.size()==4 && ranking.getFirst().compromised()==1 && ranking.getFirst().cost()==1);
            check(graph.remove(3).nodes().size()==8);
            Files.writeString(file,"\nnode.1=1 1\n",StandardOpenOption.APPEND);
            try{LabScenario.load(file);throw new AssertionError("Duplicate ID");}
            catch(IllegalArgumentException expected){}
            Files.delete(file);
        }
        Files.delete(dir);
        var large=LabScenario.template("Chain",128);
        check(large.run().frames().get(64).size()==65);
        check(large.defence(0,64).run().compromised()==63);
        for(Runnable invalid:List.<Runnable>of(()->large.defence(0,1),()->new LabScenario.Edge(1,1),
                ()->large.graph(large.nodes(),Set.of(new LabScenario.Edge(4,129))),()->LabScenario.template("Star",129))){
            try{invalid.run();throw new AssertionError();}catch(IllegalArgumentException expected){}
        }
        System.out.println("Lab scenario checks passed.");
    }
}
