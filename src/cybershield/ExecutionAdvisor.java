package cybershield;

import java.nio.file.Files;
import java.util.*;

final class ExecutionAdvisor {
    static String advise(ComparisonRequest request, HistoryStore store) throws Exception {
        var modes=EnumSet.copyOf(request.modes());
        StringBuilder info=new StringBuilder();
        var w=request.workload();
        info.append(w.topology()+"   /   "+w.computers()+" computers   /   "+w.steps()+" steps   /   "+w.tasks()+" tasks\n");
        info.append(Runtime.getRuntime().availableProcessors()+" logical CPUs. Only selected modes with matching verified timings are ranked.\n\n");
        for(var mode:ComparisonMode.values()){
            var reason=mode.incompatibility(w);
            String readiness=reason.orElse("Select to include");
            if(modes.contains(mode)){
                try {
                    readiness=switch(mode){
                        case CUDA_GPU -> {
                            var paths=ProjectPaths.discover();
                            if(!Files.isRegularFile(paths.getCudaContainmentExecutable())
                                    || !new CudaDeviceInfoService(paths).retrieve().isReady())
                                throw new IllegalArgumentException("Build CUDA and check the device.");
                            yield "Device detected";
                        }
                        case TCP_WORKERS -> {
                            if(!DesktopNetwork.isBackend(request.tcp().classes())) throw new IllegalArgumentException("Check compiled classes.");
                            if(!request.manageWorkers()) throw new IllegalArgumentException("Remote availability unverified. Check worker health first.");
                            yield "Managed loopback classes found";
                        }
                        case MPI_RANKS -> {
                            MpjEnvironment.preferred();
                            if(!DesktopNetwork.isBackend(request.mpi().classes())) throw new IllegalArgumentException("Check backend classes.");
                            yield "Local runtime and classes found";
                        }
                        default -> "Local Java";
                    };
                } catch(IllegalStateException|IllegalArgumentException invalid){modes.remove(mode);readiness=invalid.getMessage();}
            }
            info.append(mode+"   /   "+readiness+"\n");
        }
        return info+"\n"+rank(request,store.load().records(),modes);
    }

    static String rank(ComparisonRequest request,List<HistoryRecord> records,Set<ComparisonMode> available){
        var expected=HistoryCapture.comparisonSettings(request);
        var result=new StringBuilder();
        for(var scope:List.of(ComparisonTiming.COMPUTE,ComparisonTiming.PROCESS)){
            for(var run:records){
                if(run.kind()!=HistoryRecord.Kind.COMPARISON || !run.settings().entrySet().containsAll(expected.entrySet()))continue;
                var rows=run.benchmark().rows().stream().filter(row->row.elapsedNanos()!=null
                        && row.scope().equals(scope.toString()) && available.stream().anyMatch(m->m.toString().equals(row.mode()))
                        && Arrays.stream(ComparisonCorrectness.Level.values()).anyMatch(level->
                            level!=ComparisonCorrectness.Level.MISMATCH && level.toString().equals(row.verification())))
                        .sorted(Comparator.comparingLong(RecordedBenchmark.Row::elapsedNanos)).toList();
                if(rows.size()<2 || rows.stream().noneMatch(r->r.mode().equals(ComparisonMode.SEQUENTIAL_CPU.toString())))continue;
                var best=rows.getFirst();
                result.append(scope+"   /   Try "+best.mode()+"\n");
                for(var row:rows)result.append(String.format(Locale.ROOT,"    %s   %.4f ms%n",row.mode(),row.elapsedNanos()/1e6));
                result.append("Latest comparable run: "+run.completedAt()+"\n");
                break;
            }
        }
        if(result.isEmpty())result.append("Start with Sequential CPU. Run a comparison to collect matching verified evidence.\n");
        return result+"Compute excludes transfers. Process time includes launch. No speedup is guaranteed.";
    }
}
