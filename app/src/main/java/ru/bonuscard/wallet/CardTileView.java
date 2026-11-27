package ru.bonuscard.wallet;

import android.content.Context;
import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;

/** Shared renderer for the actual list and the live appearance preview. */
public final class CardTileView extends LinearLayout {
    static int heightDp(Context context,int mode){return Math.round((mode==2?88:mode==1?64:140)*Math.max(1f,context.getResources().getConfiguration().fontScale));}
    static float cardAspect(Context context,int mode){
        float density=context.getResources().getDisplayMetrics().density;
        float width=context.getResources().getDisplayMetrics().widthPixels-44*density;
        if(mode==2)width=width/2-8*density;
        return Math.max(.2f,width/(heightDp(context,mode)*density));
    }
    static float cornerFraction(Context context,int mode){return (mode==2?16f:20f)/heightDp(context,mode);}
    private final int fixedHeight;
    public CardTileView(Context context,String name,String code,String format,boolean favorite,String color,
                        CardAppearance appearance,int mode,boolean editing,int surface,int defaultInk){
        super(context);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        color=appearance.colorForMode(mode,color);appearance=appearance.forMode(mode);
        boolean compact=mode==1,grid=mode==2;
        int background=color.isEmpty()?surface:HexColor.parse(color);
        boolean photo=appearance.role==1&&ArtworkImages.decode(appearance.image)!=null;
        fixedHeight=dp(heightDp(context,mode));
        setContentDescription(name);
        int ink=!appearance.textColor.isEmpty()?HexColor.parse(appearance.textColor):photo?Color.WHITE:color.isEmpty()?defaultInk:HexColor.foreground(background);
        int radius=grid?16:20;
        setBackground(new ArtworkDrawable(appearance,background,editing?ink:0,dp(radius)));
        setPadding(dp(grid?12:18),dp(grid?8:compact?4:14),dp(grid?12:18),dp(grid?8:compact?4:14));
        LinearLayout texts=new LinearLayout(context);texts.setOrientation(VERTICAL);
        int gravity=appearance.alignment==1?Gravity.CENTER_HORIZONTAL:appearance.alignment==2?Gravity.END:Gravity.START;texts.setGravity(gravity);
        int nameSize=grid?17:compact?18:22;
        TextView title=text((favorite?"★  ":"")+name,nameSize,ink,gravity);title.setEllipsize(TextUtils.TruncateAt.END);
        if(grid){title.setIncludeFontPadding(false);title.setPadding(0,0,0,dp(4));}
        else if(compact)title.setPadding(0,dp(4),0,dp(2));
        if(appearance.showName)texts.addView(title,new LayoutParams(-1,-2));
        if(appearance.showNumber){
            TextView number=text(code,grid?13:compact?14:16,ink,gravity);number.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            if(grid){number.setIncludeFontPadding(false);number.setPadding(0,dp(2),0,dp(2));}else if(compact)number.setPadding(0,0,0,dp(4));
            texts.addView(number,new LayoutParams(-1,-2));
        }
        if(editing||(!compact&&appearance.showFormat)){
            TextView detail=text(editing?"Изменить карту  →":BarcodeCodec.label(format)+(grid?"":" · Открыть на кассе  →"),grid?12:13,ink,gravity);
            if(grid){detail.setIncludeFontPadding(false);detail.setPadding(0,dp(4),0,0);}texts.addView(detail,new LayoutParams(-1,-2));
        }
        ImageView logo=null;
        if(appearance.role==2&&!appearance.image.isEmpty()){
            Bitmap bitmap=ArtworkImages.decode(appearance.image);
            if(bitmap!=null){
                logo=new ImageView(context);logo.setImageBitmap(bitmap);logo.setScaleType(appearance.fit==0?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
                logo.setAlpha(appearance.opacity/100f);logo.setContentDescription("Изображение карты");
                int size=dp(grid?36:compact?40:64);LayoutParams params=new LayoutParams(size,size);
                if(appearance.logoRight)params.leftMargin=dp(10);else params.rightMargin=dp(10);logo.setLayoutParams(params);
            }
        }
        if(logo!=null&&!appearance.logoRight)addView(logo);addView(texts,new LayoutParams(0,-2,1));if(logo!=null&&appearance.logoRight)addView(logo);
        if(photo)for(int i=0;i<texts.getChildCount();i++)((TextView)texts.getChildAt(i)).setShadowLayer(dp(2),0,dp(1),0xaa000000);
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int mode=MeasureSpec.getMode(heightSpec),height=fixedHeight;
        if(mode==MeasureSpec.EXACTLY)height=MeasureSpec.getSize(heightSpec);
        else if(mode==MeasureSpec.AT_MOST)height=Math.min(height,MeasureSpec.getSize(heightSpec));
        super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
    }
    private TextView text(String value,int size,int color,int gravity){
        TextView view=new TextView(getContext());view.setText(value);view.setTextSize(size);view.setTextColor(color);view.setMaxLines(1);view.setEllipsize(TextUtils.TruncateAt.END);
        view.setGravity(gravity);view.setPadding(0,dp(8),0,dp(8));return view;
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
