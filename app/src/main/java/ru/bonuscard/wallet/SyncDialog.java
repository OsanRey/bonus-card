package ru.bonuscard.wallet;

import android.app.*;
import android.view.*;
import android.widget.*;

/** One persistent panel for connection, progress, success and retry. */
final class SyncDialog {
    interface Actions{void primary();void disconnect();void closed();}
    final AlertDialog dialog;
    private final TextView connection,details,description,phase,result;
    private final ProgressBar progress;
    private final int normalColor;
    SyncDialog(Activity activity,Actions actions){
        int padding=Math.round(20*activity.getResources().getDisplayMetrics().density);
        LinearLayout content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(padding,0,padding,padding/2);
        connection=text(activity,content,19);details=text(activity,content,14);description=text(activity,content,14);
        progress=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);content.addView(progress,new LinearLayout.LayoutParams(-1,padding));
        phase=text(activity,content,14);phase.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        result=text(activity,content,15);result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);normalColor=result.getCurrentTextColor();
        ScrollView scroll=new ScrollView(activity);scroll.addView(content);
        dialog=new AlertDialog.Builder(activity).setTitle("Синхронизация · Яндекс Диск").setView(scroll)
                .setPositiveButton("Синхронизировать",null).setNeutralButton("Выйти",null).setNegativeButton("Закрыть",null).create();
        dialog.setOnShowListener(d->{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->actions.primary());
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->actions.disconnect());
        });dialog.setOnDismissListener(d->actions.closed());
    }
    private static TextView text(Activity activity,LinearLayout parent,int size){
        TextView view=new TextView(activity);view.setTextSize(size);int padding=Math.round(8*activity.getResources().getDisplayMetrics().density);
        view.setPadding(0,padding,0,padding);parent.addView(view);return view;
    }
    void update(boolean connected,boolean busy,int count,int pending,long last,String stage,String success,String failure){
        connection.setText(busy?"Идёт обмен картами…":connected?"Яндекс подключён":"Яндекс не подключён");
        String time=last==0?"время не сохранено":java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(new java.util.Date(last));
        details.setText("На телефоне: "+count+"\nПоследняя успешная синхронизация: "+time+
                (connected?"\nИзменений для отправки: "+(pending<0?"не удалось определить":pending):""));
        description.setText(busy?"Окно можно закрыть — обмен продолжится. Карты доступны без интернета.":
                !connected?"Подключите Яндекс, чтобы сохранить карты в облаке. На другом телефоне войдите в тот же аккаунт и выполните синхронизацию.":
                pending!=0?"Изменения пока только на этом телефоне. Синхронизация сохранит их в облаке и загрузит изменения с других устройств.":
                "На телефоне нет новых изменений. Синхронизация проверит карты с других устройств. Обмен запускается вручную.");
        progress.setVisibility(busy?View.VISIBLE:View.GONE);phase.setVisibility(busy?View.VISIBLE:View.GONE);phase.setText(stage);
        String outcome=failure.isEmpty()?success:failure;result.setText(outcome);result.setVisibility(outcome.isEmpty()?View.GONE:View.VISIBLE);
        boolean dark=(dialog.getContext().getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        result.setTextColor(failure.isEmpty()?normalColor:dark?0xffffb4ab:0xffb3261e);
        Button primary=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        primary.setEnabled(!busy);primary.setText(busy?"Идёт обмен…":!connected?"Подключить Яндекс":!failure.isEmpty()?"Повторить":"Синхронизировать");
        Button logout=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);logout.setVisibility(connected?View.VISIBLE:View.GONE);logout.setEnabled(!busy);
    }
}
