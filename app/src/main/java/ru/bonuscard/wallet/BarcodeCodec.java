package ru.bonuscard.wallet;

import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.multi.GenericMultipleBarcodeReader;
import java.util.*;

/** Shared format list for camera, photo import, validation and displaying cards. */
public final class BarcodeCodec {
    public static final String[] FORMATS = {"CODE_128","EAN_13","EAN_8","QR_CODE","UPC_A",
            "CODE_39","ITF","PDF_417","DATA_MATRIX","AZTEC","UPC_E","CODE_93","CODABAR"};
    public static final String[] LABELS = {"Code 128","EAN-13","EAN-8","QR-код","UPC-A",
            "Code 39","ITF (Interleaved 2 of 5)","PDF417","Data Matrix","Aztec","UPC-E","Code 93","Codabar"};

    public static String label(String format) {
        for(int i=0;i<FORMATS.length;i++)if(FORMATS[i].equals(format))return LABELS[i];
        return format;
    }
    public static boolean square(String format) {
        return "QR_CODE".equals(format)||"DATA_MATRIX".equals(format)||"AZTEC".equals(format);
    }
    public static BitMatrix encode(String text, String format, int width, int height) throws WriterException {
        Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);
        if(!square(format)&&!"PDF_417".equals(format))hints.put(EncodeHintType.MARGIN,24);
        if("QR_CODE".equals(format)||"AZTEC".equals(format)||"PDF_417".equals(format))
            hints.put(EncodeHintType.CHARACTER_SET,"UTF-8");
        // These writers don't add a quiet zone. Without one, a code can touch the
        // image edges and fail to scan, particularly on a dark app background.
        boolean needsQuietZone="DATA_MATRIX".equals(format)||"AZTEC".equals(format);
        int margin=needsQuietZone?Math.max(12,Math.min(width,height)/24):0;
        BitMatrix code=new MultiFormatWriter().encode(text,BarcodeFormat.valueOf(format),
                Math.max(1,width-2*margin),Math.max(1,height-2*margin),hints);
        if(margin==0)return code;
        BitMatrix padded=new BitMatrix(code.getWidth()+2*margin,code.getHeight()+2*margin);
        for(int y=0;y<code.getHeight();y++)for(int x=0;x<code.getWidth();x++)
            if(code.get(x,y))padded.set(x+margin,y+margin);
        return padded;
    }

    /** Reads the actual payload, not OCR; images never leave the device. */
    public static List<Result> decode(int[] pixels, int width, int height) {
        if(width<=0||height<=0||(long)width*height!=pixels.length)
            throw new IllegalArgumentException("Некорректное изображение");
        Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
        List<BarcodeFormat> formats=new ArrayList<>();
        for(String format:FORMATS)formats.add(BarcodeFormat.valueOf(format));
        hints.put(DecodeHintType.POSSIBLE_FORMATS,formats);
        hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
        Map<String,Result> found=new LinkedHashMap<>();
        int[] current=pixels;
        for(int angle=0;angle<4;angle++){
            if(Thread.currentThread().isInterrupted())break;
            LuminanceSource source=new RGBLuminanceSource(width,height,current);
            read(source,hints,found);read(source.invert(),hints,found);
            if(!found.isEmpty())break;
            if(angle<3){
                int[] rotated=new int[current.length];
                for(int y=0;y<height;y++)for(int x=0;x<width;x++)rotated[x*height+height-1-y]=current[y*width+x];
                current=rotated;int oldWidth=width;width=height;height=oldWidth;
            }
        }
        return new ArrayList<>(found.values());
    }
    private static void read(LuminanceSource source, Map<DecodeHintType,Object> hints, Map<String,Result> found){
        for(int mode=0;mode<2;mode++){
            MultiFormatReader reader=new MultiFormatReader();
            BinaryBitmap bitmap=new BinaryBitmap(mode==0?new HybridBinarizer(source):new GlobalHistogramBinarizer(source));
            try{
                Result[] results=new GenericMultipleBarcodeReader(reader).decodeMultiple(bitmap,hints);
                for(Result result:results){
                    String text=result.getText();
                    if(text!=null&&!text.trim().isEmpty())found.put(result.getBarcodeFormat().name()+"\u0000"+text,result);
                    if(found.size()>=20)return;
                }
                return;
            }catch(NotFoundException ignored){}finally{reader.reset();}
        }
    }
}
