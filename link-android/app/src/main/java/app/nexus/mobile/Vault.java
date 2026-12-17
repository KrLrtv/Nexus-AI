package app.nexus.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Vault {
    private static final String ALIAS = "nexus.mobile.v1";
    private final SharedPreferences store;

    Vault(Context context) { store = context.getSharedPreferences("private", Context.MODE_PRIVATE); }
    private SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey)ks.getKey(ALIAS, null);
        KeyGenerator g = KeyGenerator.getInstance("AES","AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build());
        return g.generateKey();
    }
    synchronized void save(String name, String text) throws Exception {
        if (text.isEmpty()) { store.edit().remove(name).apply(); return; }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key());
        c.updateAAD(name.getBytes(UTF_8));
        String value = Base64.getEncoder().encodeToString(c.getIV())+"."+Base64.getEncoder().encodeToString(c.doFinal(text.getBytes(UTF_8)));
        store.edit().putString(name,value).apply();
    }
    synchronized String read(String name) throws Exception {
        String raw = store.getString(name,"");
        if (raw.isEmpty()) return "";
        int sep = raw.indexOf('.');
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.getDecoder().decode(raw.substring(0,sep))));
        c.updateAAD(name.getBytes(UTF_8));
        return new String(c.doFinal(Base64.getDecoder().decode(raw.substring(sep+1))),UTF_8);
    }
}
