package ru.bonuscard.wallet;

import android.content.Context;
import android.view.View;
import android.widget.GridLayout;

/** Fixed equal columns, including the last row with only one card. */
public final class CardGridLayout extends GridLayout {
    public CardGridLayout(Context context){super(context);}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        if(MeasureSpec.getMode(widthSpec)!=MeasureSpec.UNSPECIFIED){
            int columnWidth=Math.max(1,(MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight())/Math.max(1,getColumnCount()));
            for(int i=0;i<getChildCount();i++){
                View child=getChildAt(i);if(!(child.getTag() instanceof String))continue;
                LayoutParams params=(LayoutParams)child.getLayoutParams();
                params.width=Math.max(1,columnWidth-params.leftMargin-params.rightMargin);
            }
        }
        super.onMeasure(widthSpec,heightSpec);
    }
}
