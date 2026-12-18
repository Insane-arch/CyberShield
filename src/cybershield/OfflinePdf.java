package cybershield;

import java.awt.*;
import java.awt.font.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.AttributedString;
import java.util.*;
import javax.imageio.ImageIO;

/** Browser-free fallback for the limited, escaped markup written by PrintReport.
 * Render one page at a time with Windows fonts. No font files are embedded. */
final class OfflinePdf {
    private final RandomAccessFile file;
    private final ArrayList<Long> offsets = new ArrayList<>();
    private final BufferedImage page = new BufferedImage(1684,1190,BufferedImage.TYPE_INT_RGB);
    private final Graphics2D graphics = page.createGraphics();
    private int count, y;

    static void convert(Path target) throws IOException {
        String html = Files.readString(target);
        int body = html.indexOf("<body>");
        if (body < 0) throw new IOException("Missing report content.");
        try (var out = new RandomAccessFile(target.toFile(),"rw")) {
            var pdf = new OfflinePdf(out);
            try { pdf.render(html.substring(body+6)); }
            finally { pdf.graphics.dispose(); }
        }
    }

    private OfflinePdf(RandomAccessFile out) throws IOException {
        file = out;
        file.setLength(0);
        ascii("%PDF-1.4\n");
        offsets.add(0L);
        object(1,"<< /Type /Catalog /Pages 2 0 R >>");
        offsets.add(0L); // Page tree is written last.
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        begin();
    }

    private void begin() {
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0,0,page.getWidth(),page.getHeight());
        graphics.setColor(new Color(0x55555C));
        graphics.setFont(new Font("SansSerif",Font.BOLD,19));
        graphics.drawString("CYBERSHIELD     /     OBSIDIAN",72,65);
        graphics.drawString(Integer.toString(count+1),1540,65);
        graphics.drawLine(72,88,1612,88);
        y=134;
    }

    private void render(String html) throws IOException {
        String content = html.replaceAll("</(?:h1|h2|tr|p|small)>","\n")
                .replace("</td><td>","    |    ").replace("</th><th>","    |    ");
        for (String line : content.split("\n")) {
            String text = line.replaceAll("<[^>]+>","").replace("&nbsp;"," ")
                    .replace("&lt;","<").replace("&gt;",">").replace("&amp;","&").strip();
            if (text.isEmpty() || line.contains("<small>")) continue;
            boolean title = line.contains("<h1>"), heading = title || line.contains("<h2>") || line.contains("<th>");
            var value = new AttributedString(text);
            value.addAttribute(TextAttribute.FONT,new Font("SansSerif",heading ? Font.BOLD : Font.PLAIN,
                    title ? 38 : heading ? 26 : 21));
            var wrap = new LineBreakMeasurer(value.getIterator(),graphics.getFontRenderContext());
            if (heading) y+=15;
            while (wrap.getPosition() < text.length()) {
                if (y > 1100) { finishPage(); begin(); }
                var layout = wrap.nextLayout(1530);
                graphics.setColor(new Color(0x262629));
                layout.draw(graphics,72,y);
                y+=title ? 55 : 35;
            }
            y+=7;
        }
        finishPage();
        StringBuilder kids = new StringBuilder();
        for (int i=0;i<count;i++) kids.append(3+i*3).append(" 0 R ");
        object(2,"<< /Type /Pages /Count "+count+" /Kids ["+kids+"] >>");
        long xref=file.getFilePointer();
        ascii("xref\n0 "+offsets.size()+"\n0000000000 65535 f \n");
        for(int i=1;i<offsets.size();i++) ascii(String.format(Locale.ROOT,"%010d 00000 n \n",offsets.get(i)));
        ascii("trailer\n<< /Size "+offsets.size()+" /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");
    }

    private void finishPage() throws IOException {
        int id=3+count++*3;
        object(id,"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 842 595] /Resources << /XObject << /PageImage "
                +(id+2)+" 0 R >> >> /Contents "+(id+1)+" 0 R >>");
        String draw="q 842 0 0 595 0 0 cm /PageImage Do Q\n";
        object(id+1,"<< /Length "+draw.length()+" >>\nstream\n"+draw+"endstream");
        var image = new ByteArrayOutputStream();
        if (!ImageIO.write(page,"jpeg",image)) throw new IOException("JPEG writer unavailable");
        offsets.add(file.getFilePointer());
        ascii((id+2)+" 0 obj\n<< /Type /XObject /Subtype /Image /Width 1684 /Height 1190 "
                +"/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length "+image.size()+" >>\nstream\n");
        file.write(image.toByteArray());
        ascii("\nendstream\nendobj\n");
    }

    private void ascii(String text) throws IOException { file.write(text.getBytes(StandardCharsets.US_ASCII)); }

    private void object(int id,String data) throws IOException {
        if (id==2) offsets.set(id,file.getFilePointer());
        else offsets.add(file.getFilePointer());
        ascii(id+" 0 obj\n"+data+"\nendobj\n");
    }
}
