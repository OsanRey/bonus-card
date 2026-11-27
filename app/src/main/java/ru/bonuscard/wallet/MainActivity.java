package ru.bonuscard.wallet;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.journeyapps.barcodescanner.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends ComponentActivity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private int green, ink, background, surface;
    private final List<Runnable> secretHiders = new ArrayList<>();
    private CardStore store;
    private Vault vault;
    private SyncHistory syncHistory;
    private SyncDialog syncPanel;
    private static volatile String syncStage="",syncFailure="",syncSuccess="";
    private boolean syncPanelWasBusy;
    private final Runnable syncPanelRefresh=new Runnable(){
        @Override public void run(){
            if(syncPanel==null||!syncPanel.dialog.isShowing())return;
            if(syncPanelWasBusy&&!busy){try{cards=store.read();renderCards();}catch(Exception ignored){}}
            syncPanelWasBusy=busy;updateSyncPanel();
            if(busy)root.postDelayed(this,350);
        }
    };
    private List<Card> cards = new ArrayList<>();
    private LinearLayout root;
    private GridLayout list;
    private ScrollView cardsScroll;
    private int cardViewMode;
    private String draggingCardId;
    private View draggingTile;
    private float dragViewportY;
    private float dragViewportX;
    private boolean dragDropped;
    private final Runnable dragAutoScroll=new Runnable(){
        @Override public void run(){
            if(draggingCardId==null||cardsScroll==null)return;
            int edge=dp(64),direction=dragViewportY<edge?-1:dragViewportY>cardsScroll.getHeight()-edge?1:0;
            if(direction!=0){cardsScroll.scrollBy(0,direction*dp(12));moveDraggedTile(dragViewportY+cardsScroll.getScrollY(),dragViewportX);}
            list.postDelayed(this,24);
        }
    };
    private TextView status;
    private static volatile boolean busy;
    private boolean healthy = true;
    private boolean editingCards;
    private final androidx.activity.OnBackPressedCallback editBack=new androidx.activity.OnBackPressedCallback(false){
        @Override public void handleOnBackPressed(){setEditingCards(false);}
    };
    private boolean readingImage;
    private Uri pendingImage;
    private ArtworkEditor artworkTarget;
    private ArtworkEditor openArtwork;
    private ArtworkCropDialog openCrop;
    private String query = "", message = "Карты доступны без интернета";
    private final ActivityResultLauncher<ScanOptions> scanner = registerForActivityResult(new ScanContract(), result -> {
        if (result.getContents() != null) editor(null, result.getContents(), result.getFormatName());
    });
    private final ActivityResultLauncher<String> imagePicker=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{
        if(uri!=null)importImage(uri);
    });
    private final ActivityResultLauncher<String> artworkPicker=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{
        ArtworkEditor target=artworkTarget;artworkTarget=null;
        if(uri==null||target==null||!target.isShowing())return;
        target.loading(true);
        executor.execute(()->{
            try{
                ArtworkImages.CropSource source=ArtworkImages.preview(getContentResolver(),uri);
                runOnUiThread(()->{
                    if(isDestroyed()||!target.isShowing())return;
                    target.loading(false);
                    openCrop=new ArtworkCropDialog(this,source,target.cropAspect(),target.cropCorners(),new ArtworkCropDialog.Actions(){
                        public void save(Rect selected){
                            ArtworkCropDialog crop=openCrop;target.loading(true);
                            executor.execute(()->{
                                try{
                                    String encoded=ArtworkImages.crop(getContentResolver(),source,selected,target.cropCorners());
                                    runOnUiThread(()->{if(!isDestroyed()&&target.isShowing()){target.imageLoaded(encoded);crop.done();openCrop=null;}});
                                }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{
                                    if(!isDestroyed()&&crop.isShowing()){target.loading(false);crop.failure(e instanceof ArtworkImages.CropSizeException?e.getMessage():"Не удалось сохранить фрагмент. Попробуйте другую область или картинку.");}
                                });}
                            });
                        }
                        public void cancelled(){target.loading(false);openCrop=null;}
                    });openCrop.show();
                });
            }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(!isDestroyed()&&target.isShowing()){target.loading(false);error("Не удалось открыть картинку. Попробуйте другое изображение.");}});}
        });
    });

    @Override protected void attachBaseContext(Context base) {
        // Activity/AndroidX can access resources before onCreate. Select the resource
        // configuration before attaching the context, including on a cold launch.
        int themeMode = base.getSharedPreferences("appearance", MODE_PRIVATE).getInt("theme", 0);
        if (themeMode != 0) {
            android.content.res.Configuration override = new android.content.res.Configuration(base.getResources().getConfiguration());
            int nightMode = themeMode == 2 ? android.content.res.Configuration.UI_MODE_NIGHT_YES : android.content.res.Configuration.UI_MODE_NIGHT_NO;
            override.uiMode = (override.uiMode & ~android.content.res.Configuration.UI_MODE_NIGHT_MASK) | nightMode;
            base = base.createConfigurationContext(override);
        }
        super.attachBaseContext(base);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        green=getColor(R.color.wallet_accent);ink=getColor(R.color.wallet_ink);
        background=getColor(R.color.wallet_background);surface=getColor(R.color.wallet_surface);
        store = new CardStore(this); vault = new Vault(this);
        syncHistory=new SyncHistory(this,BuildConfig.YANDEX_CLIENT_ID);
        cardViewMode=getSharedPreferences("appearance",MODE_PRIVATE).getInt("card_view",0);
        editingCards=state!=null&&state.getBoolean("editing_cards",false);
        editBack.setEnabled(editingCards);getOnBackPressedDispatcher().addCallback(this,editBack);
        try { cards = store.read(); } catch (Exception e) { healthy = false; message = "Не удалось прочитать карты. Данные сохранены, запись отключена."; }
        home(); handleOAuth(getIntent());
        if(state!=null){String uri=state.getString("pending_card_image");if(uri!=null)importImage(Uri.parse(uri));}
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(ink); view.setPadding(0, dp(8), 0, dp(8)); return view;
    }
    private LinearLayout column() { LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL); return layout; }
    private Button button(String title, Runnable action) {
        Button b = new Button(this); b.setText(title); b.setAllCaps(false); b.setTextColor(green); b.setOnClickListener(v -> action.run()); return b;
    }
    private ImageButton overflowButton(String description) {
        ImageButton button=new ImageButton(this);
        button.setImageResource(R.drawable.ic_more_vert);button.setColorFilter(green);
        button.setContentDescription(description);
        android.util.TypedValue ripple=new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,ripple,true);
        button.setBackgroundResource(ripple.resourceId);
        button.setPadding(dp(12),dp(12),dp(12),dp(12));
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
        return button;
    }
    private void showAppMenu(View anchor) {
        PopupMenu menu=new PopupMenu(this,anchor,Gravity.END);
        if(editingCards)menu.getMenu().add(0,6,0,"Завершить редактирование");
        SubMenu editing=menu.getMenu().addSubMenu(0,3,0,"Редактирование карт");
        editing.add(0,10,0,"Добавить вручную");
        editing.add(0,11,1,"Сканировать камерой");
        editing.add(0,12,2,"Считать с картинки");
        boolean hasCards=cards.stream().anyMatch(c->!c.deleted);
        editing.add(0,13,3,editingCards?"Завершить редактирование":"Изменить карту").setEnabled(hasCards);
        editing.add(0,14,4,"Удалить карту").setEnabled(hasCards);
        SubMenu appearance=menu.getMenu().addSubMenu(0,4,1,"Оформление");
        appearance.add(0,1,0,"Тема приложения");
        appearance.add(0,5,1,"Вид карт");
        menu.getMenu().add(0,2,2,"Яндекс Диск · синхронизация");
        menu.setOnMenuItemClickListener(item->{
            if(item.getItemId()==1){chooseTheme();return true;}
            if(item.getItemId()==2){cloud();return true;}
            if(item.getItemId()==10){editor(null,"","CODE_128");return true;}
            if(item.getItemId()==11){scanCard();return true;}
            if(item.getItemId()==12){pickImage();return true;}
            if(item.getItemId()==13){setEditingCards(!editingCards);return true;}
            if(item.getItemId()==6){setEditingCards(false);return true;}
            if(item.getItemId()==14){selectCard(true);return true;}
            if(item.getItemId()==5){chooseCardView();return true;}
            return false;
        });menu.show();
    }
    private void home() {
        root = column(); root.setPadding(dp(22), dp(8), dp(22), 0); root.setBackgroundColor(background);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
                v.setPadding(dp(22) + bars.left, dp(8) + bars.top, dp(22) + bars.right, bars.bottom);
            } else v.setPadding(dp(22) + insets.getSystemWindowInsetLeft(), dp(8) + insets.getSystemWindowInsetTop(), dp(22) + insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(root); root.requestApplyInsets();
        LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(text("МОЙ КОШЕЛЁК",12),new LinearLayout.LayoutParams(0,-2,1));
        ImageButton more=overflowButton("Настройки и редактирование карт");
        more.setOnClickListener(v->showAppMenu(v));heading.addView(more);root.addView(heading);
        root.addView(text("Бонусные карты", 30));
        status = text("", 13); root.addView(status);refreshStatus();
        EditText search = new EditText(this); search.setSingleLine(true); search.setHint("Найти магазин или номер"); search.setText(query);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) { query=s.toString(); renderCards(); }
            public void afterTextChanged(Editable s) {}
        }); root.addView(search);
        cardsScroll=new ScrollView(this);list=new CardGridLayout(this);list.setColumnCount(cardViewMode==2?2:1);
        list.setOnDragListener(this::handleCardDrag);
        cardsScroll.addView(list,new ScrollView.LayoutParams(-1,-2));root.addView(cardsScroll,new LinearLayout.LayoutParams(-1,0,1));
        renderCards();
    }
    private boolean ready() {
        if (!healthy) { error("Хранилище недоступно. Исходный файл не изменён."); return false; }
        if (draggingCardId!=null) { Toast.makeText(this,"Сначала завершите перемещение карты",Toast.LENGTH_SHORT).show();return false; }
        if (readingImage) { Toast.makeText(this,"Распознаём коды на картинке…",Toast.LENGTH_SHORT).show();return false; }
        if (busy) { Toast.makeText(this,"Дождитесь завершения синхронизации",Toast.LENGTH_SHORT).show(); return false; } return true;
    }
    private void chooseTheme(){
        if(!ready())return;
        int selected=getSharedPreferences("appearance",MODE_PRIVATE).getInt("theme",0);
        new AlertDialog.Builder(this).setTitle("Тема приложения")
            .setSingleChoiceItems(new String[]{"Как на телефоне","Светлая","Тёмная"},selected,(dialog,which)->{
                if(!getSharedPreferences("appearance",MODE_PRIVATE).edit().putInt("theme",which).commit()){
                    error("Не удалось сохранить тему");return;
                }
                dialog.dismiss();if(which!=selected)recreate();
            }).setNegativeButton("Закрыть",null).show();
    }
    private void chooseCardView(){
        if(!ready())return;
        new AlertDialog.Builder(this).setTitle("Вид карт")
            .setSingleChoiceItems(new String[]{"Обычный","Компактный","По две в ряд"},cardViewMode,(dialog,which)->{
                if(!getSharedPreferences("appearance",MODE_PRIVATE).edit().putInt("card_view",which).commit()){
                    error("Не удалось сохранить вид карт");return;
                }
                cardViewMode=which;renderCards();cardsScroll.scrollTo(0,0);dialog.dismiss();
            }).setNegativeButton("Закрыть",null).show();
    }
    private void setEditingCards(boolean enabled){
        if(enabled&&!ready())return;
        if(!enabled)finishCardDrag();
        editingCards=enabled;editBack.setEnabled(enabled);refreshStatus();renderCards();
    }
    private void scanCard() {
        if (!ready()) return;
        scanner.launch(new ScanOptions()
                .setCaptureActivity(CardScannerActivity.class)
                .setDesiredBarcodeFormats(BarcodeCodec.FORMATS)
                .addExtra(com.google.zxing.client.android.Intents.Scan.SCAN_TYPE,
                        com.google.zxing.client.android.Intents.Scan.MIXED_SCAN)
                .setPrompt("Поместите весь код в рамку. Держите телефон в 15–25 см от карты.")
                .setBeepEnabled(false).setBarcodeImageEnabled(false).setOrientationLocked(false));
    }
    private void selectCard(boolean deleting){
        if(!ready())return;
        List<Card> available=new ArrayList<>();
        for(Card card:cards)if(!card.deleted)available.add(card);
        available.sort(Comparator.comparing(c->c.name.toLowerCase(Locale.ROOT)));
        if(available.isEmpty()){Toast.makeText(this,"Сначала добавьте карту",Toast.LENGTH_SHORT).show();return;}
        String[] labels=new String[available.size()];
        for(int i=0;i<available.size();i++){
            Card card=available.get(i);String value=card.code.replace('\n',' ').replace('\r',' ');
            if(value.length()>32)value=value.substring(0,32)+"…";
            labels[i]=card.name+" · "+value;
        }
        new AlertDialog.Builder(this).setTitle(deleting?"Удалить карту":"Изменить карту")
            .setItems(labels,(dialog,which)->{
                Card card=available.get(which);
                if(deleting)deleteCard(card);else editor(card,"",card.format);
            }).setNegativeButton("Отмена",null).show();
    }
    private void deleteCard(Card card){
        if(!ready())return;
        new AlertDialog.Builder(this).setMessage("Удалить карту «"+card.name+"»? Удаление передастся на другие устройства после синхронизации.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Удалить",(dialog,which)->{
                if(ready())save(Card.merge(cards,Collections.singletonList(card.change(card.name,card.code,card.format,card.favorite,true))));
            }).show();
    }
    private void pickImage(){if(ready())imagePicker.launch("image/*");}
    private void importImage(Uri uri){
        if(!ready())return;
        readingImage=true;pendingImage=uri;setStatus("Распознаём коды на картинке…");
        executor.execute(()->{
            try{
                List<Result> results=CardImageReader.read(getContentResolver(),uri);
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    readingImage=false;pendingImage=null;
                    if(results.isEmpty()){
                        setStatus("Код на картинке не найден");
                        error("Не удалось распознать код. Выберите более чёткую картинку или обрежьте её вокруг штрихкода / QR-кода, сохранив светлые поля вокруг него.");return;
                    }
                    setStatus("Картинка распознана · найдено кодов: "+results.size());
                    if(results.size()==1){Result result=results.get(0);editor(null,result.getText(),result.getBarcodeFormat().name());return;}
                    String[] labels=new String[results.size()];
                    for(int i=0;i<results.size();i++){
                        Result result=results.get(i);String value=result.getText().replace('\n',' ').replace('\r',' ');
                        if(value.length()>64)value=value.substring(0,64)+"…";
                        labels[i]=BarcodeCodec.label(result.getBarcodeFormat().name())+" · "+value;
                    }
                    new AlertDialog.Builder(this).setTitle("Выберите код карты").setItems(labels,(dialog,which)->{
                        Result result=results.get(which);editor(null,result.getText(),result.getBarcodeFormat().name());
                    }).setNegativeButton("Отмена",null).show();
                });
            }catch(Exception | OutOfMemoryError e){
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    readingImage=false;pendingImage=null;setStatus("Не удалось прочитать картинку");
                    error("Не удалось открыть картинку. Попробуйте другой файл или скриншот с кодом.");
                });
            }
        });
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putBoolean("editing_cards",editingCards);
        if(readingImage&&pendingImage!=null)state.putString("pending_card_image",pendingImage.toString());
        super.onSaveInstanceState(state);
    }
    private void renderCards() {
        if (list==null) return;list.removeAllViews();list.setColumnCount(cardViewMode==2?2:1);
        List<Card> visible = new ArrayList<>(); String q=query.toLowerCase(Locale.ROOT);
        for (Card c:Card.ordered(cards)) if(c.name.toLowerCase(Locale.ROOT).contains(q)||c.code.contains(q))visible.add(c);
        if (visible.isEmpty()) {
            GridLayout.LayoutParams empty=new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED),GridLayout.spec(0,list.getColumnCount()));
            empty.width=ViewGroup.LayoutParams.MATCH_PARENT;
            list.addView(text(query.isEmpty()?"Все карты под рукой\n\nДобавьте первую карту через ⋮ → Редактирование карт.":"Ничего не найдено",20),empty);return;
        }
        for (Card c:visible) {
            boolean compact=cardViewMode==1,grid=cardViewMode==2;
            CardTileView tile=new CardTileView(this,c.name,c.code,c.format,c.favorite,c.color,c.appearance,cardViewMode,editingCards,surface,ink);
            GridLayout.LayoutParams params=new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED),GridLayout.spec(GridLayout.UNDEFINED));
            params.width=0;params.height=ViewGroup.LayoutParams.WRAP_CONTENT;
            params.setMargins(dp(grid?4:0),dp(compact||grid?4:8),dp(grid?4:0),dp(compact||grid?4:8));
            tile.setTag(c.id);
            tile.setOnLongClickListener(view->{
                if(!ready()||list.getChildCount()<2)return false;
                android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
                if(keyboard!=null)keyboard.hideSoftInputFromWindow(root.getWindowToken(),0);
                draggingCardId=c.id;draggingTile=view;dragDropped=false;
                boolean started=view.startDragAndDrop(ClipData.newPlainText("card",c.id),new View.DragShadowBuilder(view),c.id,0);
                if(started){view.setAlpha(.35f);view.setElevation(dp(6));}else finishCardDrag();
                return started;
            });
            tile.setOnClickListener(v->{if(editingCards)editor(c,"",c.format);else showCard(c);});list.addView(tile,params);
        }
    }
    private boolean handleCardDrag(View view,DragEvent event){
        if(draggingCardId==null||!draggingCardId.equals(event.getLocalState()))return false;
        switch(event.getAction()){
            case DragEvent.ACTION_DRAG_STARTED:return true;
            case DragEvent.ACTION_DRAG_LOCATION:
                dragViewportY=event.getY()-cardsScroll.getScrollY();
                dragViewportX=event.getX();
                moveDraggedTile(event.getY(),event.getX());
                list.removeCallbacks(dragAutoScroll);list.postDelayed(dragAutoScroll,24);return true;
            case DragEvent.ACTION_DRAG_EXITED:list.removeCallbacks(dragAutoScroll);return true;
            case DragEvent.ACTION_DROP:
                List<String> ids=new ArrayList<>();for(int i=0;i<list.getChildCount();i++)ids.add((String)list.getChildAt(i).getTag());
                List<String> previous=new ArrayList<>();String q=query.toLowerCase(Locale.ROOT);
                for(Card c:Card.ordered(cards))if(c.name.toLowerCase(Locale.ROOT).contains(q)||c.code.contains(q))previous.add(c.id);
                dragDropped=ids.equals(previous)||save(Card.reorder(cards,ids));return dragDropped;
            case DragEvent.ACTION_DRAG_ENDED:finishCardDrag();return true;
            default:return true;
        }
    }
    private void moveDraggedTile(float y,float x){
        if(draggingTile==null||draggingTile.getParent()!=list)return;
        int target=-1;float distance=Float.MAX_VALUE;
        for(int i=0;i<list.getChildCount();i++){
            View child=list.getChildAt(i);
            float dy=y-(child.getTop()+child.getHeight()/2f);
            float dx=x<0?0:x-(child.getLeft()+child.getWidth()/2f);
            float candidate=dy*dy+dx*dx;
            if(candidate<distance){distance=candidate;target=i;}
        }
        int old=list.indexOfChild(draggingTile);
        if(target>=0&&old!=target){list.removeView(draggingTile);list.addView(draggingTile,target);}
    }
    private void finishCardDrag(){
        if(list!=null)list.removeCallbacks(dragAutoScroll);
        if(draggingTile!=null){draggingTile.setAlpha(1f);draggingTile.setElevation(0);}
        boolean active=draggingCardId!=null;draggingCardId=null;draggingTile=null;
        if(active&&!dragDropped)renderCards();dragDropped=false;
    }
    private void editor(Card original, String scanned, String scannedFormat) {
        if (!ready()) return;
        LinearLayout form=column(); form.setPadding(dp(20),0,dp(20),0);
        EditText name=new EditText(this); name.setHint("Название магазина"); name.setSingleLine(); name.setText(original==null?"":original.name); form.addView(name);
        EditText code=new EditText(this); code.setHint("Номер или содержимое кода"); code.setSingleLine(); code.setText(original==null?scanned:original.code); form.addView(code);
        String[] formats=BarcodeCodec.FORMATS;
        Spinner format=new Spinner(this); format.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,BarcodeCodec.LABELS));
        String current=original==null?scannedFormat:original.format;
        for(int i=0;i<formats.length;i++) if(formats[i].equals(current)) format.setSelection(i);
        form.addView(text("Формат кода · определяется при распознавании",12)); form.addView(format);
        final String[] selectedColor={original==null?"":original.color};
        final CardAppearance[] selectedAppearance={original==null?CardAppearance.DEFAULT:original.appearance};
        LinearLayout appearancePreview=column();form.addView(appearancePreview);
        Runnable preview=()->{
            appearancePreview.removeAllViews();
            CardTileView tile=new CardTileView(this,name.getText().toString().trim().isEmpty()?"Название магазина":name.getText().toString(),
                    code.getText().toString(),formats[format.getSelectedItemPosition()],original!=null&&original.favorite,
                    selectedColor[0],selectedAppearance[0],cardViewMode,false,surface,ink);
            int width=getResources().getDisplayMetrics().widthPixels-dp(44);
            appearancePreview.addView(new CardPreviewLayout(this,tile,cardViewMode==2?width/2-dp(8):width,1f),new LinearLayout.LayoutParams(-1,-2));
        };preview.run();
        Button appearance=button("Оформление карточки",()->{
            ArtworkEditor artwork=new ArtworkEditor(this,name.getText().toString(),code.getText().toString(),formats[format.getSelectedItemPosition()],
                    original!=null&&original.favorite,selectedColor[0],selectedAppearance[0],cardViewMode,surface,ink,new ArtworkEditor.Actions(){
                public void pickImage(ArtworkEditor target){artworkTarget=target;artworkPicker.launch("image/*");}
                public void chooseColor(String title,String current,java.util.function.Consumer<String> result){chooseCardColor(title,current,result);}
                public void applied(String color,CardAppearance custom){selectedColor[0]=color;selectedAppearance[0]=custom;preview.run();}
            });openArtwork=artwork;artwork.show();
        });form.addView(appearance);
        CheckBox favorite=new CheckBox(this); favorite.setText("Избранная карта"); favorite.setChecked(original!=null&&original.favorite); form.addView(favorite);
        form.addView(text("ПИН-код карты · необязательно",13));
        EditText pin=new EditText(this);pin.setSingleLine(true);pin.setHint("ПИН-код");
        pin.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        pin.setSaveEnabled(false);pin.setText(original==null?"":original.pin);form.addView(pin);
        CheckBox reveal=new CheckBox(this);reveal.setText("Показать ПИН");
        reveal.setOnCheckedChangeListener((view,checked)->{
            int cursor=pin.getSelectionStart();
            pin.setTransformationMethod(checked?null:android.text.method.PasswordTransformationMethod.getInstance());
            pin.setSelection(Math.max(0,Math.min(cursor,pin.length())));
        });form.addView(reveal);
        Runnable hide=()->reveal.setChecked(false);secretHiders.add(hide);
        ScrollView editorScroll=new ScrollView(this);editorScroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(original==null?"Новая карта":"Изменить карту").setView(editorScroll).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        dialog.setOnDismissListener(d->secretHiders.remove(hide));
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if (!ready()) return;
            String n=name.getText().toString().trim(), value=code.getText().toString();
            if(n.isEmpty()){name.setError("Введите название");return;}
            if(value.trim().isEmpty()||value.length()>4096){code.setError("Введите код до 4096 символов");return;}
            String type=formats[format.getSelectedItemPosition()];
            try { BarcodeCodec.encode(value,type,800,BarcodeCodec.square(type)?800:300); }
            catch(Exception e){code.setError("Код не подходит для выбранного типа");return;}
            String pinValue=pin.getText().toString().trim();
            if(pinValue.length()>128){pin.setError("ПИН не должен быть длиннее 128 символов");return;}
            Card c=original==null?new Card(UUID.randomUUID().toString(),n,value,type,System.currentTimeMillis(),UUID.randomUUID().toString(),favorite.isChecked(),false,pinValue,Long.MAX_VALUE,0,"",selectedColor[0],selectedAppearance[0]):original.change(n,value,type,favorite.isChecked(),false,pinValue,selectedColor[0],selectedAppearance[0]);
            if(save(Card.merge(cards,Collections.singletonList(c)))) dialog.dismiss();
        })); dialog.show();
    }
    private boolean save(List<Card> next) {
        try { cards=store.mergeAndWrite(next); renderCards(); return true; }
        catch(Exception e){error(e instanceof CardStore.SizeLimitException?e.getMessage():"Не удалось сохранить карты. Предыдущие данные сохранены.");return false;}
    }
    private void chooseCardColor(String current,java.util.function.Consumer<String> selected){
        chooseCardColor("Цвет карточки",current,selected);
    }
    private void chooseCardColor(String title,String current,java.util.function.Consumer<String> selected){
        LinearLayout form=column();form.setPadding(dp(20),dp(4),dp(20),dp(8));
        TextView preview=text("Пример карточки",18);preview.setGravity(Gravity.CENTER);
        form.addView(preview,new LinearLayout.LayoutParams(-1,dp(56)));
        ColorPaletteView palette=new ColorPaletteView(this,current.isEmpty()?0xff5c9975:HexColor.parse(current));
        form.addView(palette,new LinearLayout.LayoutParams(-1,dp(240)));
        form.addView(text("Яркость цвета",13));
        SeekBar brightness=new SeekBar(this);brightness.setMax(100);brightness.setProgress(palette.getBrightness());form.addView(brightness);
        LinearLayout hexRow=new LinearLayout(this);hexRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText hex=new EditText(this);hex.setSingleLine(true);hex.setHint("#315B49");hex.setContentDescription("HEX-код цвета");
        hex.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hexRow.addView(hex,new LinearLayout.LayoutParams(0,-2,1));
        hexRow.addView(button("Применить HEX",()->{
            try{palette.setColor(HexColor.parse(hex.getText().toString()));hex.setError(null);}
            catch(IllegalArgumentException e){hex.setError("Например, #315B49");}
        }));form.addView(hexRow);
        palette.setListener(chosen->{
            GradientDrawable background=new GradientDrawable();background.setColor(chosen);background.setCornerRadius(dp(14));preview.setBackground(background);preview.setTextColor(HexColor.foreground(chosen));
            hex.setText(HexColor.format(chosen));brightness.setProgress(palette.getBrightness());
        });
        brightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean fromUser){if(fromUser)palette.setBrightness(progress);}
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });palette.setColor(palette.getColor());
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        new AlertDialog.Builder(this).setTitle(title).setView(scroll)
            .setPositiveButton("Выбрать",(dialog,which)->selected.accept(HexColor.format(palette.getColor())))
            .setNeutralButton("Цвет текста".equals(title)?"Автоматически":"По теме",(dialog,which)->selected.accept(""))
            .setNegativeButton("Отмена",null).show();
    }
    private void showCard(Card c) {
        final AlertDialog[] parent = new AlertDialog[1];
        LinearLayout content=column(); content.setPadding(dp(20),dp(10),dp(20),dp(10));
        BarcodeDisplayView image=new BarcodeDisplayView(this,c.code,c.format);
        content.addView(image,new LinearLayout.LayoutParams(-1,dp(BarcodeCodec.square(c.format)?300:170)));
        content.addView(new CodeValueView(this,c.code,ink));
        Runnable hidePin=()->{};
        if(!c.pin.isEmpty()){
            final boolean[] revealed={false};
            Button pin=button("ПИН: •••• · показать",()->{});pin.setSaveEnabled(false);
            hidePin=()->{revealed[0]=false;pin.setText("ПИН: •••• · показать");};
            pin.setOnClickListener(v->{revealed[0]=!revealed[0];pin.setText(revealed[0]?"ПИН: "+c.pin+" · скрыть":"ПИН: •••• · показать");});
            content.addView(pin);
        }
        Runnable hide=hidePin;secretHiders.add(hide);
        LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(20),dp(8),dp(8),0);
        heading.addView(text(c.name,22),new LinearLayout.LayoutParams(0,-2,1));
        ImageButton more=overflowButton("Действия с картой");heading.addView(more);
        more.setOnClickListener(v->{
            PopupMenu menu=new PopupMenu(this,v,Gravity.END);
            menu.getMenu().add(0,1,0,"Изменить карту");
            menu.getMenu().add(0,2,1,"Удалить карту");
            menu.setOnMenuItemClickListener(item->{
                if(!ready())return true;
                if(item.getItemId()==1){parent[0].dismiss();editor(c,"",c.format);return true;}
                if(item.getItemId()==2){
                    parent[0].dismiss();
                    deleteCard(c);
                    return true;
                }return false;
            });menu.show();
        });
        ScrollView cardScroll=new ScrollView(this);cardScroll.addView(content);
        AlertDialog dialog=new AlertDialog.Builder(this).setCustomTitle(heading).setView(cardScroll).setPositiveButton("Закрыть",null).create(); parent[0]=dialog;
        dialog.setOnDismissListener(d->{hide.run();secretHiders.remove(hide);});
        // Install the content and set the final window size before its first frame.
        // Resizing in onShow caused a second layout and barcode regeneration on screen.
        dialog.create();
        Window window=dialog.getWindow();
        WindowManager.LayoutParams attributes=window.getAttributes();
        attributes.width=WindowManager.LayoutParams.MATCH_PARENT;
        attributes.height=WindowManager.LayoutParams.WRAP_CONTENT;
        attributes.screenBrightness=1f;
        attributes.windowAnimations=R.style.CardDialogAnimation;
        window.setAttributes(attributes);
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(root.getWindowToken(),0);
        dialog.show();
    }
    private void cloud() {
        if(!healthy||readingImage||draggingCardId!=null){ready();return;}
        try {
            vault.bindToClient(BuildConfig.YANDEX_CLIENT_ID);
            if(syncPanel!=null&&syncPanel.dialog.isShowing()){updateSyncPanel();return;}
            syncPanel=new SyncDialog(this,new SyncDialog.Actions(){
                public void primary(){
                    if(busy)return;
                    try{if(vault.get("token")==null)connectYandex();else synchronize();}
                    catch(Exception e){error("Не удалось открыть вход в Яндекс");}
                }
                public void disconnect(){
                    if(busy)return;
                    new AlertDialog.Builder(MainActivity.this).setTitle("Выйти из Яндекса?")
                        .setMessage("Карты останутся на телефоне и на Диске. Если затем войти в другой аккаунт, локальные карты при синхронизации сохранятся в его облаке.")
                        .setNegativeButton("Отмена",null).setPositiveButton("Выйти",(dialog,which)->{
                            try{vault.put("token",null);vault.put("verifier",null);vault.put("state",null);syncHistory.clear();syncFailure="";syncSuccess="";
                                setStatus("Яндекс отключён · карты доступны на телефоне");updateSyncPanel();}
                            catch(Exception e){error("Не удалось выйти");}
                        }).show();
                }
                public void closed(){root.removeCallbacks(syncPanelRefresh);syncPanel=null;}
            });
            syncPanel.dialog.show();syncPanelWasBusy=busy;syncPanelRefresh.run();
        }catch(Exception e){error("Не удалось прочитать данные входа");}
    }
    private void connectYandex()throws Exception{
        if(vault.get("verifier")!=null&&manualOAuth())new AlertDialog.Builder(this).setTitle("Подключение Яндекса")
            .setMessage("Если Яндекс уже показал код, введите его здесь. Код действует 10 минут.")
            .setPositiveButton("Ввести код",(dialog,which)->showCodeDialog())
            .setNeutralButton("Начать заново",(dialog,which)->{try{login();}catch(Exception e){error("Не удалось открыть вход в Яндекс");}})
            .setNegativeButton("Отмена",null).show();
        else login();
    }
    private void updateSyncPanel(){
        if(syncPanel==null||!syncPanel.dialog.isShowing())return;
        try{
            boolean connected=vault.get("token")!=null;int pending;
            try{pending=syncHistory.pending(cards);}catch(Exception e){pending=-1;}
            syncPanel.update(connected,busy,SyncHistory.active(cards),pending,syncHistory.lastSuccess(),syncStage,syncSuccess,syncFailure);
        }catch(Exception e){error("Не удалось обновить состояние синхронизации");}
    }
    private void syncProgress(String stage){
        syncStage=stage;
        runOnUiThread(()->{if(!isDestroyed()){setStatus(stage);updateSyncPanel();}});
    }
    private void login() throws Exception {
        if(BuildConfig.YANDEX_CLIENT_ID.isEmpty()){error("Для подключения Яндекса разработчику нужно указать Client ID. Инструкция находится в README проекта. Карты можно хранить на телефоне уже сейчас.");return;}
        syncFailure="";syncSuccess="";
        if(syncPanel!=null)syncPanel.dialog.dismiss();
        String state=UUID.randomUUID().toString(), verifier=UUID.randomUUID().toString()+UUID.randomUUID();
        vault.put("verifier",verifier);vault.put("state",state);
        String challenge=android.util.Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)),android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING);
        Uri url=Uri.parse("https://oauth.yandex.ru/authorize").buildUpon().appendQueryParameter("response_type","code").appendQueryParameter("client_id",BuildConfig.YANDEX_CLIENT_ID)
            .appendQueryParameter("redirect_uri",BuildConfig.YANDEX_REDIRECT_URI).appendQueryParameter("scope","cloud_api:disk.app_folder").appendQueryParameter("state",state).appendQueryParameter("code_challenge",challenge).appendQueryParameter("code_challenge_method","S256").build();
        startActivity(new Intent(Intent.ACTION_VIEW,url));
        if(manualOAuth()) showCodeDialog();
    }
    private boolean manualOAuth(){return "https://oauth.yandex.ru/verification_code".equals(BuildConfig.YANDEX_REDIRECT_URI);}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleOAuth(intent);}
    private void handleOAuth(Intent intent){
        Uri uri=intent.getData();
        if(uri==null || manualOAuth() || !"bonuscard".equals(uri.getScheme()) || !"oauth".equals(uri.getHost()))return;
        intent.setData(null);
        try{
            vault.bindToClient(BuildConfig.YANDEX_CLIENT_ID);
            String expected=vault.get("state");
            if(expected==null || !expected.equals(uri.getQueryParameter("state")) || busy){error("Запрос входа устарел. Начните вход заново.");return;}
            String code=uri.getQueryParameter("code");
            if(code==null || code.trim().isEmpty()){error("Вход в Яндекс отменён. Вы можете попробовать снова.");return;}
            vault.put("state",null);exchangeCode(code);
        }catch(Exception e){error("Не удалось завершить вход. Попробуйте снова.");}
    }
    private void showCodeDialog(){
        EditText input=new EditText(this);
        input.setHint("Код со страницы Яндекса");input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout form=column();form.setPadding(dp(20),0,dp(20),0);form.addView(input);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Код подтверждения Яндекса")
            .setMessage("Разрешите доступ в браузере, скопируйте показанный код и вернитесь сюда. Код действует 10 минут.")
            .setView(form).setNegativeButton("Позже",null).setPositiveButton("Подключить",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String code=input.getText().toString().trim();
            if(code.isEmpty() || code.length()>4096 || code.matches("(?s).*\\s.*")){input.setError("Вставьте код со страницы Яндекса целиком, без пробелов");return;}
            if(!ready())return;
            dialog.dismiss();exchangeCode(code);
        }));dialog.show();
    }
    private void exchangeCode(String code){
        try{
            String verifier=vault.get("verifier");
            if(verifier==null)throw new Exception();
            busy=true;syncStage="Завершаем вход в Яндекс…";setStatus(syncStage);
            executor.execute(()->{try{
                String body="grant_type=authorization_code&code="+Http.encode(code)+"&client_id="+Http.encode(BuildConfig.YANDEX_CLIENT_ID)+"&code_verifier="+Http.encode(verifier);
                JSONObject response=new JSONObject(Http.request("POST","https://oauth.yandex.ru/token",null,body,"application/x-www-form-urlencoded"));
                vault.put("token",response.getString("access_token"));
                syncHistory.clear();
                vault.put("verifier",null);
                vault.put("state",null);
                runOnUiThread(()->{busy=false;syncStage="";setStatus("Яндекс подключён · можно синхронизировать карты");if(!isFinishing()&&!isDestroyed())cloud();});
            }catch(Exception e){runOnUiThread(()->{busy=false;setStatus("Вход не завершён");error("Не удалось войти. Проверьте интернет и код подтверждения. Если прошло 10 минут, начните вход заново.");});}});
        }catch(Exception e){error("Запрос входа устарел. Начните вход заново.");}
    }
    private void synchronize(){
        if(!ready())return;
        try{
            vault.bindToClient(BuildConfig.YANDEX_CLIENT_ID);
            String token=vault.get("token");if(token==null){login();return;}
            String device=getPreferences(MODE_PRIVATE).getString("device",null);
            if(device==null){device=UUID.randomUUID().toString();if(!getPreferences(MODE_PRIVATE).edit().putString("device",device).commit())throw new Exception();}
            String deviceId=device;List<Card> snapshot=new ArrayList<>(cards);busy=true;syncFailure="";syncSuccess="";
            syncProgress("Подключаемся к Яндекс Диску");
            executor.execute(()->{try{
                List<Card> merged=new YandexDisk(token).synchronize(snapshot,deviceId,this::syncProgress);
                syncProgress("Сохраняем изменения на телефоне");
                runOnUiThread(()->{
                    try{
                        cards=store.mergeAndWrite(merged);renderCards();
                        syncSuccess=SyncHistory.result(snapshot,merged);
                        try{syncHistory.record(merged);}catch(Exception e){syncSuccess+="\nОбмен выполнен, но время синхронизации сохранить не удалось.";}
                        setStatus("Синхронизировано · "+java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new Date()));
                    }catch(Exception e){syncFailure="Карты отправлены в облако, но обновить данные на телефоне не удалось. Проверьте свободное место и повторите синхронизацию.";setStatus("Не удалось сохранить полученные карты");}
                    finally{busy=false;syncStage="";refreshStatus();updateSyncPanel();}
                });
            }catch(Exception e){runOnUiThread(()->{
                busy=false;syncStage="";syncFailure=syncError(e);
                if(e instanceof Http.Failure&&((Http.Failure)e).status==401){try{vault.put("token",null);}catch(Exception ignored){}}
                setStatus("Обмен не завершён · карты сохранены на телефоне");updateSyncPanel();
                if(syncPanel==null&&!isFinishing()&&!isDestroyed())cloud();
            });}});
        }catch(Exception e){error("Не удалось начать синхронизацию");}
    }
    private String syncError(Exception error){
        if(error instanceof CardStore.SizeLimitException)return error.getMessage();
        if(error instanceof Http.Failure){
            int status=((Http.Failure)error).status;
            if(status==401)return "Доступ к Яндексу истёк или был отозван. Подключите аккаунт заново.";
            if(status==403)return "Яндекс не разрешил доступ к папке приложения. Проверьте разрешение или переподключите аккаунт.";
            if(status==507)return "На Яндекс Диске недостаточно свободного места. Освободите место и повторите обмен.";
            if(status==429)return "Слишком много запросов к Яндексу. Подождите немного и повторите.";
            if(status>=500)return "Яндекс Диск временно недоступен. Попробуйте позже.";
            if(status==404)return "Облачная копия изменилась во время обмена. Повторите синхронизацию.";
        }
        if(error instanceof java.net.SocketTimeoutException)return "Яндекс не ответил вовремя. Проверьте интернет и повторите обмен.";
        if(error instanceof java.net.UnknownHostException||error instanceof java.net.ConnectException||error instanceof javax.net.ssl.SSLException)
            return "Не удалось подключиться к Яндекс Диску. Проверьте интернет и повторите обмен.";
        if(error.getMessage()!=null&&error.getMessage().startsWith("Обновите приложение"))return "В облаке есть данные новой версии. Обновите приложение на этом телефоне.";
        if(error instanceof org.json.JSONException||error instanceof IllegalArgumentException)return "Не удалось прочитать одну из облачных копий. Карты на телефоне не изменены.";
        return "Обмен не завершён. Проверьте соединение и повторите. Карты на телефоне сохранены.";
    }
    private void refreshStatus(){if(status!=null)status.setText(busy&&!syncStage.isEmpty()?syncStage:editingCards?"Режим редактирования · нажмите нужную карту. «Назад» — завершить.":message);}
    private void setStatus(String value){message=value;refreshStatus();}
    @Override protected void onResume(){
        super.onResume();
        if(store!=null&&!busy&&!readingImage&&draggingCardId==null){try{cards=store.read();renderCards();}catch(Exception ignored){}}
    }
    @Override protected void onPause(){finishCardDrag();for(Runnable hide:new ArrayList<>(secretHiders))hide.run();super.onPause();}
    private void error(String value){if(!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle("Мои карты").setMessage(value).setPositiveButton("Понятно",null).show();}
    @Override protected void onDestroy(){if(root!=null)root.removeCallbacks(syncPanelRefresh);if(syncPanel!=null)syncPanel.dialog.dismiss();
        if(openCrop!=null&&openCrop.isShowing())openCrop.dialog.dismiss();if(openArtwork!=null&&openArtwork.isShowing())openArtwork.dialog.dismiss();
        executor.shutdown();super.onDestroy();}
}
