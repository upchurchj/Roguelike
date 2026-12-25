// KL-TITAN-FIX
package com.knightlight.game;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.Serializable;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.security.MessageDigest;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;

/**
 * Batch 4: single-slot binary autosave with HMAC-SHA256 integrity.
 *
 * Container layout (big-endian):
 *   int      MAGIC           0x4B4C5332  ("KLS2")
 *   int      FORMAT_VERSION  1
 *   byte[32] hmac            HmacSHA256 over the payload bytes only
 *   int      payloadLength
 *   byte[]   payload         Java-serialized SaveGameData
 *
 * The HMAC key is generated once inside the Android Keystore and is not
 * exportable. Verification fails closed: a missing file, wrong magic, wrong
 * version, length mismatch or tag mismatch all return null.
 *
 * Legacy migration: a pre-HMAC save (raw Java serialization + plain SHA-256
 * sidecar) is accepted ONCE if its sidecar verifies, then immediately
 * rewritten in the signed format and the sidecar deleted. After that the
 * legacy file no longer exists and can never be replayed.
 *
 * Atomic replace: temp file in the same directory, fsync, then ATOMIC_MOVE.
 */
public class SaveGameManager {

    private static final String TAG = "SaveGameManager";
    private static final String SAVE_DIR = "saves";
    private static final String AUTOSAVE_FILE = "autosave.dat";
    private static final String LEGACY_CHECKSUM_EXT = ".sha256";

    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "knightlight_autosave_hmac_v1";
    private static final String MAC_ALGORITHM = "HmacSHA256";
    private static final int MAC_LENGTH = 32;

    private static final int MAGIC = 0x4B4C5332;
    private static final int FORMAT_VERSION = 1;
    private static final int MAX_PAYLOAD_BYTES = 32 * 1024 * 1024;
    private static final int MAX_FILE_BYTES = MAX_PAYLOAD_BYTES + 64;

    private static final String[] ALLOWED_PACKAGE_PREFIXES = {
            "com.knightlight.game.",
            "java.util."
    };
    private static final String[] ALLOWED_JAVA_LANG = {
            "java.lang.String",
            "java.lang.Number",
            "java.lang.Integer",
            "java.lang.Long",
            "java.lang.Short",
            "java.lang.Byte",
            "java.lang.Float",
            "java.lang.Double",
            "java.lang.Boolean",
            "java.lang.Character",
            "java.lang.Enum"
    };

    private final File saveDir;
    private final File saveFile;

    public SaveGameManager(String basePath) {
        if (basePath == null || basePath.isEmpty()) {
            throw new IllegalArgumentException("Base path cannot be null or empty");
        }
        this.saveDir = new File(basePath, SAVE_DIR);
        this.saveFile = new File(saveDir, AUTOSAVE_FILE);
        try {
            if (!saveDir.exists() && !saveDir.mkdirs()) {
                Log.e(TAG, "Failed to create save directory: " + saveDir.getAbsolutePath());
            }
        } catch (SecurityException e) {
            Log.e(TAG, "Security exception creating save dir: " + e.getMessage());
        }
    }

    // ================================================================
    //  KEY + MAC
    // ================================================================

