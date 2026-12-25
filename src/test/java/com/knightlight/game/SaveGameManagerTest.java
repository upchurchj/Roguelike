package com.knightlight.game;

import com.knightlight.game.SaveGameManager.SaveGameData;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Round-trip and fail-closed tests for SaveGameManager.
 *
 * The production MAC key lives in AndroidKeyStore, which is absent on the JVM,
 * so the signed path runs through SaveGameManager.setMacSignerForTests with a
 * fixed HmacSHA256 key. Everything else (container parsing, allowlist, legacy
 * migration, atomic replace) is exercised as-is.
 */
public class SaveGameManagerTest {

    private static final int MAGIC = 0x4B4C5332;
    private static final byte[] KEY =
            "knightlight-test-hmac-key-0123456789".getBytes(StandardCharsets.US_ASCII);

    private File baseDir, saveDir, saveFile;
    private SaveGameManager mgr;

    // ---------------- fixture ----------------

    @Before public void setUp() throws Exception {
        baseDir = Files.createTempDirectory("kl-save-test-").toFile();
        saveDir = new File(baseDir, "saves");
        saveFile = new File(saveDir, "autosave.dat");
        mgr = new SaveGameManager(baseDir.getAbsolutePath());
        SaveGameManager.setMacSignerForTests(SaveGameManagerTest::testMac);
        assertTrue("save dir should exist", saveDir.isDirectory());
    }

    @After public void tearDown() {
        SaveGameManager.setMacSignerForTests(null);
        deleteRecursively(baseDir);
    }

