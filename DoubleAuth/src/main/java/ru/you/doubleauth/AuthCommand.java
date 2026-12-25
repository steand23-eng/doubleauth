package ru.you.doubleauth;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

public class AuthCommand implements CommandExecutor {

    private final DoubleAuth plugin;

    public AuthCommand(DoubleAuth plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Команда только для игроков.");
            return true;
        }
        Player p = (Player) sender;
        UUID id = p.getUniqueId();

        if (args.length == 0) {
            p.sendMessage(plugin.msg("usage"));
            return true;
        }

        switch (args[0].toLowerCase()) {
            // Регистрация кода с двойным подтверждением
            case "set": {
                if (plugin.auth().isRegistered(id)) {
                    p.sendMessage(plugin.msg("already-set"));
                    return true;
                }
                if (plugin.isAuthenticated(p)) {
                    p.sendMessage(plugin.msg("already-auth"));
                    return true;
                }
                if (args.length != 2 || !validCode(p, args[1])) return true;
                String code = args[1];

                // Первый ввод — просим повторить
                if (!plugin.isConfirming(id)) {
                    plugin.startConfirm(id, code);
                    p.sendMessage(plugin.msg("confirm"));
                    return true;
                }

                // Второй ввод — сверяем с первым
                if (plugin.confirmCode(id, code)) {
                    plugin.auth().register(id, code);
                    plugin.markAuthenticated(id);
                    p.sendMessage(plugin.msg("registered"));
                } else {
                    // Не совпало — начинаем регистрацию заново
                    plugin.startConfirm(id, code);
                    p.sendMessage(plugin.msg("not-match"));
                }
                return true;
            }
            // Вход по коду
            case "login": {
                if (!plugin.auth().isRegistered(id)) {
                    p.sendMessage(plugin.msg("register-first"));
                    return true;
                }
                if (plugin.isAuthenticated(p)) {
                    p.sendMessage(plugin.msg("already-auth"));
                    return true;
                }
                String code = args.length == 2 ? args[1] : "";
                if (plugin.auth().verify(id, code)) {
                    plugin.markAuthenticated(id);
                    p.sendMessage(plugin.msg("welcome"));
                } else if (plugin.failAttempt(id)) {
                    p.kickPlayer(plugin.msg("kicked"));
                } else {
                    p.sendMessage(plugin.msg("wrong-code")
                            .replace("%left%", String.valueOf(plugin.attemptsLeft(id))));
                    plugin.sendTitle(p, "title-wrong", "subtitle-wrong"); // красный тайтл над хотбаром
                }
                return true;
            }
            // Смена кода после входа
            case "change": {
                if (!plugin.isAuthenticated(p)) {
                    p.sendMessage(plugin.msg("need-login"));
                    return true;
                }
                if (args.length != 3 || !validCode(p, args[2])) return true;
                if (plugin.auth().changeCode(id, args[1], args[2])) {
                    p.sendMessage(plugin.msg("changed"));
                } else {
                    p.sendMessage(plugin.msg("wrong-code"));
                }
                return true;
            }
            // Перезагрузка конфига — только для админов
            case "reload": {
                if (!p.isOp() && !p.hasPermission("doubleauth.admin")) {
                    p.sendMessage(plugin.msg("no-perm"));
                    return true;
                }
                plugin.reloadConfig();
                p.sendMessage(plugin.msg("reloaded"));
                return true;
            }
            default:
                p.sendMessage(plugin.msg("usage"));
                return true;
        }
    }

    /** Проверяет минимальную длину кода. */
    private boolean validCode(Player p, String code) {
        int min = plugin.getConfig().getInt("min-code-length", 4);
        if (code.length() < min) {
            p.sendMessage(plugin.msg("too-short").replace("%min%", String.valueOf(min)));
            return false;
        }
        return true;
    }
}
