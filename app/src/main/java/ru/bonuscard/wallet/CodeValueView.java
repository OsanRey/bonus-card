package ru.bonuscard.wallet;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

/** Long payloads stay out of the checkout view until explicitly requested. */
final class CodeValueView extends LinearLayout {
    CodeValueView(Context context,String value,int ink){
        super(context);setOrientation(VERTICAL);
        boolean longValue=value.codePointCount(0,value.length())>40||value.indexOf('\n')>=0||value.indexOf('\r')>=0;
        TextView text=new TextView(context);text.setTag("code_value");text.setText(value);text.setTextColor(ink);
        text.setTextSize(longValue?14:20);text.setTextIsSelectable(true);text.setSaveEnabled(false);
        text.setGravity(longValue?Gravity.START:Gravity.CENTER);
        int space=Math.round(8*getResources().getDisplayMetrics().density);text.setPadding(0,space,0,space);
        if(longValue){
            text.setTypeface(Typeface.MONOSPACE);text.setVisibility(View.GONE);
            Button toggle=new Button(context);toggle.setTag("code_value_toggle");toggle.setAllCaps(false);
            toggle.setText("Показать содержимое кода");toggle.setSaveEnabled(false);
            toggle.setOnClickListener(v->{
                boolean show=text.getVisibility()!=View.VISIBLE;text.setVisibility(show?View.VISIBLE:View.GONE);
                toggle.setText(show?"Скрыть содержимое кода":"Показать содержимое кода");
            });addView(toggle,new LayoutParams(-1,-2));
        }
        addView(text,new LayoutParams(-1,-2));
    }
}
