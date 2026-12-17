package cybershield;

import java.util.*;

public final class ExecutionAdvisorChecks {
    public static void main(String[] args) throws Exception {
        var load=new ComparisonWorkload(CpuWorkload.Topology.RING,12,6,2);
        var modes=EnumSet.of(ComparisonMode.SEQUENTIAL_CPU,ComparisonMode.THREAD_POOL_CPU);
        var request=new ComparisonRequest(load,modes,2,128,null,false,null);
        var run=new ComparisonService(ProjectPaths::discover).run(request,ignored->{});
        var record=HistoryCapture.comparison(run);
        if(!ExecutionAdvisor.rank(request,List.of(record),modes).contains("Try "))throw new AssertionError();
        var changed=new ComparisonRequest(load,modes,3,128,null,false,null);
        if(ExecutionAdvisor.rank(changed,List.of(record),modes).contains("Try "))throw new AssertionError();
        if(ExecutionAdvisor.rank(request,List.of(record),Set.of(ComparisonMode.SEQUENTIAL_CPU)).contains("Try "))throw new AssertionError();
        System.out.println("Execution advisor checks passed.");
    }
}
