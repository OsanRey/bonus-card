package ru.bonuscard.wallet;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;

/** Tokens and pending OAuth state are encrypted with an Android Keystore key. */
final class Vault {
    private final SharedPreferences prefs;
    Vault(Context context) { prefs = context.getSharedPreferences("auth", Context.MODE_PRIVATE); }
    /** An OAuth token only grants access to the cloud folder of its issuing client. */
    void bindToClient(String clientId) throws java.io.IOException {
        if (clientId.equals(prefs.getString("oauth_client_id", null))) return;
        if (!prefs.edit().remove("token").remove("verifier").remove("state")
                .putString("oauth_client_id", clientId).commit())
            throw new java.io.IOException("Не удалось обновить настройки входа");
    }
    private javax.crypto.SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        if (!store.containsAlias("bonuscard-auth")) {
            KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder("bonuscard-auth", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            generator.generateKey();
        }
        return (javax.crypto.SecretKey) store.getKey("bonuscard-auth", null);
    }
    String get(String name) throws Exception {
        String saved = prefs.getString(name, null); if (saved == null) return null;
        String[] parts = saved.split(":");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }
    void put(String name, String value) throws Exception {
        if (value == null) { if (!prefs.edit().remove(name).commit()) throw new java.io.IOException("Не удалось сохранить настройки"); return; }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key());
        String saved = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        if (!prefs.edit().putString(name, saved).commit()) throw new java.io.IOException("Не удалось сохранить настройки");
    }
}
