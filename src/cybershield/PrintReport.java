package cybershield;

import java.io.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

final class PrintReport {
    private static String escape(Object value){
        return String.valueOf(value).replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }
    private static void start(Writer out,String title)throws IOException{
        out.write("""
            <!doctype html><html lang="en"><meta charset="utf-8">
            <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'">
            <title>CyberShield report</title><style>
            @page{size:A4 landscape;margin:16mm}body{max-width:1080px;margin:2em auto;padding:0 2em;color:#242426;
            font:14px/1.5 'Segoe UI',sans-serif;background:#faf9f7;overflow-wrap:anywhere}
            h1{font-size:29px;margin:8px 0 20px}h2{margin:24px 0 10px;font-size:18px;break-after:avoid}
            small{letter-spacing:2px;color:#646468}table{width:100%;border-collapse:collapse;font-size:12px}
            td,th{padding:7px;text-align:left;border-bottom:1px solid #dcdad6}th{background:#ecebe8}
            tr{break-inside:avoid}meter{width:45%;margin:0 10px}p{break-inside:avoid}
            @media print{body{padding:0;margin:0;color:#242426;background:white}*{print-color-adjust:exact}}
            </style><body><small>CYBERSHIELD   /   OBSIDIAN 3.0</small>
            """);
        out.write("<h1>"+escape(title)+"</h1>");
    }
    private static void row(Writer out,List<String> fields,String cell)throws IOException{
        out.write("<tr>");
        for(String field:fields)out.write("<"+cell+">"+escape(field)+"</"+cell+">");
        out.write("</tr>");
    }
    static void history(Writer out,HistoryRecord record,HistoryReportOptions options)throws IOException{
        start(out,options.title());
        out.write("<table>");
        for(var pair:HistoryReports.summary(record))row(out,pair,"td");
        if(options.settings())for(var pair:record.settings().entrySet())row(out,List.of(pair.getKey(),pair.getValue()),"td");
        out.write("</table>");
        if(options.resultRows()){
            out.write("<h2>Recorded results</h2><table><thead>");
            row(out,HistoryReports.columns(record),"th");
            out.write("</thead><tbody>");
            for(var values:HistoryReports.rows(record))row(out,values,"td");
            out.write("</tbody></table>");
        }
        out.write("</body></html>");
    }
    static void laboratory(Writer out,List<LabScenario.Result> runs)throws IOException{
        start(out,"Containment experiments");
        out.write("<p>Lower compromised share indicates better containment. Each isolation or protection counts as one intervention. "
                +"Step times exclude setup and replay. Compare strategies only on identical graphs, sources and step limits.</p>");
        for(var r:runs){
            var s=r.scenario();
            out.write("<h2>"+escape(s.name())+" &nbsp; / &nbsp; "+escape(s.strategy())+"</h2>");
            out.write("<p>"+r.completed()+" · "+s.mode()+" · Source "+s.source()+" · "+(r.frames().size()-1)
                    +" of "+s.steps()+" steps · Cost "+r.cost()+" · "+String.format(Locale.ROOT,"%.4f",r.nanos()/1e6)+" ms</p>");
            out.write("<p>Compromised <meter min='0' max='"+s.nodes().size()+"' value='"+r.compromised()+"'></meter>"
                    +r.compromised()+" of "+s.nodes().size()+" · "+r.healthy()+" healthy</p>");
            out.write("<p>Undirected links &nbsp; "+escape(s.links())+"</p>");
            out.write("<p>Affected by step, starting at step zero &nbsp; "+r.frames().stream().map(Set::size).toList()+"</p>");
        }
        out.write("</body></html>");
    }

    static void convert(Path target)throws IOException{
        Path browser=null;
        for(String key:List.of("ProgramFiles(x86)","ProgramFiles")){
            if(System.getenv(key)==null)continue;
            for(String path:List.of("Microsoft/Edge/Application/msedge.exe","Google/Chrome/Application/chrome.exe")){
                var exe=Path.of(System.getenv(key),path);
                if(Files.isRegularFile(exe))browser=exe;
            }
        }
        if(browser==null || Boolean.getBoolean("cybershield.offlinePdf")) { OfflinePdf.convert(target); return; }
        Path folder=Files.createTempDirectory("cybershield-print-");
        try{
            Path page=folder.resolve("report.html"),pdf=folder.resolve("report.pdf");
            Files.copy(target,page);
            new NativeProcessExecutor().executeChecked(List.of(browser.toString(),"--headless","--disable-gpu",
                    "--disable-background-networking","--disable-extensions","--no-first-run","--no-pdf-header-footer",
                    "--user-data-dir="+folder.resolve("profile"),"--print-to-pdf="+pdf,page.toUri().toASCIIString()),folder,Duration.ofSeconds(45));
            try(var in=Files.newInputStream(pdf)){
                if(!Arrays.equals(in.readNBytes(5),new byte[]{37,80,68,70,45}))throw new IOException("Invalid PDF response.");
            }
            Files.copy(pdf,target,StandardCopyOption.REPLACE_EXISTING);
        }catch(IOException failed){
            // Headless browsers can exit successfully without producing a file.
            Path original=folder.resolve("report.html");
            if (!Files.isRegularFile(original)) throw failed;
            try {
                OfflinePdf.convert(original);
                Files.copy(original,target,StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException fallback) {
                fallback.addSuppressed(failed);
                throw fallback;
            }
        }catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IOException("Print interrupted.",ex);}
        finally{
            try(var files=Files.walk(folder)){
                for(var file:files.sorted(Comparator.reverseOrder()).toList()) {
                    try { Files.deleteIfExists(file); }
                    catch (IOException busy) { file.toFile().deleteOnExit(); }
                }
            }
        }
    }
}
