package ru.bonuscard.wallet;

import android.content.ContentResolver;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import com.google.zxing.Result;
import java.io.*;
import java.util.List;

final class CardImageReader {
    private static final int MAX_EDGE=2048;
    static List<Result> read(ContentResolver resolver,Uri uri) throws IOException {
        Bitmap bitmap;
        if(Build.VERSION.SDK_INT>=28){
            bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri),(decoder,info,source)->{
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int width=info.getSize().getWidth(),height=info.getSize().getHeight();
                float scale=Math.min(1f,(float)MAX_EDGE/Math.max(width,height));
                decoder.setTargetSize(Math.max(1,Math.round(width*scale)),Math.max(1,Math.round(height*scale)));
            });
        }else{
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            try(InputStream input=resolver.openInputStream(uri)){BitmapFactory.decodeStream(input,null,options);}
            if(options.outWidth<=0||options.outHeight<=0)throw new IOException("Не удалось открыть изображение");
            options.inJustDecodeBounds=false;options.inSampleSize=1;
            while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>MAX_EDGE)options.inSampleSize*=2;
            options.inPreferredConfig=Bitmap.Config.ARGB_8888;
            try(InputStream input=resolver.openInputStream(uri)){bitmap=BitmapFactory.decodeStream(input,null,options);}
        }
        if(bitmap==null)throw new IOException("Не удалось открыть изображение");
        try{
            // Transparent PNG barcodes normally expect a white page, including dark-theme screenshots.
            if(bitmap.hasAlpha()){
                Bitmap white=Bitmap.createBitmap(bitmap.getWidth(),bitmap.getHeight(),Bitmap.Config.ARGB_8888);
                Canvas canvas=new Canvas(white);canvas.drawColor(Color.WHITE);canvas.drawBitmap(bitmap,0,0,null);
                bitmap.recycle();bitmap=white;
            }
            int width=bitmap.getWidth(),height=bitmap.getHeight();int[] pixels=new int[width*height];
            bitmap.getPixels(pixels,0,width,0,0,width,height);
            return BarcodeCodec.decode(pixels,width,height);
        }finally{bitmap.recycle();}
    }
}
