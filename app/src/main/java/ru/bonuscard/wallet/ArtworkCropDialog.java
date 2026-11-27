package ru.bonuscard.wallet;

import android.app.*;
import android.graphics.Rect;
import android.widget.*;

final class ArtworkCropDialog {
    interface Actions{void save(Rect selected);void cancelled();}
    final AlertDialog dialog;
    private final TextView details;
    private final ArtworkCropView crop;
    private final SeekBar zoom;
    private final Button reset;
    private boolean applied;
    ArtworkCropDialog(Activity activity,ArtworkImages.CropSource source,float aspect,float corners,Actions actions){
        float density=activity.getResources().getDisplayMetrics().density;
        LinearLayout content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);
        TextView hint=new TextView(activity);hint.setText("Двигайте картинку пальцем и увеличивайте двумя пальцами или ползунком. Рамка повторяет карточку и не меняется.");hint.setPadding((int)(16*density),(int)(8*density),(int)(16*density),(int)(8*density));content.addView(hint);
        crop=new ArtworkCropView(activity,source.preview,source.width,source.height,aspect,corners);
        int height=Math.min((int)(400*density),activity.getResources().getDisplayMetrics().heightPixels/2);
        content.addView(crop,new LinearLayout.LayoutParams(-1,height));
        details=new TextView(activity);details.setPadding((int)(16*density),(int)(8*density),(int)(16*density),(int)(8*density));content.addView(details);
        zoom=new SeekBar(activity);zoom.setMax(700);zoom.setContentDescription("Масштаб картинки");content.addView(zoom);
        zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean fromUser){if(fromUser)crop.setZoom(1+progress/100f);}
            public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}
        });
        Runnable status=()->{Rect rect=crop.selection();details.setText("Масштаб: "+Math.round(crop.getZoom()*100)+"% · "+rect.width()+" × "+rect.height()+" пикселей");zoom.setProgress(Math.round((crop.getZoom()-1)*100));};crop.setChanged(status);status.run();
        reset=new Button(activity);reset.setText("Сбросить положение");reset.setAllCaps(false);reset.setOnClickListener(v->crop.reset());content.addView(reset);
        dialog=new AlertDialog.Builder(activity).setTitle("Выберите фрагмент картинки").setView(content)
            .setPositiveButton("Выбрать",null).setNegativeButton("Отмена",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            Rect selected=crop.selection();if(selected.width()<1||selected.height()<1)return;busy(true);actions.save(selected);
        }));dialog.setOnDismissListener(d->{if(!applied)actions.cancelled();});
    }
    void show(){dialog.show();}
    boolean isShowing(){return dialog.isShowing();}
    void busy(boolean busy){dialog.setCancelable(!busy);crop.setEnabled(!busy);zoom.setEnabled(!busy);reset.setEnabled(!busy);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!busy);dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(!busy);if(busy)details.setText("Сохраняем исходные пиксели фрагмента…");}
    void failure(String message){busy(false);details.setText(message);}
    void done(){applied=true;dialog.dismiss();}
}
