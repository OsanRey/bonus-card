package ru.bonuscard.wallet;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** A fixed card-shaped window: gestures move/zoom the image, never the window. */
public final class ArtworkCropView extends View {
    private final Bitmap preview;
    private final int imageWidth,imageHeight;
    private final RectF frame=new RectF();
    private final float ratio,cornerFraction;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final ScaleGestureDetector pinch;
    private float minimumScale,zoom=1,offsetX,offsetY,lastX,lastY;
    private Runnable changed=()->{};
    public ArtworkCropView(Context context,Bitmap preview,int imageWidth,int imageHeight,float ratio,float cornerFraction){
        super(context);this.preview=preview;this.imageWidth=imageWidth;this.imageHeight=imageHeight;
        this.ratio=ratio;this.cornerFraction=cornerFraction;
        setContentDescription("Подгонка картинки под карточку: двигайте одним пальцем, увеличивайте двумя");
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector detector){zoomAt(zoom*detector.getScaleFactor(),detector.getFocusX(),detector.getFocusY());return true;}
        });
        pinch.setQuickScaleEnabled(false);
    }
    public void setChanged(Runnable changed){this.changed=changed;}
    public Rect selection(){
        if(minimumScale<=0)return new Rect(0,0,imageWidth,imageHeight);
        float scale=minimumScale*zoom;
        return new Rect(Math.max(0,(int)Math.floor((frame.left-offsetX)/scale)),Math.max(0,(int)Math.floor((frame.top-offsetY)/scale)),
                Math.min(imageWidth,(int)Math.ceil((frame.right-offsetX)/scale)),Math.min(imageHeight,(int)Math.ceil((frame.bottom-offsetY)/scale)));
    }
    public RectF windowBounds(){return new RectF(frame);}
    public float getZoom(){return zoom;}
    public void setZoom(float value){zoomAt(value,frame.centerX(),frame.centerY());}
    public void reset(){
        zoom=1;offsetX=frame.centerX()-imageWidth*minimumScale/2;offsetY=frame.centerY()-imageHeight*minimumScale/2;
        clamp();invalidate();changed.run();
    }
    private void zoomAt(float value,float x,float y){
        if(minimumScale<=0){zoom=Math.max(1,Math.min(8,value));return;}
        float oldScale=minimumScale*zoom,sourceX=(x-offsetX)/oldScale,sourceY=(y-offsetY)/oldScale;
        zoom=Math.max(1,Math.min(8,value));offsetX=x-sourceX*minimumScale*zoom;offsetY=y-sourceY*minimumScale*zoom;
        clamp();invalidate();changed.run();
    }
    private void clamp(){
        float width=imageWidth*minimumScale*zoom,height=imageHeight*minimumScale*zoom;
        offsetX=Math.max(frame.right-width,Math.min(frame.left,offsetX));offsetY=Math.max(frame.bottom-height,Math.min(frame.top,offsetY));
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        float padding=20*getResources().getDisplayMetrics().density;
        float width=Math.max(1,Math.min(w-2*padding,(h-2*padding)*ratio)),height=width/ratio;
        frame.set((w-width)/2,(h-height)/2,(w+width)/2,(h+height)/2);
        minimumScale=Math.max(width/imageWidth,height/imageHeight);reset();
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.drawColor(0xff202420);paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);
        float scale=minimumScale*zoom;RectF image=new RectF(offsetX,offsetY,offsetX+imageWidth*scale,offsetY+imageHeight*scale);
        canvas.drawBitmap(preview,null,image,paint);paint.setColor(0xb0000000);canvas.drawRect(0,0,getWidth(),getHeight(),paint);
        Path opening=new Path();float radius=frame.height()*cornerFraction;opening.addRoundRect(frame,radius,radius,Path.Direction.CW);
        int saved=canvas.save();canvas.clipPath(opening);paint.setAlpha(255);canvas.drawBitmap(preview,null,image,paint);canvas.restoreToCount(saved);
        paint.setColor(Color.WHITE);paint.setStrokeWidth(2*getResources().getDisplayMetrics().density);paint.setStyle(Paint.Style.STROKE);canvas.drawRoundRect(frame,radius,radius,paint);
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(!isEnabled())return false;
        pinch.onTouchEvent(event);
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){getParent().requestDisallowInterceptTouchEvent(true);lastX=event.getX();lastY=event.getY();}
        else if(action==MotionEvent.ACTION_MOVE){
            if(event.getPointerCount()==1&&!pinch.isInProgress()){
                offsetX+=event.getX()-lastX;offsetY+=event.getY()-lastY;clamp();invalidate();changed.run();
            }lastX=event.getX();lastY=event.getY();
        }else if(action==MotionEvent.ACTION_POINTER_UP){int remaining=event.getActionIndex()==0?1:0;lastX=event.getX(remaining);lastY=event.getY(remaining);}
        else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            getParent().requestDisallowInterceptTouchEvent(false);if(action==MotionEvent.ACTION_UP)performClick();
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
