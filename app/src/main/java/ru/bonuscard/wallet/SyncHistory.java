package ru.bonuscard.wallet;

import android.content.*;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Success metadata only: stores hashes, never card numbers or PINs. */
final class SyncHistory {
    private final SharedPreferences prefs;
    SyncHistory(Context context,String clientId){
        this(context,clientId,"sync_history");
    }
    SyncHistory(Context context,String clientId,String preferenceName){
        prefs=context.getSharedPreferences(preferenceName,Context.MODE_PRIVATE);
        if(!clientId.equals(prefs.getString("client",null)))prefs.edit().clear().putString("client",clientId).apply();
    }
    long lastSuccess(){return prefs.getLong("success",0);}
    void clear(){prefs.edit().remove("success").remove("hashes").apply();}
    int pending(List<Card> cards)throws Exception{
        JSONObject previous=new JSONObject(prefs.getString("hashes","{}"));int count=0;
        for(Card card:cards)if(!hash(card).equals(previous.optString(card.id,"")))count++;
        return count;
    }
    void record(List<Card> uploaded)throws Exception{
        JSONObject hashes=new JSONObject();for(Card card:uploaded)hashes.put(card.id,hash(card));
        if(!prefs.edit().putLong("success",System.currentTimeMillis()).putString("hashes",hashes.toString()).commit())
            throw new java.io.IOException("Не удалось сохранить время синхронизации");
    }
    private String hash(Card card)throws Exception{
        String identity=card.id+"\u0000"+card.updated+"\u0000"+card.revision+"\u0000"+card.deleted+"\u0000"+card.position+"\u0000"+card.orderUpdated+"\u0000"+card.orderRevision;
        for(int mode=0;mode<3;mode++){
            CardAppearance.ImageVariant v=card.appearance.variant(mode);
            identity+="|"+mode+":"+(v==null?"legacy":v.updated+":"+v.revision);
        }
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
        StringBuilder result=new StringBuilder();for(byte value:digest)result.append(String.format(Locale.ROOT,"%02x",value&255));return result.toString();
    }
    static int active(List<Card> cards){int count=0;for(Card card:cards)if(!card.deleted)count++;return count;}
    static String result(List<Card> before,List<Card> after){
        Map<String,Card> old=new HashMap<>();for(Card card:before)old.put(card.id,card);
        int added=0,updated=0,deleted=0;
        for(Card card:after){
            Card previous=old.get(card.id);
            if(card.deleted){if(previous!=null&&!previous.deleted)deleted++;}
            else if(previous==null||previous.deleted)added++;
            else if(!card.revision.equals(previous.revision)||!card.orderRevision.equals(previous.orderRevision)||CardAppearance.imagesDiffer(card.appearance,previous.appearance))updated++;
        }
        String detail=added+updated+deleted==0?"Новых изменений с других устройств нет.":
                "Получено новых: "+added+" · обновлено: "+updated+" · удалено: "+deleted+".";
        return "Обмен завершён. Карт в облачной копии: "+active(after)+".\n"+detail;
    }
}
