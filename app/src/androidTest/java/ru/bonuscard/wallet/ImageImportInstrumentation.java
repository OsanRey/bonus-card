package ru.bonuscard.wallet;

import android.app.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import com.google.zxing.Result;
import com.google.zxing.common.BitMatrix;
import java.io.*;
import java.util.*;

/** Device regression checks without third-party test frameworks or touching user cards. */
public final class ImageImportInstrumentation extends Instrumentation {
    private String artworkFixture="";
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}
    @Override public void onStart(){
        Bundle output=new Bundle();
        try{
            readPng("QR_CODE","Карта 00123",false,false,500);
            readPng("QR_CODE","TRANSPARENT",true,false,500);
            readPng("QR_CODE","INVERTED",false,true,500);
            readPng("DATA_MATRIX","MATRIX-001",false,false,500);
            readPng("AZTEC","AZTEC-001",false,false,500);
            readPng("QR_CODE","LARGE-IMAGE",false,false,3000);
            blankPng();
            int displayChecks=0;
            for(int width:new int[]{641,900,1000,1100}){
                display("5901234123457",width);displayChecks++;
            }
            for(Card card:new CardStore(getTargetContext()).read()){
                if(!card.deleted&&card.name.toLowerCase(Locale.ROOT).contains("европ")&&"EAN_13".equals(card.format)){
                    display(card.code,1000);displayChecks++;
                }
            }
            appearanceAndStorage();
            customArtwork();
            syncFeedback();
            codeValueDisplay();
            output.putString("stream","PASS: image import, "+displayChecks+" EAN displays, palette/grid/migration, native lossless crop, artwork rendering/serialization, hidden text and sync states\n");
            finish(Activity.RESULT_OK,output);
        }catch(Throwable e){output.putString("stream","FAIL: "+e+"\n");finish(Activity.RESULT_CANCELED,output);}
    }
    private void codeValueDisplay()throws Exception{
        runOnMainSync(()->{
            CodeValueView shortView=new CodeValueView(getTargetContext(),"0012345678901",Color.BLACK);
            android.widget.TextView number=shortView.findViewWithTag("code_value");
            if(number.getVisibility()!=android.view.View.VISIBLE||!number.getText().toString().equals("0012345678901")||shortView.findViewWithTag("code_value_toggle")!=null)
                throw new AssertionError("Short card number must remain fully visible, including leading zeros");
            String payload="TEST-QR;"+String.join("",Collections.nCopies(40,"0123456789"));
            CodeValueView longView=new CodeValueView(getTargetContext(),payload,Color.BLACK);
            android.widget.TextView text=longView.findViewWithTag("code_value");
            android.widget.Button toggle=longView.findViewWithTag("code_value_toggle");
            if(text.getVisibility()!=android.view.View.GONE||toggle==null)throw new AssertionError("Long QR payload must start collapsed");
            toggle.performClick();
            if(text.getVisibility()!=android.view.View.VISIBLE||!text.getText().toString().equals(payload)||!text.isTextSelectable())throw new AssertionError("Expansion must expose the exact full payload for copying");
            toggle.performClick();
            if(text.getVisibility()!=android.view.View.GONE)throw new AssertionError("Payload must collapse again");
            CodeValueView reopened=new CodeValueView(getTargetContext(),payload,Color.BLACK);
            if(reopened.findViewWithTag("code_value").getVisibility()!=android.view.View.GONE)throw new AssertionError("Reopened payload must start collapsed");
        });
    }
    private void customArtwork()throws Exception{
        File file=File.createTempFile("artwork-regression-",".png",getTargetContext().getCacheDir());
        Bitmap original=Bitmap.createBitmap(2400,1200,Bitmap.Config.ARGB_8888);
        Canvas sourceCanvas=new Canvas(original);sourceCanvas.drawColor(Color.TRANSPARENT);Paint paint=new Paint();paint.setColor(Color.RED);sourceCanvas.drawRect(0,0,800,1200,paint);
        paint.setColor(Color.GREEN);sourceCanvas.drawRect(800,0,1600,1200,paint);paint.setColor(Color.BLUE);sourceCanvas.drawRect(1600,0,2400,1200,paint);
        try{
            try(OutputStream output=new FileOutputStream(file)){original.compress(Bitmap.CompressFormat.PNG,100,output);}
            ArtworkImages.CropSource source=ArtworkImages.preview(getTargetContext().getContentResolver(),Uri.fromFile(file));
            if(source.width!=2400||source.height!=1200||source.preview.getWidth()>1600)throw new AssertionError("Crop preview must retain native dimensions separately");
            Rect selected=new Rect(400,100,1800,700);
            String encoded=ArtworkImages.crop(getTargetContext().getContentResolver(),source,selected);
            artworkFixture=encoded;
            byte[] bytes=android.util.Base64.decode(encoded,android.util.Base64.NO_WRAP);
            Bitmap saved=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
            try{
                if(saved.getWidth()!=1400||saved.getHeight()!=600)throw new AssertionError("Selected fragment must not be resized");
                if(saved.getPixel(0,0)!=original.getPixel(400,100)||saved.getPixel(600,300)!=original.getPixel(1000,400)||saved.getPixel(1399,599)!=original.getPixel(1799,699))throw new AssertionError("Lossless crop changed source pixels");
            }finally{saved.recycle();}
            String rounded=ArtworkImages.crop(getTargetContext().getContentResolver(),source,selected,.18f);
            Bitmap masked=ArtworkImages.decode(rounded);
            if(masked==null||Color.alpha(masked.getPixel(0,0))!=0||Color.alpha(masked.getPixel(masked.getWidth()/2,masked.getHeight()/2))!=255)throw new AssertionError("Card-shaped crop must retain transparent rounded corners");
            CardAppearance.Builder style=new CardAppearance.Builder();style.image=encoded;style.role=1;style.fit=1;style.shade=0;style.showName=false;style.showNumber=false;style.showFormat=false;
            style.focusX=20;style.focusY=70;style.cornerRadius=12;
            Card custom=new Card("artwork","Тест","5901234123457","EAN_13",1,"a",false,false,"0012",1,2,"r","#315B49",style.build());
            Card restored=CardStore.decode(CardStore.encode(Collections.singletonList(custom))).get(0);
            if(!restored.appearance.image.equals(encoded)||restored.appearance.showName||restored.appearance.focusX!=20||restored.appearance.cornerRadius!=12)throw new AssertionError("Artwork must round-trip through cloud JSON");
            org.json.JSONObject legacy=new org.json.JSONObject(CardStore.encode(Collections.singletonList(custom))).put("version",3);
            if(!CardStore.decode(legacy.toString()).get(0).appearance.image.isEmpty())throw new AssertionError("Legacy cards must keep default artwork");
            runOnMainSync(()->{
                CardTileView tile=new CardTileView(getTargetContext(),custom.name,custom.code,custom.format,false,custom.color,custom.appearance,2,false,Color.WHITE,Color.BLACK);
                tile.measure(android.view.View.MeasureSpec.makeMeasureSpec(640,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(0,android.view.View.MeasureSpec.UNSPECIFIED));
                tile.layout(0,0,640,tile.getMeasuredHeight());
                if(countTexts(tile)!=0)throw new AssertionError("Image-only card must hide text");
                Bitmap screenshot=Bitmap.createBitmap(640,tile.getMeasuredHeight(),Bitmap.Config.ARGB_8888);tile.draw(new Canvas(screenshot));screenshot.recycle();
                for(int mode=0;mode<3;mode++){
                    CardTileView ordinary=new CardTileView(getTargetContext(),custom.name,custom.code,custom.format,false,"",CardAppearance.DEFAULT,mode,false,Color.WHITE,Color.BLACK);
                    CardTileView artwork=new CardTileView(getTargetContext(),custom.name,custom.code,custom.format,false,custom.color,custom.appearance,mode,false,Color.WHITE,Color.BLACK);
                    CardTileView editing=new CardTileView(getTargetContext(),custom.name,custom.code,custom.format,false,custom.color,custom.appearance,mode,true,Color.WHITE,Color.BLACK);
                    int width=android.view.View.MeasureSpec.makeMeasureSpec(640,android.view.View.MeasureSpec.EXACTLY),height=android.view.View.MeasureSpec.makeMeasureSpec(0,android.view.View.MeasureSpec.UNSPECIFIED);
                    ordinary.measure(width,height);artwork.measure(width,height);editing.measure(width,height);
                    if(ordinary.getMeasuredHeight()!=artwork.getMeasuredHeight()||ordinary.getMeasuredHeight()!=editing.getMeasuredHeight())throw new AssertionError("Card shape must not change after customization, hiding text or editing");
                }
                for(int mode=0;mode<3;mode++){
                    android.widget.FrameLayout host=new android.widget.FrameLayout(getTargetContext());
                    float aspect=CardTileView.cardAspect(getTargetContext(),mode);
                    ArtworkCropView crop=new ArtworkCropView(getTargetContext(),source.preview,2400,1200,aspect,CardTileView.cornerFraction(getTargetContext(),mode));host.addView(crop,new android.widget.FrameLayout.LayoutParams(640,480));
                    host.measure(android.view.View.MeasureSpec.makeMeasureSpec(640,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(480,android.view.View.MeasureSpec.EXACTLY));host.layout(0,0,640,480);
                    RectF frame=crop.windowBounds();Rect before=crop.selection();
                    if(Math.abs(frame.width()/frame.height()-aspect)>.001)throw new AssertionError("Crop window must match selected card view");
                    crop.setZoom(2);Rect zoomed=crop.selection();
                    if(zoomed.width()>=before.width()||!frame.equals(crop.windowBounds()))throw new AssertionError("Zoom must move the image behind a fixed frame");
                    long now=android.os.SystemClock.uptimeMillis();
                    for(int gesture:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_MOVE,android.view.MotionEvent.ACTION_UP}){
                        android.view.MotionEvent event=android.view.MotionEvent.obtain(now,now,gesture,320+(gesture==android.view.MotionEvent.ACTION_DOWN?0:30),240+(gesture==android.view.MotionEvent.ACTION_DOWN?0:20),0);crop.onTouchEvent(event);event.recycle();
                    }
                    Rect moved=crop.selection();
                    if(moved.equals(zoomed)||!frame.equals(crop.windowBounds())||Math.abs(moved.width()-moved.height()*aspect)>aspect+2)throw new AssertionError("Dragging must pan the selected source region, not resize the card frame");
                    crop.reset();if(!before.equals(crop.selection()))throw new AssertionError("Reset must restore the centered card crop");
                    pinch(crop);if(crop.getZoom()<=1.1f||!frame.equals(crop.windowBounds()))throw new AssertionError("Two-finger pinch must zoom the picture with a fixed frame");
                }
            });
            // A transparent logo must not acquire a white or black background during export.
            original.eraseColor(Color.TRANSPARENT);sourceCanvas.drawRect(100,100,200,200,paint);
            try(OutputStream output=new FileOutputStream(file)){original.compress(Bitmap.CompressFormat.PNG,100,output);}
            ArtworkImages.CropSource alphaSource=ArtworkImages.preview(getTargetContext().getContentResolver(),Uri.fromFile(file));
            String logo=ArtworkImages.crop(getTargetContext().getContentResolver(),alphaSource,new Rect(0,0,300,300));
            Bitmap alpha=ArtworkImages.decode(logo);if(alpha==null||Color.alpha(alpha.getPixel(0,0))!=0)throw new AssertionError("Logo transparency must survive crop");
            rotatedPhoto();
        }finally{original.recycle();if(!file.delete())file.deleteOnExit();}
    }
    private static void pinch(ArtworkCropView view){
        long start=android.os.SystemClock.uptimeMillis();
        int minimum=android.os.Build.VERSION.SDK_INT>=29?android.view.ViewConfiguration.get(view.getContext()).getScaledMinimumScalingSpan():Math.round(160*view.getResources().getDisplayMetrics().density);
        int initial=Math.max(80,minimum/2+40);
        android.view.MotionEvent down=android.view.MotionEvent.obtain(start,start,android.view.MotionEvent.ACTION_DOWN,320-initial,240,0);view.onTouchEvent(down);down.recycle();
        android.view.MotionEvent.PointerProperties[] properties=new android.view.MotionEvent.PointerProperties[2];
        android.view.MotionEvent.PointerCoords[] coords=new android.view.MotionEvent.PointerCoords[2];
        for(int i=0;i<2;i++){properties[i]=new android.view.MotionEvent.PointerProperties();properties[i].id=i;properties[i].toolType=android.view.MotionEvent.TOOL_TYPE_FINGER;coords[i]=new android.view.MotionEvent.PointerCoords();coords[i].y=240;coords[i].pressure=1;coords[i].size=1;coords[i].touchMajor=16;coords[i].touchMinor=16;}
        int tick=0;
        for(int halfSpan:new int[]{initial,initial+80,initial+160,initial+240,initial+240}){
            coords[0].x=320-halfSpan;coords[1].x=320+halfSpan;
            int action=tick==0?android.view.MotionEvent.ACTION_POINTER_DOWN|(1<<8):tick==4?android.view.MotionEvent.ACTION_POINTER_UP|(1<<8):android.view.MotionEvent.ACTION_MOVE;
            android.view.MotionEvent event=android.view.MotionEvent.obtain(start,start+(++tick)*20,action,2,properties,coords,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);view.onTouchEvent(event);event.recycle();
        }
        android.view.MotionEvent up=android.view.MotionEvent.obtain(start,start+120,android.view.MotionEvent.ACTION_UP,170,240,0);view.onTouchEvent(up);up.recycle();
    }
    private void rotatedPhoto()throws Exception{
        File file=File.createTempFile("artwork-rotation-",".jpg",getTargetContext().getCacheDir());
        Bitmap original=Bitmap.createBitmap(600,400,Bitmap.Config.ARGB_8888);original.eraseColor(Color.RED);Canvas canvas=new Canvas(original);Paint paint=new Paint();paint.setColor(Color.BLUE);canvas.drawRect(0,0,300,200,paint);
        try{
            try(OutputStream output=new FileOutputStream(file)){original.compress(Bitmap.CompressFormat.JPEG,95,output);}
            android.media.ExifInterface exif=new android.media.ExifInterface(file.getAbsolutePath());exif.setAttribute(android.media.ExifInterface.TAG_ORIENTATION,"6");exif.saveAttributes();
            ArtworkImages.CropSource source=ArtworkImages.preview(getTargetContext().getContentResolver(),Uri.fromFile(file));
            if(source.width!=400||source.height!=600)throw new AssertionError("Rotated photo must use oriented source coordinates");
            Rect area=new Rect(100,100,350,400);String encoded=ArtworkImages.crop(getTargetContext().getContentResolver(),source,area);
            byte[] bytes=android.util.Base64.decode(encoded,android.util.Base64.NO_WRAP);Bitmap cropped=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
            Bitmap full=android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(getTargetContext().getContentResolver(),Uri.fromFile(file)),(decoder,info,input)->decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE));
            try{if(cropped.getWidth()!=250||cropped.getHeight()!=300||cropped.getPixel(50,50)!=full.getPixel(150,150))throw new AssertionError("Rotated photo crop must retain native pixels");}
            finally{cropped.recycle();full.recycle();}
        }finally{original.recycle();if(!file.delete())file.deleteOnExit();}
    }
    private static int countTexts(android.view.View view){
        if(view instanceof android.widget.TextView)return 1;int count=0;
        if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)count+=countTexts(group.getChildAt(i));}
        return count;
    }
    private void syncFeedback()throws Exception{
        String preferences="sync-regression-"+UUID.randomUUID();
        try{
            SyncHistory history=new SyncHistory(getTargetContext(),"test-client",preferences);
            Card sample=new Card("sync-sample","Тест","5901234123457","EAN_13",1,"a",false,false,"0012");
            List<Card> local=Collections.singletonList(sample);
            if(history.lastSuccess()!=0||history.pending(local)!=1)throw new AssertionError("Unsynced card must be pending");
            history.record(local);
            if(history.lastSuccess()==0||history.pending(local)!=0)throw new AssertionError("Successful snapshot must clear pending state");
            CardAppearance.Builder variant=new CardAppearance.Builder();variant.gridImage=new CardAppearance.ImageVariant("",0,0,10,"grid");
            Card imageChange=new Card(sample.id,sample.name,sample.code,sample.format,sample.updated,sample.revision,false,false,sample.pin,sample.position,sample.orderUpdated,sample.orderRevision,sample.color,variant.build());
            if(history.pending(Collections.singletonList(imageChange))!=1||!SyncHistory.result(local,Collections.singletonList(imageChange)).contains("обновлено: 1"))throw new AssertionError("Merged image revision must appear in sync pending state and result");
            Card changed=sample.change("Тест","5901234123457","EAN_13",false,false,"0012","#315B49");
            if(history.pending(Collections.singletonList(changed))!=1)throw new AssertionError("Color edits must become pending");
            if(history.pending(Card.reorder(local,Collections.singletonList(sample.id)))!=1)throw new AssertionError("Reordering must become pending");
            if(history.pending(Collections.singletonList(sample.change(sample.name,sample.code,sample.format,false,true)))!=1)throw new AssertionError("Deletion must become pending");
            String hashes=getTargetContext().getSharedPreferences(preferences,0).getString("hashes","");
            if(!new org.json.JSONObject(hashes).getString(sample.id).matches("[0-9a-f]{64}"))throw new AssertionError("History must store only hashes");
            Card second=new Card("sync-second","Вторая","123","CODE_128",1,"b",false,false);
            String summary=SyncHistory.result(local,Arrays.asList(changed,second));
            if(!summary.contains("новых: 1")||!summary.contains("обновлено: 1"))throw new AssertionError("Sync result must describe received changes");
            history.clear();if(history.lastSuccess()!=0)throw new AssertionError("Account disconnect must clear history");
        }finally{getTargetContext().deleteSharedPreferences(preferences);}
        Activity activity=startActivitySync(new android.content.Intent(getTargetContext(),MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        final ArtworkEditor[] shown=new ArtworkEditor[1];final CardAppearance[] applied=new CardAppearance[1];
        runOnMainSync(()->{
            SyncDialog panel=new SyncDialog(activity,new SyncDialog.Actions(){public void primary(){}public void disconnect(){}public void closed(){}});
            try{
                panel.dialog.show();panel.update(true,true,2,1,0,"Получаем карты","","");
                if(panel.dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled())throw new AssertionError("Duplicate sync must be disabled during exchange");
                panel.update(true,false,2,0,System.currentTimeMillis(),"","Обмен завершён","");
                if(!panel.dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled())throw new AssertionError("Sync must become available after completion");
                panel.update(true,false,2,1,0,"","","Нет соединения");
                if(!"Повторить".contentEquals(panel.dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText()))throw new AssertionError("Failure must offer retry");
                panel.update(false,false,2,1,0,"","","");
                if(panel.dialog.getButton(AlertDialog.BUTTON_NEUTRAL).getVisibility()!=android.view.View.GONE)throw new AssertionError("Disconnected state must hide logout");
            }finally{panel.dialog.dismiss();}
            ArtworkEditor editor=new ArtworkEditor(activity,"Тестовая карта","5901234123457","EAN_13",false,"",CardAppearance.DEFAULT,2,Color.WHITE,Color.BLACK,new ArtworkEditor.Actions(){
                public void pickImage(ArtworkEditor target){}
                public void chooseColor(String title,String initial,java.util.function.Consumer<String> result){}
                public void applied(String color,CardAppearance appearance){applied[0]=appearance;}
            });
            shown[0]=editor;editor.show();editor.imageLoaded(artworkFixture);
        });
        waitForIdleSync();
        saveUiScreenshot("artwork-editor-before.png");
        runOnMainSync(()->{
            ArtworkEditor editor=shown[0];
            android.widget.CheckBox hide=editor.dialog.getWindow().getDecorView().findViewWithTag("hide_card_text");
            android.widget.ScrollView controls=editor.dialog.getWindow().getDecorView().findViewWithTag("artwork_controls");
            Rect visible=new Rect();
            if(hide==null||!hide.getGlobalVisibleRect(visible)||visible.height()<hide.getHeight())throw new AssertionError("Hide-text switch must be immediately visible without scrolling");
            if(controls==null||controls.getHeight()<100*activity.getResources().getDisplayMetrics().density)throw new AssertionError("Artwork controls must have usable scrolling space");
            hide.performClick();android.view.View preview=editor.dialog.getWindow().getDecorView().findViewWithTag("preview");
            if(preview==null||countTexts(preview)!=0)throw new AssertionError("Hide-all must immediately remove overlaid text from the preview");
        });
        waitForIdleSync();
        saveUiScreenshot("artwork-editor-hidden.png");
        runOnMainSync(()->shown[0].dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        waitForIdleSync();
        if(applied[0]==null||applied[0].forMode(2).showName||applied[0].forMode(2).showNumber||applied[0].forMode(2).showFormat)throw new AssertionError("Applying hidden-text artwork must preserve active layout visibility flags");
        for(int mode=0;mode<2;mode++)if(!applied[0].forMode(mode).showName||!applied[0].forMode(mode).showNumber||!applied[0].forMode(mode).showFormat)throw new AssertionError("Hiding grid text must not hide text in other layouts");
        if(applied[0].gridImage==null||!applied[0].forMode(2).image.equals(artworkFixture)||!applied[0].forMode(0).image.isEmpty()||!applied[0].forMode(1).image.isEmpty())throw new AssertionError("Editor must change only the active layout image");
        Card sample=new Card("variant-test","Test","123","CODE_128",1,"a",false,false,"",0,0,"","",applied[0]);
        Card restored=CardStore.decode(CardStore.encode(Collections.singletonList(sample))).get(0);
        if(!restored.appearance.forMode(2).image.equals(artworkFixture)||restored.appearance.gridImage.updated!=applied[0].gridImage.updated||restored.appearance.regularImage!=null)throw new AssertionError("Separate image crops must survive cloud JSON");
        if(restored.appearance.forMode(2).showName||!restored.appearance.forMode(0).showName)throw new AssertionError("Per-layout visibility must round-trip through JSON");
        runOnMainSync(()->{
            ArtworkEditor regular=new ArtworkEditor(activity,"Тест","123","CODE_128",false,"#123456",applied[0],0,Color.WHITE,Color.BLACK,new ArtworkEditor.Actions(){
                public void pickImage(ArtworkEditor target){}
                public void chooseColor(String title,String initial,java.util.function.Consumer<String> result){result.accept("#ABCDEF");}
                public void applied(String color,CardAppearance appearance){
                    if(!color.equals("#123456"))throw new AssertionError("Editing layout color must preserve legacy color");
                    applied[0]=appearance;
                }
            });regular.show();
            android.widget.CheckBox hide=regular.dialog.getWindow().getDecorView().findViewWithTag("hide_card_text");
            if(hide.isChecked())throw new AssertionError("Regular editor must load its own visible-text state");
            regular.dialog.getWindow().getDecorView().findViewWithTag("background_color").performClick();
            regular.dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        });
        waitForIdleSync();
        runOnMainSync(()->{
            if(!applied[0].colorForMode(0,"#123456").equals("#ABCDEF")||!applied[0].colorForMode(1,"#123456").equals("#123456")||!applied[0].colorForMode(2,"#123456").isEmpty())throw new AssertionError("Layout colors must be independent: "+applied[0].colorForMode(0,"#123456")+","+applied[0].colorForMode(1,"#123456")+","+applied[0].colorForMode(2,"#123456"));
            ArtworkEditor grid=new ArtworkEditor(activity,"Тест","123","CODE_128",false,"#123456",applied[0],2,Color.WHITE,Color.BLACK,new ArtworkEditor.Actions(){
                public void pickImage(ArtworkEditor target){}
                public void chooseColor(String title,String initial,java.util.function.Consumer<String> result){}
                public void applied(String color,CardAppearance appearance){applied[0]=appearance;}
            });grid.show();
            android.widget.CheckBox gridHide=grid.dialog.getWindow().getDecorView().findViewWithTag("hide_card_text");
            if(!gridHide.isChecked())throw new AssertionError("Reopening grid editor must restore its own hidden text");
            grid.dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        });
        waitForIdleSync();
        if(!applied[0].forMode(0).showName||applied[0].forMode(2).showName)throw new AssertionError("Saving reopened grid editor must preserve regular style");
        Card finalSample=new Card(sample.id,sample.name,sample.code,sample.format,1,"a",false,false,"",0,0,"","#123456",applied[0]);
        Card finalRestored=CardStore.decode(CardStore.encode(Collections.singletonList(finalSample))).get(0);
        if(!finalRestored.appearance.colorForMode(0,finalRestored.color).equals("#ABCDEF")||finalRestored.appearance.forMode(2).showName)throw new AssertionError("All layout settings must survive serialization together");
        CardAppearance.Builder legacyStyle=new CardAppearance.Builder();legacyStyle.image=artworkFixture;legacyStyle.role=1;
        org.json.JSONObject legacy=CardStore.encodeAppearance(legacyStyle.build());legacy.remove("regularImage");legacy.remove("compactImage");legacy.remove("gridImage");
        CardAppearance migrated=CardStore.decodeAppearance(legacy);
        for(int mode=0;mode<3;mode++)if(!migrated.forMode(mode).image.equals(artworkFixture))throw new AssertionError("Old images must remain visible in each layout");
    }
    private void saveUiScreenshot(String filename)throws Exception{
        android.os.SystemClock.sleep(150);
        Bitmap screenshot=getUiAutomation().takeScreenshot();if(screenshot==null)throw new AssertionError("Cannot capture editor layout");
        try(OutputStream output=new FileOutputStream(new File(getTargetContext().getCacheDir(),filename))){screenshot.compress(Bitmap.CompressFormat.PNG,100,output);}
        finally{screenshot.recycle();}
    }
    private void appearanceAndStorage()throws Exception{
        Card sample=new Card("sample","Тест","5901234123457","EAN_13",1,"a",false,false,"0012",2,3,"order","#315B49");
        String json=CardStore.encode(Collections.singletonList(sample));
        Card decoded=CardStore.decode(json).get(0);
        if(!decoded.color.equals(sample.color)||!decoded.pin.equals(sample.pin)||decoded.position!=2||decoded.orderUpdated!=3)
            throw new AssertionError("JSON must preserve appearance, PIN and ordering");
        org.json.JSONObject legacy=new org.json.JSONObject(json).put("version",2);
        Card old=CardStore.decode(legacy.toString()).get(0);
        if(!old.color.isEmpty()||old.position!=Long.MAX_VALUE||!old.pin.equals("0012"))throw new AssertionError("Version 2 migration");
        legacy.put("version",1);
        if(!CardStore.decode(legacy.toString()).get(0).pin.isEmpty())throw new AssertionError("Version 1 migration");
        runOnMainSync(()->{
            for(int columns:new int[]{1,2})for(int count:new int[]{1,3}){
                CardGridLayout grid=new CardGridLayout(getTargetContext());grid.setColumnCount(columns);
                for(int i=0;i<count;i++){
                    android.view.View child=new android.view.View(getTargetContext());child.setTag("card-"+i);
                    android.widget.GridLayout.LayoutParams params=new android.widget.GridLayout.LayoutParams();params.width=0;params.height=100;params.setMargins(4,4,4,4);grid.addView(child,params);
                }
                measureGrid(grid);
                for(int i=0;i<count;i++)if(grid.getChildAt(i).getWidth()!=1000/columns-8)throw new AssertionError("Grid columns must stay equal even with an odd count");
                if(count>1){
                    android.view.View last=grid.getChildAt(count-1);grid.removeView(last);grid.addView(last,0);measureGrid(grid);
                    if(grid.getChildAt(0)!=last||last.getTop()!=4||last.getLeft()!=4)throw new AssertionError("Reordered card must occupy first grid cell");
                }
            }
            android.widget.FrameLayout host=new android.widget.FrameLayout(getTargetContext());
            ColorPaletteView palette=new ColorPaletteView(getTargetContext(),Color.RED);host.addView(palette,new android.widget.FrameLayout.LayoutParams(360,360));
            int exact=android.view.View.MeasureSpec.makeMeasureSpec(360,android.view.View.MeasureSpec.EXACTLY);host.measure(exact,exact);host.layout(0,0,360,360);
            float radius=180-12*getTargetContext().getResources().getDisplayMetrics().density;
            palette.setBrightness(100);touch(palette,180+radius,180);
            if(palette.getColor()!=Color.RED)throw new AssertionError("Palette touch must select hue");
            touch(palette,180,180);if(palette.getColor()!=Color.WHITE)throw new AssertionError("Palette center must select white");
            palette.setBrightness(0);if(palette.getColor()!=Color.BLACK)throw new AssertionError("Brightness slider must reach black");
        });
    }
    private static void measureGrid(CardGridLayout grid){
        grid.measure(android.view.View.MeasureSpec.makeMeasureSpec(1000,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(0,android.view.View.MeasureSpec.UNSPECIFIED));
        grid.layout(0,0,1000,grid.getMeasuredHeight());
    }
    private static void touch(ColorPaletteView view,float x,float y){
        long now=android.os.SystemClock.uptimeMillis();
        for(int action:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}){
            android.view.MotionEvent event=android.view.MotionEvent.obtain(now,now,action,x,y,0);view.onTouchEvent(event);event.recycle();
        }
    }
    private void readPng(String type,String text,boolean transparent,boolean inverted,int size)throws Exception{
        BitMatrix matrix=BarcodeCodec.encode(text,type,size,size);
        Bitmap bitmap=Bitmap.createBitmap(matrix.getWidth(),matrix.getHeight(),Bitmap.Config.ARGB_8888);
        int[] pixels=new int[matrix.getWidth()*matrix.getHeight()];
        for(int y=0;y<matrix.getHeight();y++)for(int x=0;x<matrix.getWidth();x++){
            boolean dark=matrix.get(x,y)^inverted;
            pixels[y*matrix.getWidth()+x]=dark?Color.BLACK:(transparent?Color.TRANSPARENT:Color.WHITE);
        }
        bitmap.setPixels(pixels,0,matrix.getWidth(),0,0,matrix.getWidth(),matrix.getHeight());
        List<Result> results=readFile(bitmap);
        if(results.stream().noneMatch(r->type.equals(r.getBarcodeFormat().name())&&text.equals(r.getText())))
            throw new AssertionError("File import failed: "+type+" / "+text);
    }
    private void blankPng()throws Exception{
        Bitmap bitmap=Bitmap.createBitmap(300,200,Bitmap.Config.ARGB_8888);bitmap.eraseColor(Color.WHITE);
        if(!readFile(bitmap).isEmpty())throw new AssertionError("Blank image returned a code");
    }
    private void display(String code,int width)throws Exception{
        final Bitmap[] captured=new Bitmap[1];
        runOnMainSync(()->{
            BarcodeDisplayView view=new BarcodeDisplayView(getTargetContext(),code,"EAN_13");
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(510,android.view.View.MeasureSpec.EXACTLY));
            view.layout(0,0,width,510);
            Bitmap bitmap=Bitmap.createBitmap(width,510,Bitmap.Config.ARGB_8888);
            bitmap.setDensity(getTargetContext().getResources().getDisplayMetrics().densityDpi);
            view.draw(new Canvas(bitmap));captured[0]=bitmap;
        });
        Bitmap bitmap=captured[0];
        try{
            int[] pixels=new int[width*510];bitmap.getPixels(pixels,0,width,0,0,width,510);
            for(int pixel:pixels)if(pixel!=Color.BLACK&&pixel!=Color.WHITE)
                throw new AssertionError("Display contains blurred/gray pixels");
            List<Result> results=BarcodeCodec.decode(pixels,width,510);
            if(results.stream().noneMatch(r->code.equals(r.getText())||
                    (r.getBarcodeFormat()==com.google.zxing.BarcodeFormat.UPC_A&&code.equals("0"+r.getText()))))
                throw new AssertionError("Displayed EAN payload changed");
            int row=255*width,first=0,last=width-1;
            while(first<width&&pixels[row+first]==Color.WHITE)first++;
            while(last>=0&&pixels[row+last]==Color.WHITE)last--;
            int module=0;while(first+module<width&&pixels[row+first+module]==Color.BLACK)module++;
            if(module==0||first<11*module||width-1-last<7*module)
                throw new AssertionError("EAN quiet zone too small at width "+width);
        }finally{bitmap.recycle();}
    }
    private List<Result> readFile(Bitmap bitmap)throws Exception{
        File file=File.createTempFile("barcode-regression-",".png",getTargetContext().getCacheDir());
        try{
            try(OutputStream output=new FileOutputStream(file)){bitmap.compress(Bitmap.CompressFormat.PNG,100,output);}
            finally{bitmap.recycle();}
            return CardImageReader.read(getTargetContext().getContentResolver(),Uri.fromFile(file));
        }finally{if(!file.delete())file.deleteOnExit();}
    }
}
