package ru.bonuscard.wallet;

import org.json.*;
import java.util.*;

final class YandexDisk {
    interface Progress{void update(String stage);}
    private static final String API = "https://cloud-api.yandex.net/v1/disk/resources";
    private static final String ROOT = "app:/devices";
    private final String token;
    YandexDisk(String token) { this.token = token; }
    private JSONObject api(String method, String path, String extra) throws Exception {
        String body = Http.request(method, API + path + extra, token, null, null);
        return body.isEmpty() ? new JSONObject() : new JSONObject(body);
    }
    private String parameter(String path) { return "?path=" + Http.encode(path); }
    List<Card> synchronize(List<Card> local, String deviceId) throws Exception {
        return synchronize(local,deviceId,stage->{});
    }
    List<Card> synchronize(List<Card> local,String deviceId,Progress progress)throws Exception{
        progress.update("Подключаемся к Яндекс Диску");
        try { api("PUT", "", parameter(ROOT)); }
        catch (Http.Failure e) { if (e.status != 409) throw e; }
        List<Card> result = local;
        int offset = 0;
        List<String> files=new ArrayList<>();
        progress.update("Проверяем облачные копии");
        while (true) {
            JSONObject embedded = api("GET", "", parameter(ROOT) + "&sort=name&limit=100&offset=" + offset).getJSONObject("_embedded");
            JSONArray items = embedded.getJSONArray("items");
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                if (!"file".equals(item.getString("type")) || !item.getString("name").endsWith(".json")) continue;
                // Build paths in the application namespace instead of trusting a returned disk:/ path.
                String name = item.getString("name");
                if (!name.matches("[a-fA-F0-9-]{36}\\.json")) continue;
                files.add(name);
            }
            offset += items.length();
            if (items.length() == 0 || offset >= embedded.getInt("total")) break;
        }
        for(int i=0;i<files.size();i++){
            progress.update("Получаем карты с устройств · "+(i+1)+" из "+files.size());
            String url=api("GET","/download",parameter(ROOT+"/"+files.get(i))).getString("href");
            result=Card.merge(result,CardStore.decode(Http.request("GET",url,null,null,null)));
        }
        progress.update("Сохраняем карты в облако");
        String upload = api("GET", "/upload", parameter(ROOT + "/" + deviceId + ".json") + "&overwrite=true").getString("href");
        Http.request("PUT", upload, null, CardStore.encode(result), "application/json; charset=utf-8");
        return result;
    }
}
