package ru.bonuscard.wallet;

import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import java.util.*;

public final class BarcodeCodecTest {
    private static int checks;
    private static int[] pixels(BitMatrix matrix){
        int[] result=new int[matrix.getWidth()*matrix.getHeight()];
        for(int y=0;y<matrix.getHeight();y++)for(int x=0;x<matrix.getWidth();x++)
            result[y*matrix.getWidth()+x]=matrix.get(x,y)?0xff000000:0xffffffff;
        return result;
    }
    private static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    private static void found(List<Result> results,String type,String payload){
        check(results.stream().anyMatch(r->r.getBarcodeFormat().name().equals(type)&&r.getText().equals(payload)),"Missing "+type+" / "+payload+"; found: "+results.stream().map(r->r.getBarcodeFormat()+":"+r.getText()).toList());
    }
    public static void main(String[] args) throws Exception {
        String[] payloads={"001234567890","5901234123457","96385074","Карта №123 · Привет!","012345678905",
                "BONUS123","12345678","BONUS-12345","BONUS-12345","Карта 00123","04252614","BONUS123","A123456A"};
        for(int i=0;i<BarcodeCodec.FORMATS.length;i++){
            String type=BarcodeCodec.FORMATS[i];
            BitMatrix matrix=BarcodeCodec.encode(payloads[i],type,800,BarcodeCodec.square(type)?800:300);
            found(BarcodeCodec.decode(pixels(matrix),matrix.getWidth(),matrix.getHeight()),type,
                    type.equals("CODABAR")?"123456":payloads[i]);
        }
        BitMatrix qr=BarcodeCodec.encode("ROTATE-QR","QR_CODE",320,320);
        int[] inverted=pixels(qr);for(int i=0;i<inverted.length;i++)inverted[i]^=0x00ffffff;
        found(BarcodeCodec.decode(inverted,320,320),"QR_CODE","ROTATE-QR");
        BitMatrix linear=BarcodeCodec.encode("ROTATED123","CODE_128",600,180);
        int width=linear.getWidth(),height=linear.getHeight();int[] rotated=new int[width*height],source=pixels(linear);
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)rotated[x*height+height-1-y]=source[y*width+x];
        found(BarcodeCodec.decode(rotated,height,width),"CODE_128","ROTATED123");
        int[] blank=new int[300*200];Arrays.fill(blank,0xffffffff);
        check(BarcodeCodec.decode(blank,300,200).isEmpty(),"Blank image has no false positives");
        boolean rejected=false;try{BarcodeCodec.encode("123","EAN_13",800,300);}catch(IllegalArgumentException e){rejected=true;}
        check(rejected,"Invalid EAN rejected");
        // Two separate QR codes on a single screenshot must be offered as a choice.
        int[] multiple=new int[900*450];Arrays.fill(multiple,0xffffffff);
        for(int i=0;i<2;i++){
            BitMatrix code=BarcodeCodec.encode("CARD-"+i,"QR_CODE",300,300);
            for(int y=0;y<300;y++)for(int x=0;x<300;x++)multiple[(y+75)*900+x+50+i*450]=code.get(x,y)?0xff000000:0xffffffff;
        }
        List<Result> results=BarcodeCodec.decode(multiple,900,450);
        found(results,"QR_CODE","CARD-0");found(results,"QR_CODE","CARD-1");
        check(results.size()==2,"Multiple detection has no duplicate entries");
        if(args.length>0){
            java.io.File directory=new java.io.File(args[0]);directory.mkdirs();
            java.awt.image.BufferedImage image=new java.awt.image.BufferedImage(900,450,java.awt.image.BufferedImage.TYPE_INT_RGB);
            image.setRGB(0,0,900,450,multiple,0,900);
            javax.imageio.ImageIO.write(image,"png",new java.io.File(directory,"two-qr-cards.png"));
        }
        System.out.println("PASS: "+checks+" barcode checks");
    }
}
