package ru.bonuscard.wallet;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Artwork only. Checkout codes are always rendered separately on white. */
final class ArtworkDrawable extends Drawable {
    private final CardAppearance appearance;
    private final int background,border;
    private final float radius;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Bitmap image;
    ArtworkDrawable(CardAppearance appearance,int background,int border,float radius){
        this.appearance=appearance;this.background=background;this.border=border;this.radius=radius;
        image=appearance.role==1?ArtworkImages.decode(appearance.image):null;
    }
    @Override public void draw(Canvas canvas){
        RectF bounds=new RectF(getBounds());Path clip=new Path();clip.addRoundRect(bounds,radius,radius,Path.Direction.CW);
        int saved=canvas.save();canvas.clipPath(clip);paint.setStyle(Paint.Style.FILL);paint.setColor(background);paint.setAlpha(255);canvas.drawRect(bounds,paint);
        if(image!=null){
            float sx=bounds.width()/image.getWidth(),sy=bounds.height()/image.getHeight();
            float scale=(appearance.fit==0?Math.max(sx,sy):Math.min(sx,sy))*appearance.zoom/100f;
            float width=image.getWidth()*scale,height=image.getHeight()*scale;
            float x=bounds.left+(bounds.width()-width)*appearance.focusX/100f,y=bounds.top+(bounds.height()-height)*appearance.focusY/100f;
            paint.setAlpha(Math.round(appearance.opacity*2.55f));canvas.drawBitmap(image,null,new RectF(x,y,x+width,y+height),paint);
            paint.setColor(Color.BLACK);paint.setAlpha(Math.round(appearance.shade*2.55f));canvas.drawRect(bounds,paint);
        }
        canvas.restoreToCount(saved);
        if(border!=0){paint.setAlpha(255);paint.setColor(border);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);RectF edge=new RectF(bounds);edge.inset(1,1);canvas.drawRoundRect(edge,radius,radius,paint);}
    }
    @Override public void setAlpha(int alpha){}
    @Override public void setColorFilter(ColorFilter filter){}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
