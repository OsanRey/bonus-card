package ru.bonuscard.wallet;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.google.zxing.common.BitMatrix;

/** Draws at the measured physical pixel size, without ImageView/density resampling. */
public final class BarcodeDisplayView extends View {
    private final String code,format;
    private final Paint paint=new Paint();
    private Bitmap bitmap;
    private String error;

    public BarcodeDisplayView(Context context,String code,String format){
        super(context);this.code=code;this.format=format;
        setBackgroundColor(Color.WHITE);
        setContentDescription("Код карты · "+BarcodeCodec.label(format));
        paint.setAntiAlias(false);paint.setFilterBitmap(false);paint.setDither(false);
    }
    @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight){
        super.onSizeChanged(width,height,oldWidth,oldHeight);
        if(bitmap!=null){bitmap.recycle();bitmap=null;}error=null;
        if(width<=0||height<=0)return;
        try{
            int side=Math.min(width,height);
            int verticalMargin=BarcodeCodec.square(format)?0:Math.min(height/8,Math.round(12*getResources().getDisplayMetrics().density));
            BitMatrix matrix=BarcodeCodec.encode(code,format,BarcodeCodec.square(format)?side:width,
                    BarcodeCodec.square(format)?side:Math.max(1,height-2*verticalMargin));
            if(matrix.getWidth()>width||matrix.getHeight()>height)throw new IllegalArgumentException("Код не помещается");
            int[] pixels=new int[matrix.getWidth()*matrix.getHeight()];
            for(int y=0;y<matrix.getHeight();y++)for(int x=0;x<matrix.getWidth();x++)
                pixels[y*matrix.getWidth()+x]=matrix.get(x,y)?Color.BLACK:Color.WHITE;
            bitmap=Bitmap.createBitmap(matrix.getWidth(),matrix.getHeight(),Bitmap.Config.ARGB_8888);
            bitmap.setDensity(Bitmap.DENSITY_NONE);
            bitmap.setPixels(pixels,0,matrix.getWidth(),0,0,matrix.getWidth(),matrix.getHeight());
        }catch(Exception e){error="Не удалось показать код. Используйте номер карты.";}
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.drawColor(Color.WHITE);
        if(bitmap!=null){
            canvas.drawBitmap(bitmap,(getWidth()-bitmap.getWidth())/2,(getHeight()-bitmap.getHeight())/2,paint);
        }else if(error!=null){
            paint.setColor(Color.BLACK);paint.setTextSize(14*getResources().getDisplayMetrics().scaledDensity);
            canvas.drawText(error,8,getHeight()/2f,paint);
        }
    }
}
