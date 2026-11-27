package ru.bonuscard.wallet;

import android.content.Context;
import android.graphics.Canvas;
import android.view.*;

/** Enlarges the entire card uniformly, preserving the actual list-card shape. */
final class CardPreviewLayout extends ViewGroup {
    private final int cardWidth;
    private final float maximumScale;
    private float scale=1;
    CardPreviewLayout(Context context,View card,int cardWidth,float maximumScale){
        super(context);this.cardWidth=Math.max(1,cardWidth);this.maximumScale=maximumScale;addView(card);
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec);View card=getChildAt(0);
        card.measure(MeasureSpec.makeMeasureSpec(cardWidth,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
        scale=Math.min(maximumScale,(float)Math.max(1,width)/cardWidth);
        setMeasuredDimension(width,Math.round(card.getMeasuredHeight()*scale));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){View card=getChildAt(0);card.layout(0,0,card.getMeasuredWidth(),card.getMeasuredHeight());}
    @Override protected void dispatchDraw(Canvas canvas){
        int saved=canvas.save();View card=getChildAt(0);canvas.translate((getWidth()-card.getWidth()*scale)/2,0);canvas.scale(scale,scale);super.dispatchDraw(canvas);canvas.restoreToCount(saved);
    }
}
