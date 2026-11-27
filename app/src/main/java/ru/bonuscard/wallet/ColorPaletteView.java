package ru.bonuscard.wallet;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Hue/saturation wheel, with brightness supplied by the separate slider. */
public final class ColorPaletteView extends View {
    public interface Listener { void changed(int color); }
    private final float[] hsv={140,.5f,.8f};
    private final Paint hue=new Paint(Paint.ANTI_ALIAS_FLAG),white=new Paint(Paint.ANTI_ALIAS_FLAG),paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float cx,cy,radius;
    private Listener listener;
    public ColorPaletteView(Context context,int initial){
        super(context);Color.colorToHSV(initial,hsv);setContentDescription("Палитра: выберите оттенок и насыщенность касанием");setFocusable(true);
    }
    public void setListener(Listener listener){this.listener=listener;}
    public int getColor(){return Color.HSVToColor(hsv);}
    public int getBrightness(){return Math.round(hsv[2]*100);}
    public void setColor(int color){Color.colorToHSV(color,hsv);changed();}
    public void setBrightness(int brightness){hsv[2]=Math.max(0,Math.min(100,brightness))/100f;changed();}
    private void changed(){invalidate();if(listener!=null)listener.changed(getColor());}
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        cx=w/2f;cy=h/2f;radius=Math.max(1,Math.min(w,h)/2f-12*getResources().getDisplayMetrics().density);
        hue.setShader(new SweepGradient(cx,cy,new int[]{Color.RED,Color.YELLOW,Color.GREEN,Color.CYAN,Color.BLUE,Color.MAGENTA,Color.RED},null));
        white.setShader(new RadialGradient(cx,cy,radius,Color.WHITE,Color.TRANSPARENT,Shader.TileMode.CLAMP));
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.drawCircle(cx,cy,radius,hue);canvas.drawCircle(cx,cy,radius,white);
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.BLACK);paint.setAlpha(Math.round((1-hsv[2])*255));canvas.drawCircle(cx,cy,radius,paint);
        float x=cx+(float)Math.cos(Math.toRadians(hsv[0]))*hsv[1]*radius,y=cy+(float)Math.sin(Math.toRadians(hsv[0]))*hsv[1]*radius;
        float marker=8*getResources().getDisplayMetrics().density;
        paint.setAlpha(255);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(4*getResources().getDisplayMetrics().density);paint.setColor(Color.BLACK);canvas.drawCircle(x,y,marker,paint);
        paint.setStrokeWidth(2*getResources().getDisplayMetrics().density);paint.setColor(Color.WHITE);canvas.drawCircle(x,y,marker,paint);
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:getParent().requestDisallowInterceptTouchEvent(true);break;
            case MotionEvent.ACTION_MOVE:break;
            case MotionEvent.ACTION_UP:getParent().requestDisallowInterceptTouchEvent(false);performClick();break;
            case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);return true;
            default:return false;
        }
        float dx=event.getX()-cx,dy=event.getY()-cy;
        hsv[0]=(float)((Math.toDegrees(Math.atan2(dy,dx))+360)%360);
        hsv[1]=Math.min(1,(float)Math.sqrt(dx*dx+dy*dy)/radius);changed();return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
