package ru.you.doubleauth;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

public class DoubleAuth extends JavaPlugin {

    private AuthManager auth;

    // Игроки, которые ещё не ввели код
    private final Set<UUID> pending = new HashSet<>();
    // Игроки, которые успешно вошли
    private final Set<UUID> authenticated = new HashSet<>();
    // Счётчик неверных попыток входа
    private final Map<UUID, Integer> attempts = new HashMap<>();

    // Ждут повторного ввода кода при регистрации: игрок -> первый введённый код
    private final Map<UUID, String> confirming = new HashMap<>();
    // Таймеры кика: игрок -> запущенная задача
    private final Map<UUID, BukkitTask> timers = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        auth = new AuthManager(this);
        getServer().getPluginManager().registerEvents(new AuthListener(this), this);
        getCommand("auth").setExecutor(new AuthCommand(this));
        getLogger().info("DoubleAuth запущен.");
    }

    public AuthManager auth() { return auth; }

    public void setPending(UUID id) { pending.add(id); }

    public boolean isPending(Player p) { return pending.contains(p.getUniqueId()); }

    public boolean isAuthenticated(Player p) { return authenticated.contains(p.getUniqueId()); }

    public void markAuthenticated(UUID id) {
        pending.remove(id);
        authenticated.add(id);
        attempts.remove(id);
        confirming.remove(id);
        cancelTimer(id);
    }

    /** Полный сброс сессии — вызывается при выходе игрока, чтобы код запрашивался при каждом входе. */
    public void clear(UUID id) {
        pending.remove(id);
        authenticated.remove(id);
        attempts.remove(id);
        confirming.remove(id);
        cancelTimer(id);
    }

    /** Останавливает таймер игрока, если он запущен. */
    public void cancelTimer(UUID id) {
        BukkitTask t = timers.remove(id);
        if (t != null) t.cancel();
    }

    /** Таймер: если за заданное время игрок не авторизовался — кикаем. */
    public void startTimer(Player p) {
        cancelTimer(p.getUniqueId());
        int sec = getConfig().getInt("login-timeout", 60);
        BukkitTask task = new BukkitRunnable() {
            @Override
            public void run() {
                Player online = getServer().getPlayer(p.getUniqueId());
                if (online != null && !isAuthenticated(online) && online.isOnline()) {
                    online.kickPlayer(msg("timeout").replace("%sec%", String.valueOf(sec)));
                }
                timers.remove(p.getUniqueId());
            }
        }.runTaskLater(this, sec * 20L);
        timers.put(p.getUniqueId(), task);
    }

    /** Учитывает неверную попытку. Возвращает true, если лимит исчерпан и игрока надо кикнуть. */
    public boolean failAttempt(UUID id) {
        int max = getConfig().getInt("max-attempts", 3);
        int n = attempts.merge(id, 1, Integer::sum);
        if (n >= max) {
            attempts.remove(id);
            return true;
        }
        return false;
    }

    /** Сколько попыток входа осталось у игрока. */
    public int attemptsLeft(UUID id) {
        int max = getConfig().getInt("max-attempts", 3);
        return Math.max(0, max - attempts.getOrDefault(id, 0));
    }

    // ——— подтверждение кода при регистрации ———

    /** Сохраняет первый введённый код и ждёт повторного ввода. */
    public void startConfirm(UUID id, String code) {
        confirming.put(id, code);
        cancelTimer(id); // пока игрок придумывает код — таймер на паузе
    }

    public boolean isConfirming(UUID id) { return confirming.containsKey(id); }

    /** Возвращает true, если повторный код совпал с первым. */
    public boolean confirmCode(UUID id, String code) {
        return code.equals(confirming.get(id));
    }

    /** Показывает тайтл над хотбаром: заголовок + подсказка снизу. */
    public void sendTitle(Player p, String titleKey, String subtitleKey) {
        int in = getConfig().getInt("title.fade-in", 10);
        int stay = getConfig().getInt("title.stay", 60);
        int out = getConfig().getInt("title.fade-out", 10);
        p.sendTitle(msg(titleKey), msg(subtitleKey), in, stay, out);
    }

    /** Достаёт сообщение из конфига и красит цветовые коды вида &a. */
    public String msg(String key) {
        return ChatColor.translateAlternateColorCodes('&',
                getConfig().getString("messages." + key, key));
    }
}