    private static synchronized SecretKey hmacKey()
            throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
        keyStore.load(null);
        if (keyStore.containsAlias(KEY_ALIAS)) {
            Key key = keyStore.getKey(KEY_ALIAS, null);
            if (key instanceof SecretKey) {
                return (SecretKey) key;
            }
            throw new GeneralSecurityException("Key alias exists but is not a SecretKey");
        }
        KeyGenerator generator = KeyGenerator.getInstance(MAC_ALGORITHM, ANDROID_KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                .setKeySize(256)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build());
        return generator.generateKey();
    }

    /** Signs payload bytes; production implementation uses AndroidKeyStore. */
    interface MacSigner {
        byte[] mac(byte[] payload) throws IOException;
    }

    private static volatile MacSigner signer = SaveGameManager::keystoreMac;

    private static byte[] keystoreMac(byte[] payload) throws IOException {
        try {
            Mac mac = Mac.getInstance(MAC_ALGORITHM);
            mac.init(hmacKey());
            return mac.doFinal(payload);
        } catch (GeneralSecurityException e) {
            throw new IOException("HMAC computation failed", e);
        }
    }

    private static byte[] computeMac(byte[] payload) throws IOException {
        MacSigner s = signer;
        if (s == null) throw new IOException("No MAC signer installed");
        return s.mac(payload);
    }

    /** Test hook: install a fixed-key signer; pass null to restore the keystore one. */
    static void setMacSignerForTests(MacSigner s) {
        signer = (s != null) ? s : SaveGameManager::keystoreMac;
    }

    // ================================================================
    //  SAVE
    // ================================================================

    /**
     * Serializes, signs and atomically replaces the autosave.
     * Returns true only if the new container is in place.
     */
    public boolean saveGame(SaveGameData data) {
        if (data == null) {
            Log.e(TAG, "saveGame: data is null");
            return false;
        }
        if (!saveDir.exists() && !saveDir.mkdirs()) {
            Log.e(TAG, "saveGame: cannot create save directory");
            return false;
        }

        File tmpFile = new File(saveDir, AUTOSAVE_FILE + ".tmp");
        try {
            byte[] payload = serialize(data);
            if (payload.length > MAX_PAYLOAD_BYTES) {
                Log.e(TAG, "saveGame: payload too large (" + payload.length + " bytes)");
                return false;
            }
            byte[] tag = computeMac(payload);

            try (FileOutputStream fos = new FileOutputStream(tmpFile);
                 BufferedOutputStream bos = new BufferedOutputStream(fos);
                 DataOutputStream out = new DataOutputStream(bos)) {
                out.writeInt(MAGIC);
                out.writeInt(FORMAT_VERSION);
                out.write(tag, 0, MAC_LENGTH);
                out.writeInt(payload.length);
                out.write(payload);
                out.flush();
                fos.getFD().sync();
            }

            moveIntoPlace(tmpFile, saveFile);

            Log.d(TAG, "Autosaved: floor=" + data.floorNumber
                    + " enemies=" + (data.enemies != null ? data.enemies.size() : 0)
                    + " map=" + (data.dungeonMap != null ? "ok" : "null")
                    + " stairs=(" + data.stairsX + "," + data.stairsY + ")");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Autosave failed: " + e.getMessage(), e);
            //noinspection ResultOfMethodCallIgnored
            tmpFile.delete();
            return false;
        }
    }

    private static byte[] serialize(SaveGameData data) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(64 * 1024);
        try (ObjectOutputStream out = new ObjectOutputStream(bos)) {
            out.writeObject(data);
        }
        return bos.toByteArray();
    }

    private static void moveIntoPlace(File tmp, File target) throws IOException {
        try {
            Files.move(tmp.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return;
        } catch (AtomicMoveNotSupportedException e) {
            Log.w(TAG, "ATOMIC_MOVE unsupported, falling back to plain replace");
        }
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    // ================================================================
    //  LOAD
    // ================================================================

    /**
     * Loads the autosave. Returns null on any problem (absent, truncated,
     * bad HMAC, disallowed class, corrupt stream).
     *
     * If the file is in the legacy unsigned format it is accepted once
     * (sidecar must verify), rewritten in the signed format, and the sidecar
     * removed.
     */
    public SaveGameData loadLatestGame() {
        if (!saveFile.exists()) {
            Log.d(TAG, "No autosave found");
            return null;
        }
        try {
            byte[] fileBytes = readBounded(saveFile, MAX_FILE_BYTES);
            if (fileBytes.length < 8) {
                Log.w(TAG, "Autosave rejected: file too short");
                return null;
            }
            int magic = ((fileBytes[0] & 0xFF) << 24) | ((fileBytes[1] & 0xFF) << 16)
                    | ((fileBytes[2] & 0xFF) << 8) | (fileBytes[3] & 0xFF);
            if (magic != MAGIC) {
                return loadLegacy(fileBytes);
            }
            return loadSigned(fileBytes);
        } catch (Exception e) {
            Log.e(TAG, "Autosave unreadable/corrupt: " + e.getMessage());
            return null;
        }
    }

    private SaveGameData loadSigned(byte[] fileBytes) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(fileBytes));
        int magic = in.readInt();
        int version = in.readInt();
        if (magic != MAGIC || version != FORMAT_VERSION) {
            Log.w(TAG, "Autosave rejected: bad header (magic=0x"
                    + Integer.toHexString(magic) + ", version=" + version + ")");
            return null;
        }
        byte[] expectedTag = new byte[MAC_LENGTH];
        in.readFully(expectedTag);
        int payloadLength = in.readInt();
        if (payloadLength < 0 || payloadLength > MAX_PAYLOAD_BYTES
                || payloadLength != in.available()) {
            Log.w(TAG, "Autosave rejected: length mismatch");
            return null;
        }
        byte[] payload = new byte[payloadLength];
        in.readFully(payload);

        byte[] actualTag = computeMac(payload);
        if (!MessageDigest.isEqual(expectedTag, actualTag)) {
            Log.w(TAG, "Autosave rejected: HMAC mismatch");
            return null;
        }

        SaveGameData data = deserializeAllowlisted(payload);
        if (data != null) {
            Log.d(TAG, "Autosave loaded: floor=" + data.floorNumber
                    + " enemies=" + (data.enemies != null ? data.enemies.size() : 0)
                    + " hasMap=" + (data.dungeonMap != null));
        }
        return data;
    }

    /**
     * Legacy format: raw Java serialization, plain SHA-256 sidecar next to it.
     * Accepted exactly once, then upgraded in place.
     */
    private SaveGameData loadLegacy(byte[] fileBytes) {
        File hashFile = new File(saveFile.getPath() + LEGACY_CHECKSUM_EXT);
        if (!hashFile.exists()) {
            Log.w(TAG, "Legacy save has no checksum sidecar — rejected (fail closed)");
            return null;
        }
        if (!verifyLegacySha256(hashFile, fileBytes)) {
            Log.w(TAG, "Legacy save checksum mismatch — rejected");
            return null;
        }
        SaveGameData data = deserializeAllowlisted(fileBytes);
        if (data == null) {
            return null;
        }

        // Upgrade to the signed format so it can only be accepted once.
        boolean upgraded = saveGame(data);
        if (upgraded) {
            if (hashFile.exists() && !hashFile.delete()) {
                Log.w(TAG, "Legacy sidecar could not be deleted");
            }
            Log.i(TAG, "Legacy save verified and upgraded to signed format");
        } else {
            Log.w(TAG, "Legacy save verified but upgrade write failed; "
                    + "it will be offered again next load");
        }
        return data;
    }

    private static boolean verifyLegacySha256(File hashFile, byte[] data) {
        try (BufferedReader reader = new BufferedReader(new FileReader(hashFile))) {
            String expected = reader.readLine();
            if (expected == null) return false;
            String trimmed = expected.trim();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            String actual = sb.toString();
            return MessageDigest.isEqual(
                    trimmed.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                    actual.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        } catch (Exception e) {
            Log.e(TAG, "Legacy checksum verification failed: " + e.getMessage());
            return false;
        }
    }

    private static SaveGameData deserializeAllowlisted(byte[] payload) {
        try (ObjectInputStream objIn =
                     new AllowlistedInputStream(new ByteArrayInputStream(payload))) {
            Object obj = objIn.readObject();
            if (!(obj instanceof SaveGameData)) {
                Log.w(TAG, "Rejected: payload is not SaveGameData");
                return null;
            }
            return (SaveGameData) obj;
        } catch (Exception e) {
            Log.e(TAG, "Deserialization rejected/failed: " + e.getMessage());
            return null;
        }
    }

    private static byte[] readBounded(File file, int maxBytes) throws IOException {
        long len = file.length();
        if (len <= 0 || len > maxBytes) {
            throw new IOException("Unexpected save size: " + len);
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream((int) len);
        try (InputStream fin = new BufferedInputStream(new FileInputStream(file))) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int n;
            while ((n = fin.read(buffer)) > 0) {
                total += n;
                if (total > maxBytes) {
                    throw new IOException("Save grew past size limit while reading");
                }
                bos.write(buffer, 0, n);
            }
        }
        return bos.toByteArray();
    }

    // ================================================================
    //  CLEAR
    // ================================================================

    public void clearAutosave() {
        if (saveFile.exists() && !saveFile.delete()) {
            Log.w(TAG, "Could not delete autosave");
        }
        File legacyHash = new File(saveDir, AUTOSAVE_FILE + LEGACY_CHECKSUM_EXT);
        if (legacyHash.exists() && !legacyHash.delete()) {
            Log.w(TAG, "Could not delete legacy checksum file");
        }
        File tmp = new File(saveDir, AUTOSAVE_FILE + ".tmp");
        if (tmp.exists() && !tmp.delete()) {
            Log.w(TAG, "Could not delete stale temp save");
        }
    }

    // ================================================================
    //  HARDENED DESERIALIZATION
    // ================================================================

    private static final class AllowlistedInputStream extends ObjectInputStream {

        AllowlistedInputStream(InputStream in) throws IOException {
            super(in);
        }

        @Override
        protected Class<?> resolveClass(ObjectStreamClass desc)
                throws IOException, ClassNotFoundException {
            String name = desc.getName();
            if (!isAllowed(name)) {
                throw new InvalidClassException(name, "Class not allowed in save file");
            }
            return super.resolveClass(desc);
        }

        private static boolean isAllowed(String name) {
            if (name == null || name.isEmpty()) return false;
            char first = name.charAt(0);
            if (first == '[') {
            String component = name.substring(1);
            // FIX: multi-dimensional arrays arrive as "[[C", "[[I", "[[Ljava.lang.String;"
            // - the component of an array-of-arrays is itself an array name.
            if (component.startsWith("[")) {
                return isAllowed(component);
            }
            if (component.length() == 1) {
                    return "ZCIFJDSB".indexOf(component.charAt(0)) >= 0;
                }
                if (component.length() > 2
                        && component.charAt(0) == 'L'
                        && component.endsWith(";")) {
                    return isAllowed(component.substring(1, component.length() - 1));
                }
                return false;
            }
            for (String prefix : ALLOWED_PACKAGE_PREFIXES) {
                if (name.startsWith(prefix)) return true;
            }
            for (String allowed : ALLOWED_JAVA_LANG) {
                if (name.equals(allowed)) return true;
            }
            return false;
        }
    }

    // ================================================================
    //  PAYLOAD
    // ================================================================

    /**
     * Complete mid-floor snapshot. Field set and serialVersionUID are
     * unchanged from the Nov 28 save (svUID 6L) so the class shape is stable.
     */
    public static class SaveGameData implements Serializable {
        private static final long serialVersionUID = 6L;

        public int floorNumber = 1;
        public int playerX = 0;
        public int playerY = 0;
        public int stairsX = -1;
        public int stairsY = -1;
        public Player player;
        public java.util.List<Enemy> enemies;   // living list; removed == defeated
        public char[][] dungeonMap;             // full tile grid incl. 'S' stairs tile
        public int totalEnemiesDefeated = 0;
        public boolean bossSpawned = false;
        public int titanDefeats = 0;
        public boolean[][] explored;   // fog of war (null in old saves)

        public SaveGameData() {}
    }
}
