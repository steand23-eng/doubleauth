package ru.you.doubleauth;

import org.bukkit.configuration.file.YamlConfiguration;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AuthManager {

    private final DoubleAuth plugin;
    private final File file;
    // Хранилище: игрок -> {хеш кода, соль}
    private final Map<UUID, String[]> records = new HashMap<>();
    private final SecureRandom random = new SecureRandom();

    public AuthManager(DoubleAuth plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "auth.yml");
        load();
    }

    /** Загружает сохранённые хеши из auth.yml. */
    private void load() {
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String key : yaml.getKeys(false)) {
            UUID id = UUID.fromString(key);
            records.put(id, new String[]{
                    yaml.getString(key + ".hash"),
                    yaml.getString(key + ".salt")
            });
        }
    }

    /** Сохраняет все хеши в auth.yml. */
    public synchronized void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, String[]> e : records.entrySet()) {
            yaml.set(e.getKey() + ".hash", e.getValue()[0]);
            yaml.set(e.getKey() + ".salt", e.getValue()[1]);
        }
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить auth.yml: " + ex.getMessage());
        }
    }

    public boolean isRegistered(UUID id) {
        return records.containsKey(id);
    }

    /** Регистрирует код: создаёт новую соль и сохраняет хеш. */
    public void register(UUID id, String code) {
        String salt = newSalt();
        records.put(id, new String[]{hash(code, salt), salt});
        save();
    }

    /** Проверяет введённый код. Сравнение через MessageDigest — чтобы код нельзя было подобрать по времени ответа. */
    public boolean verify(UUID id, String code) {
        String[] r = records.get(id);
        if (r == null) return false;
        String candidate = hash(code, r[1]);
        return MessageDigest.isEqual(
                candidate.getBytes(StandardCharsets.UTF_8),
                r[0].getBytes(StandardCharsets.UTF_8));
    }

    /** Меняет код после проверки старого. Возвращает true, если старый код подошёл. */
    public boolean changeCode(UUID id, String oldCode, String newCode) {
        if (!verify(id, oldCode)) return false;
        register(id, newCode);
        return true;
    }

    /** Генерирует случайную соль из 16 байт. */
    private String newSalt() {
        byte[] b = new byte[16];
        random.nextBytes(b);
        return hex(b);
    }

    /** PBKDF2-HMAC-SHA256 со 120 000 итераций — открытый текст кода из auth.yml восстановить нельзя. */
    private String hash(String code, String salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(
                    code.toCharArray(), hexToBytes(salt), 120_000, 256);
            byte[] h = SecretKeyFactory
                    .getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return hex(h);
        } catch (Exception e) {
            throw new IllegalStateException("Ошибка хеширования", e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    private static byte[] hexToBytes(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return b;
    }
}
