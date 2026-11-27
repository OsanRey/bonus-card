package ru.bonuscard.wallet;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class CardStore {
    private static final Object LOCK = new Object();
    private final AtomicFile file;
    public CardStore(Context context) { file = new AtomicFile(new File(context.getFilesDir(), "cards.json")); }
    public synchronized List<Card> read() throws Exception {
        try (InputStream in = file.openRead()) { return decode(Http.read(in)); }
        catch (FileNotFoundException e) { return new ArrayList<>(); }
    }
    public synchronized void write(List<Card> cards) throws Exception {
        byte[] bytes = encode(cards).getBytes(StandardCharsets.UTF_8);
        FileOutputStream out = null;
        try { out = file.startWrite(); out.write(bytes); file.finishWrite(out); }
        catch (Exception e) { if (out != null) file.failWrite(out); throw e; }
    }
    public List<Card> mergeAndWrite(List<Card> incoming) throws Exception {
        synchronized (LOCK) {
            List<Card> result = Card.merge(read(), incoming);
            write(result);
            return result;
        }
    }
    public static final class SizeLimitException extends IOException {
        SizeLimitException(){super("Слишком много изображений в копии. Удалите часть картинок и повторите сохранение.");}
    }
    public static String encode(List<Card> cards) throws JSONException,SizeLimitException {
        JSONArray array = new JSONArray();
        for (Card c : cards) array.put(new JSONObject().put("id", c.id).put("name", c.name)
                .put("code", c.code).put("format", c.format).put("updated", c.updated)
                .put("revision", c.revision).put("favorite", c.favorite).put("deleted", c.deleted).put("pin", c.pin)
                .put("position",c.position).put("orderUpdated",c.orderUpdated).put("orderRevision",c.orderRevision).put("color",c.color)
                .put("appearance",encodeAppearance(c.appearance)));
        String json=new JSONObject().put("version",6).put("cards",array).toString();
        if(json.getBytes(StandardCharsets.UTF_8).length>8*1024*1024)throw new SizeLimitException();
        return json;
    }
    public static List<Card> decode(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        int version = root.getInt("version");
        if (version < 1 || version > 6) throw new IOException("Обновите приложение для чтения этой версии копии");
        JSONArray array = root.getJSONArray("cards");
        if (array.length() > 10000) throw new IOException("Слишком много карт в копии");
        List<Card> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject c = array.getJSONObject(i);
            result.add(new Card(c.getString("id"), c.getString("name"), c.getString("code"),
                    c.getString("format"), c.getLong("updated"), c.getString("revision"),
                    c.getBoolean("favorite"), c.getBoolean("deleted"), version == 1 ? "" : c.getString("pin"),
                    version<3?Long.MAX_VALUE:c.getLong("position"),version<3?0:c.getLong("orderUpdated"),
                    version<3?"":c.getString("orderRevision"),version<3?"":c.optString("color",""),
                    version<4?CardAppearance.DEFAULT:decodeAppearance(c.getJSONObject("appearance"))));
        }
        return Card.merge(Collections.emptyList(), result);
    }
    static JSONObject encodeAppearance(CardAppearance a)throws JSONException{
        return new JSONObject().put("regularImage",encodeVariant(a.regularImage)).put("compactImage",encodeVariant(a.compactImage)).put("gridImage",encodeVariant(a.gridImage))
            .put("image",a.image).put("textColor",a.textColor).put("role",a.role).put("fit",a.fit)
            .put("focusX",a.focusX).put("focusY",a.focusY).put("zoom",a.zoom).put("opacity",a.opacity).put("shade",a.shade)
            .put("fontSize",a.fontSize).put("cornerRadius",a.cornerRadius).put("alignment",a.alignment)
            .put("logoRight",a.logoRight).put("showName",a.showName).put("showNumber",a.showNumber).put("showFormat",a.showFormat);
    }
    static CardAppearance decodeAppearance(JSONObject json)throws JSONException{
        CardAppearance.Builder b=new CardAppearance.Builder();
        b.image=json.getString("image");b.textColor=json.getString("textColor");b.role=json.getInt("role");b.fit=json.getInt("fit");
        b.focusX=json.getInt("focusX");b.focusY=json.getInt("focusY");b.zoom=json.getInt("zoom");b.opacity=json.getInt("opacity");b.shade=json.getInt("shade");
        b.fontSize=json.getInt("fontSize");b.cornerRadius=json.getInt("cornerRadius");b.alignment=json.getInt("alignment");
        b.regularImage=decodeVariant(json.optJSONObject("regularImage"));b.compactImage=decodeVariant(json.optJSONObject("compactImage"));b.gridImage=decodeVariant(json.optJSONObject("gridImage"));
        b.logoRight=json.getBoolean("logoRight");b.showName=json.optBoolean("showName",true);b.showNumber=json.getBoolean("showNumber");b.showFormat=json.getBoolean("showFormat");return b.build();
    }
    private static Object encodeVariant(CardAppearance.ImageVariant v)throws JSONException{
        return v==null?JSONObject.NULL:new JSONObject().put("image",v.image).put("role",v.role).put("fit",v.fit).put("updated",v.updated).put("revision",v.revision)
            .put("color",v.color).put("style",v.style==null?JSONObject.NULL:encodeAppearance(v.style));
    }
    private static CardAppearance.ImageVariant decodeVariant(JSONObject v)throws JSONException{
        return v==null?null:new CardAppearance.ImageVariant(v.getString("image"),v.getInt("role"),v.getInt("fit"),v.getLong("updated"),v.getString("revision"),
            v.optJSONObject("style")==null?null:decodeStyle(v.getJSONObject("style")),v.optString("color",""));
    }
    private static CardAppearance decodeStyle(JSONObject json)throws JSONException{
        // A style cannot contain nested image variants.
        if(json.optJSONObject("regularImage")!=null||json.optJSONObject("compactImage")!=null||json.optJSONObject("gridImage")!=null)
            throw new JSONException("Некорректное оформление вида");
        return decodeAppearance(json).styleOnly();
    }
}
