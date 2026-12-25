package ru.you.doubleauth;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;

public class AuthListener implements Listener {

    private final DoubleAuth plugin;

    public AuthListener(DoubleAuth plugin) {
        this.plugin = plugin;
    }

    /** При входе: запрашиваем код или предлагаем придумать новый, запускаем таймер. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.clear(p.getUniqueId());
        if (plugin.auth().isRegistered(p.getUniqueId())) {
            plugin.setPending(p.getUniqueId());
            p.sendMessage(plugin.msg("enter-code"));
            plugin.sendTitle(p, "title-code", "subtitle-code");
            plugin.startTimer(p);
        } else {
            p.sendMessage(plugin.msg("register-first"));
            plugin.sendTitle(p, "title-register", "subtitle-register");
            plugin.startTimer(p); // регистрирующиеся тоже под таймером
        }
    }

    /** Пока игрок не авторизовался — ходить нельзя, поворачивать головой можно. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!plugin.isPending(e.getPlayer())) return;
        if (e.getFrom().getX() != e.getTo().getX()
                || e.getFrom().getY() != e.getTo().getY()
                || e.getFrom().getZ() != e.getTo().getZ()) {
            e.setTo(e.getFrom());
        }
    }

    /** Пока не авторизовался — писать в чат нельзя. */
    @EventHandler(ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        if (plugin.isPending(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    /** Пока не авторизовался — все команды, кроме /auth, запрещены. */
    @EventHandler(ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!plugin.isPending(e.getPlayer())) return;
        String cmd = e.getMessage().toLowerCase().split(" ")[0];
        if (!cmd.equals("/auth")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(plugin.msg("enter-code"));
            plugin.sendTitle(e.getPlayer(), "title-code", "subtitle-code");
        }
    }

    /** Пока не авторизовался — выбрасывать предметы нельзя. */
    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (plugin.isPending(e.getPlayer())) e.setCancelled(true);
    }

    /** Пока не авторизовался — взаимодействовать с блоками и предметами нельзя. */
    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (plugin.isPending(e.getPlayer())) e.setCancelled(true);
    }

    /** Пока не авторизовался — урон по игроку отключён. */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player
                && plugin.isPending((Player) e.getEntity())) {
            e.setCancelled(true);
        }
    }

    /** При выходе полностью сбрасываем сессию — код запросят снова при следующем входе. */
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.clear(e.getPlayer().getUniqueId());
    }
}
