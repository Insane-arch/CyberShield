package cybershield;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

public final class DesktopIcon {
    static BufferedImage image(int size){
        var image=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=image.createGraphics();
        try{
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(0x242426));
            g.fillRoundRect(0,0,size,size,size/3,size/3);
            DesktopAppearance.drawShield(g,size/6,size/6,size*2/3,Color.WHITE);
        }finally{g.dispose();}
        return image;
    }
    public static void main(String[] args)throws IOException{
        var png=new ByteArrayOutputStream();
        ImageIO.write(image(256),"PNG",png);
        var ico=ByteBuffer.allocate(22+png.size()).order(ByteOrder.LITTLE_ENDIAN);
        ico.putShort((short)0).putShort((short)1).putShort((short)1).putInt(0)
                .putShort((short)1).putShort((short)32).putInt(png.size()).putInt(22).put(png.toByteArray());
        Files.write(Path.of(args[0]),ico.array(),StandardOpenOption.CREATE_NEW);
    }
}
