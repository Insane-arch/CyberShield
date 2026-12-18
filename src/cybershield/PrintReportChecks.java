package cybershield;

import java.nio.file.*;
import java.util.*;

public final class PrintReportChecks {
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("reports");
        var graph=LabScenario.template("Star",7);
        var cases=new LabScenario("<script> &",graph.nodes(),graph.links(),1,0,0,7,LabScenario.Mode.Sequential).advise();
        HistoryExportFile.Content content=out->PrintReport.laboratory(out,cases);
        var html=HistoryExportFile.write(dir.resolve("results.html"),HistoryExportFile.Format.HTML,false,content);
        String text=Files.readString(html);
        if(!text.contains("&lt;script&gt; &amp;")||text.contains("<script>")||!text.contains("1 of 7"))throw new AssertionError();
        var offline = dir.resolve("offline.pdf");
        Files.writeString(offline,text.replace("</body>", "<p>Network ✓</p>".repeat(80)+"</body>"));
        OfflinePdf.convert(offline);
        try (var pdf = new java.io.RandomAccessFile(offline.toFile(),"r")) {
            if (!"%PDF-1.4".equals(pdf.readLine())) throw new AssertionError("PDF signature");
            pdf.seek(pdf.length()-75);
            byte[] bytes = new byte[75];
            pdf.readFully(bytes);
            String tail = new String(bytes,java.nio.charset.StandardCharsets.US_ASCII);
            pdf.seek(Long.parseLong(tail.split("startxref\n")[1].split("\n")[0]));
            if (!"xref".equals(pdf.readLine()) || Integer.parseInt(pdf.readLine().split(" ")[1]) < 9)
                throw new AssertionError("Missing PDF pages");
        }
        System.out.println(offline);
        if(args.length>0){
            var pdf=HistoryExportFile.write(dir.resolve("results.pdf"),HistoryExportFile.Format.PDF,false,content);
            if(Files.size(pdf)<1000)throw new AssertionError();
            System.out.println(pdf+" "+Files.size(pdf)+" bytes");
        }
        System.out.println("Print report checks passed.");
    }
}