    private static byte[] testMac(byte[] payload) throws IOException {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(KEY, "HmacSHA256"));
            return m.doFinal(payload);
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private static byte[] serialize(Object o) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bos)) { out.writeObject(o); }
        return bos.toByteArray();
    }

    private static byte[] container(byte[] payload, int version, byte[] tag) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bos);
        out.writeInt(MAGIC);
        out.writeInt(version);
        out.write(tag, 0, 32);
        out.writeInt(payload.length);
        out.write(payload);
        out.flush();
        return bos.toByteArray();
    }

    private static byte[] signed(byte[] payload) throws IOException {
        return container(payload, 1, testMac(payload));
    }

    private void writeSave(byte[] bytes) throws IOException {
        Files.write(saveFile.toPath(), bytes);
    }

    private static byte[] readSave(File f) throws IOException {
        return Files.readAllBytes(f.toPath());
    }

    private static SaveGameData sampleData() throws Exception {
        SaveGameData d = new SaveGameData();
        Player p = new Player(0, 0);
        p.setLevel(7);
        p.setMaxHealth(100);
        p.setCurrentHealth(80);
        p.setAttack(23);
        p.addGold(321);
        p.getInventory().addEquipmentWithAutoEquip(
                new Equipment("Test Blade", ItemType.WEAPON, Rarity.COMMON), true);

        d.floorNumber = 12;
        d.playerX = 4;
        d.playerY = 5;
        d.stairsX = 9;
        d.stairsY = 11;
        d.player = p;

        Enemy e = makeEnemy(EnemyType.values()[0]);
        invokeIfPresent(e, "setX", 2);
        invokeIfPresent(e, "setY", 3);
        d.enemies = new ArrayList<>();
        d.enemies.add(e);

        d.dungeonMap = new char[][] { {'#', '.', 'S'}, {'.', '#', '.'} };
        d.explored = new boolean[][] { {true, false, true}, {false, true, false} };
        d.totalEnemiesDefeated = 44;
        d.bossSpawned = true;
        d.titanDefeats = 3;
        return d;
    }

    // ---------------- positive: signed round trip ----------------

    @Test public void roundTripSignedSaveRestoresSnapshot() throws Exception {
        SaveGameData original = sampleData();
        assertTrue("saveGame should succeed with test signer", mgr.saveGame(original));
        assertTrue("autosave.dat should exist", saveFile.isFile());

        byte[] raw = readSave(saveFile);
        assertEquals("first 4 bytes must be MAGIC",
                MAGIC, ((raw[0] & 0xFF) << 24) | ((raw[1] & 0xFF) << 16)
                        | ((raw[2] & 0xFF) << 8) | (raw[3] & 0xFF));

        SaveGameData back = mgr.loadLatestGame();
        assertNotNull("signed save must load", back);

        assertEquals(12, back.floorNumber);
        assertEquals(4, back.playerX);
        assertEquals(5, back.playerY);
        assertEquals(9, back.stairsX);
        assertEquals(11, back.stairsY);
        assertEquals(44, back.totalEnemiesDefeated);
        assertTrue(back.bossSpawned);
        assertEquals(3, back.titanDefeats);
        assertArrayEquals(original.dungeonMap, back.dungeonMap);
        assertArrayEquals(original.explored, back.explored);

        assertNotNull("player must survive serialization", back.player);
        assertEquals(7, back.player.getLevel());
        assertEquals(321, back.player.getGoldCollected());
        assertTrue(back.player.getMaxHealth() >= 1);
        assertNotNull(back.player.getInventory());
        assertTrue("equipped items should contain the sword",
                containsNamed(back.player.getInventory().getEquippedItems(), "Test Blade"));

        assertNotNull(back.enemies);
        assertEquals(1, back.enemies.size());
        Enemy e = back.enemies.get(0);
        assertEquals(original.enemies.get(0).getName(), e.getName());
        assertEquals(original.enemies.get(0).getCurrentHealth(), e.getCurrentHealth());
    }

    @Test public void missingFileReturnsNull() {
        assertNull(mgr.loadLatestGame());
    }

    @Test public void emptyFileReturnsNull() throws Exception {
        writeSave(new byte[0]);
        assertNull(mgr.loadLatestGame());
    }

    // ---------------- negative: integrity failures ----------------

    @Test public void tamperedPayloadIsRejected() throws Exception {
        assertTrue(mgr.saveGame(sampleData()));
        byte[] raw = readSave(saveFile);
        raw[raw.length - 1] ^= 0x01;
        writeSave(raw);
        assertNull("payload bit flip must fail the HMAC check", mgr.loadLatestGame());
    }

    @Test public void tamperedTagIsRejected() throws Exception {
        assertTrue(mgr.saveGame(sampleData()));
        byte[] raw = readSave(saveFile);
        raw[8] ^= 0x01; // first byte of the 32-byte HMAC tag
        writeSave(raw);
        assertNull("tag bit flip must be rejected", mgr.loadLatestGame());
    }

    @Test public void truncatedFileIsRejected() throws Exception {
        assertTrue(mgr.saveGame(sampleData()));
        byte[] raw = readSave(saveFile);
        writeSave(Arrays.copyOf(raw, 20));
        assertNull(mgr.loadLatestGame());
    }

    @Test public void unknownVersionIsRejected() throws Exception {
        byte[] payload = serialize(sampleData());
        writeSave(container(payload, 2, testMac(payload)));
        assertNull("version != 1 must be rejected", mgr.loadLatestGame());
    }

    @Test public void trailingBytesAreRejected() throws Exception {
        byte[] payload = serialize(sampleData());
        byte[] c = signed(payload);
        writeSave(Arrays.copyOf(c, c.length + 1));
        assertNull("payloadLength must equal remaining bytes", mgr.loadLatestGame());
    }

    // ---------------- negative: allowlist ----------------

    @Test public void disallowedClassIsRejected() throws Exception {
        byte[] payload = serialize(new File("/etc/passwd")); // java.io.File
        writeSave(signed(payload));
        assertNull("java.io.File is not on the allowlist", mgr.loadLatestGame());
    }

    @Test public void nonSaveGameDataPayloadIsRejected() throws Exception {
        byte[] payload = serialize(new ArrayList<>()); // allowed package, wrong type
        writeSave(signed(payload));
        assertNull("payload must be SaveGameData", mgr.loadLatestGame());
    }

    // ---------------- legacy migration ----------------

    @Test public void legacySaveIsAcceptedOnceAndUpgraded() throws Exception {
        SaveGameData original = sampleData();
        byte[] raw = serialize(original);
        writeSave(raw);
        File sidecar = new File(saveFile.getPath() + ".sha256");
        Files.write(sidecar.toPath(), (sha256Hex(raw) + "\n").getBytes(StandardCharsets.US_ASCII));

        SaveGameData back = mgr.loadLatestGame();
        assertNotNull("valid legacy save must load", back);
        assertEquals(12, back.floorNumber);

        assertFalse("sidecar must be deleted after successful upgrade", sidecar.exists());
        byte[] upgraded = readSave(saveFile);
        assertEquals("file must now be in signed format",
                MAGIC, ((upgraded[0] & 0xFF) << 24) | ((upgraded[1] & 0xFF) << 16)
                        | ((upgraded[2] & 0xFF) << 8) | (upgraded[3] & 0xFF));

        SaveGameData again = mgr.loadLatestGame();
        assertNotNull("upgraded save must load through the signed path", again);
        assertEquals(12, again.floorNumber);
    }

    @Test public void legacyWithoutSidecarIsRejected() throws Exception {
        writeSave(serialize(sampleData()));
        assertNull("fail closed when sidecar missing", mgr.loadLatestGame());
        assertTrue("file must be left alone", saveFile.exists());
    }

    @Test public void legacyWithWrongChecksumIsRejected() throws Exception {
        byte[] raw = serialize(sampleData());
        writeSave(raw);
        File sidecar = new File(saveFile.getPath() + ".sha256");
        Files.write(sidecar.toPath(),
                (sha256Hex("something else".getBytes(StandardCharsets.US_ASCII)) + "\n")
                        .getBytes(StandardCharsets.US_ASCII));
        assertNull("checksum mismatch must be rejected", mgr.loadLatestGame());
        assertTrue("sidecar must survive a failed verification", sidecar.exists());
    }

    // ---------------- clearAutosave ----------------

    @Test public void clearAutosaveRemovesAllThreeFiles() throws Exception {
        assertTrue(mgr.saveGame(sampleData()));
        File sidecar = new File(saveFile.getPath() + ".sha256");
        File tmp = new File(saveDir, "autosave.dat.tmp");
        Files.write(sidecar.toPath(), "deadbeef".getBytes(StandardCharsets.US_ASCII));
        Files.write(tmp.toPath(), new byte[] { 1, 2, 3 });

        mgr.clearAutosave();

        assertFalse(saveFile.exists());
        assertFalse(sidecar.exists());
        assertFalse(tmp.exists());
        assertNull(mgr.loadLatestGame());
    }

    // ---------------- helpers ----------------

    private static boolean containsNamed(List<Equipment> items, String name) {
        if (items == null) return false;
        for (Equipment it : items) {
            if (it != null && name.equals(it.getName())) return true;
        }
        return false;
    }

    private static String sha256Hex(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static Object invokeIfPresent(Object target, String name, Object... args) {
        try {
            for (Method m : target.getClass().getMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                    m.setAccessible(true);
                    return m.invoke(target, args);
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }

    private static Enemy makeEnemy(EnemyType type) throws Exception {
        for (Constructor<?> c : Enemy.class.getDeclaredConstructors()) {
            Class<?>[] t = c.getParameterTypes();
            Object[] a = new Object[t.length];
            boolean hasType = false, ok = true;
            for (int i = 0; i < t.length; i++) {
                if (t[i] == EnemyType.class) { a[i] = type; hasType = true; }
                else if (t[i] == Dungeon.class) a[i] = null;
                else if (t[i] == int.class) a[i] = 0;
                else if (t[i] == String.class) a[i] = type.name();
                else if (t[i] == boolean.class) a[i] = false;
                else { ok = false; break; }
            }
            if (!ok || !hasType) continue;
            try { c.setAccessible(true); return (Enemy) c.newInstance(a); }
            catch (Throwable ignored) { }
        }
        throw new AssertionError("No EnemyType constructor found for " + type);
    }

    private static void deleteRecursively(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRecursively(k);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
