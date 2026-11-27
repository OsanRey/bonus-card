package ru.bonuscard.wallet;

import android.app.*;
import android.view.*;
import android.widget.*;
import java.util.function.*;

/** Unsaved appearance draft: only Apply returns it to the card editor. */
final class ArtworkEditor {
    interface Actions {
        void pickImage(ArtworkEditor editor);
        void chooseColor(String title,String initial,Consumer<String> result);
        void applied(String color,CardAppearance appearance);
    }
    final AlertDialog dialog;
    private final Activity activity;
    private final Actions actions;
    private CardAppearance.Builder draft;
    private final CardAppearance base;
    private final CardAppearance originalStyle;
    private final String baseColor,originalColor;
    private final CardAppearance.ImageVariant originalImage;
    private final long imageUpdated;
    private final String imageRevision=java.util.UUID.randomUUID().toString();
    private String color;
    private final String name,code,format;
    private final boolean favorite;
    private final int surface,ink;
    private int previewMode;
    private final LinearLayout controls,preview;
    private final TextView information;
    private final ScrollView scroll;
    private final CheckBox hideText;
    private boolean updatingText;
    private Button imageButton;
    private boolean individualText;
    private boolean loading;

    ArtworkEditor(Activity activity,String name,String code,String format,boolean favorite,String color,CardAppearance appearance,
                  int mode,int surface,int ink,Actions actions){
        this.activity=activity;this.actions=actions;this.name=name.isEmpty()?"Название магазина":name;this.code=code.isEmpty()?"1234 5678":code;
        this.format=format;this.favorite=favorite;this.color=color;draft=new CardAppearance.Builder(appearance);previewMode=mode;this.surface=surface;this.ink=ink;
        base=appearance;originalImage=appearance.imageForMode(mode);
        baseColor=color;this.color=appearance.colorForMode(mode,color);originalColor=this.color;
        originalStyle=appearance.forMode(mode);draft=new CardAppearance.Builder(originalStyle);
        imageUpdated=Math.max(System.currentTimeMillis(),originalImage.updated+1);
        draft.image=originalImage.image;draft.role=originalImage.role;draft.fit=originalImage.fit;
        LinearLayout outer=column();outer.setPadding(dp(16),0,dp(16),dp(4));
        preview=column();outer.addView(preview);
        information=label("Оформление вида «"+(mode==2?"Две в ряд":mode==1?"Компактный":"Обычный")+"». Все настройки применяются только к этому виду.",12);outer.addView(information);
        hideText=new CheckBox(activity);hideText.setText("Скрыть весь текст с карточки");hideText.setTextSize(15);hideText.setMinHeight(dp(48));
        hideText.setTag("hide_card_text");
        hideText.setChecked(!draft.showName&&!draft.showNumber&&!draft.showFormat);
        hideText.setOnCheckedChangeListener((button,hidden)->{
            if(updatingText)return;
            draft.showName=!hidden;draft.showNumber=!hidden;draft.showFormat=!hidden;
            rebuildControls();refreshPreview();
        });outer.addView(hideText);
        controls=column();scroll=new ScrollView(activity);scroll.setTag("artwork_controls");scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(true);scroll.addView(controls);
        outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        dialog=new AlertDialog.Builder(activity,R.style.ArtworkEditorTheme).setTitle("Оформление карточки").setView(outer)
            .setPositiveButton("Применить",(d,w)->actions.applied(baseColor,currentAppearance()))
            .setNegativeButton("Отмена",null).create();
        rebuildControls();refreshPreview();
    }
    void show(){
        dialog.create();Window window=dialog.getWindow();
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        View decor=window.getDecorView();
        decor.setOnApplyWindowInsetsListener((view,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            }else view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });decor.requestApplyInsets();
        dialog.show();
    }
    boolean isShowing(){return dialog.isShowing();}
    float cropAspect(){return CardTileView.cardAspect(activity,previewMode);}
    float cropCorners(){return CardTileView.cornerFraction(activity,previewMode);}
    void loading(boolean value){
        loading=value;imageButton.setEnabled(!value);imageButton.setText(value?"Подготавливаем картинку…":"Выбрать / заменить картинку");
        if(dialog.isShowing())dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!value);
    }
    void imageLoaded(String encoded){
        draft.image=encoded;if(draft.role==0){draft.role=1;draft.fit=1;}loading=false;rebuildControls();refreshPreview();
        if(dialog.isShowing())dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
    }
    private LinearLayout column(){LinearLayout layout=new LinearLayout(activity);layout.setOrientation(LinearLayout.VERTICAL);return layout;}
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private TextView label(String text,int size){TextView view=new TextView(activity);view.setText(text);view.setTextSize(size);view.setPadding(0,dp(6),0,dp(6));return view;}
    private Button button(String text,Runnable click){Button button=new Button(activity);button.setText(text);button.setAllCaps(false);button.setOnClickListener(v->click.run());return button;}
    private void select(LinearLayout parent,String title,String[] choices,int initial,IntConsumer changed){
        parent.addView(label(title,13));Spinner spinner=new Spinner(activity);
        spinner.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,choices));spinner.setSelection(initial);
        final int[] selected={initial};spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> view,View child,int position,long id){if(position!=selected[0]){selected[0]=position;changed.accept(position);refreshPreview();}}
            public void onNothingSelected(AdapterView<?> view){}
        });parent.addView(spinner);
    }
    private void check(LinearLayout parent,String text,boolean checked,Consumer<Boolean> changed){
        CheckBox box=new CheckBox(activity);box.setText(text);box.setChecked(checked);box.setOnCheckedChangeListener((button,value)->{changed.accept(value);refreshPreview();});parent.addView(box);
    }
    private void rebuildControls(){
        int previousScroll=scroll.getScrollY();
        controls.removeAllViews();
        updateHideText();
        imageButton=button("Выбрать / заменить картинку",()->{if(!loading)actions.pickImage(this);});controls.addView(imageButton);
        if(!draft.image.isEmpty()){
            controls.addView(button("Удалить картинку",()->{draft.image="";draft.role=0;rebuildControls();refreshPreview();}));
            select(controls,"Картинка",new String[]{"Фон карточки","Логотип"},draft.role==2?1:0,value->draft.role=value==0?1:2);
            check(controls,"Показывать картинку целиком",draft.fit==1,value->draft.fit=value?1:0);
        }
        Button backgroundColor=button("Цвет фона"+(color.isEmpty()?" · по теме":" · "+color),()->actions.chooseColor("Цвет фона",color,value->{color=value;rebuildControls();refreshPreview();}));
        backgroundColor.setTag("background_color");controls.addView(backgroundColor);
        controls.addView(button(individualText?"Свернуть настройки текста ▴":"Текст по отдельности ▾",()->{individualText=!individualText;rebuildControls();}));
        if(individualText){
            check(controls,"Название",draft.showName,value->{draft.showName=value;updateHideText();});
            check(controls,"Номер карты",draft.showNumber,value->{draft.showNumber=value;updateHideText();});
            check(controls,"Тип кода",draft.showFormat,value->{draft.showFormat=value;updateHideText();});
            controls.addView(button("Цвет текста",()->actions.chooseColor("Цвет текста",draft.textColor,value->{draft.textColor=value;refreshPreview();})));
        }
        controls.addView(button("Сбросить оформление",()->{if(loading)return;draft=new CardAppearance.Builder();color="";rebuildControls();refreshPreview();}));
        scroll.post(()->scroll.scrollTo(0,previousScroll));
    }
    private void updateHideText(){
        updatingText=true;hideText.setChecked(!draft.showName&&!draft.showNumber&&!draft.showFormat);updatingText=false;
    }
    private CardAppearance currentAppearance(){
        CardAppearance.Builder simple=new CardAppearance.Builder(draft.build());
        simple.zoom=100;simple.focusX=50;simple.focusY=50;simple.opacity=100;simple.fontSize=0;simple.cornerRadius=0;simple.alignment=0;
        simple.shade=simple.showName||simple.showNumber||simple.showFormat?45:0;
        CardAppearance style=simple.build();
        CardAppearance.Builder result=new CardAppearance.Builder(base);
        if(!draft.image.equals(originalImage.image)||draft.role!=originalImage.role||draft.fit!=originalImage.fit
                ||!style.sameStyle(originalStyle)||!color.equals(originalColor))
            result.setVariant(previewMode,new CardAppearance.ImageVariant(draft.image,draft.role,draft.fit,imageUpdated,imageRevision,style,color));
        return result.build();
    }
    private void refreshPreview(){
        preview.removeAllViews();
        CardTileView tile=new CardTileView(activity,name,code,format,favorite,color,currentAppearance(),previewMode,false,surface,ink);tile.setTag("preview");
        int listWidth=activity.getResources().getDisplayMetrics().widthPixels-dp(44);
        int cardWidth=previewMode==2?listWidth/2-dp(8):listWidth;
        preview.addView(new CardPreviewLayout(activity,tile,cardWidth,previewMode==2?1.75f:1f),new LinearLayout.LayoutParams(-1,-2));
    }
}
