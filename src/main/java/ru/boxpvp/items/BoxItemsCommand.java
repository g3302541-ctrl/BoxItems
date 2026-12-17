package ru.boxpvp.items;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class BoxItemsCommand implements TabExecutor {
    private final BoxItemsPlugin plugin;

    public BoxItemsCommand(BoxItemsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("boxitems.admin")) {
            say(sender, "✖ Нет прав", NamedTextColor.RED);
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "give" -> give(sender, args);
            case "reload" -> {
                plugin.reloadConfig();
                say(sender, "✔ Конфиг перезагружен", NamedTextColor.GREEN);
            }
            case "resetcd" -> {
                Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                if (target == null) say(sender, "✖ Игрок не найден", NamedTextColor.RED);
                else {
                    plugin.cooldowns().reset(target);
                    say(sender, "✔ Перезарядки сброшены", NamedTextColor.GREEN);
                }
            }
            case "safezone" -> safezone(sender, args);
            default -> {
                say(sender, "✦ BoxItems", NamedTextColor.AQUA);
                say(sender, "▸ /bi give <игрок> <предмет|all> [кол-во]", NamedTextColor.GRAY);
                say(sender, "▸ /bi safezone add <имя> <радиус> ┃ remove <имя>", NamedTextColor.GRAY);
                say(sender, "▸ /bi resetcd <игрок> ┃ /bi reload", NamedTextColor.GRAY);
            }
        }
        return true;
    }

    private void give(CommandSender sender, String[] args) {
        Player target = args.length > 2 ? Bukkit.getPlayerExact(args[1]) : null;
        if (target == null) {
            say(sender, "✖ /bi give <игрок> <предмет|all> [кол-во]", NamedTextColor.RED);
            return;
        }
        int amount = 1;
        if (args.length > 3) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException e) {
                say(sender, "✖ Количество должно быть числом", NamedTextColor.RED);
                return;
            }
        }
        List<CustomItem> items = new ArrayList<>();
        if (args[2].equalsIgnoreCase("all")) items.addAll(List.of(CustomItem.values()));
        else if (CustomItem.byId(args[2]) != null) items.add(CustomItem.byId(args[2]));
        else {
            say(sender, "✖ Нет такого предмета", NamedTextColor.RED);
            return;
        }
        for (CustomItem item : items) {
            int left = amount;
            while (left > 0) {
                int size = Math.min(left, item.maxStack);
                target.getInventory().addItem(plugin.items().create(item, size)).values()
                        .forEach(rest -> target.getWorld().dropItem(target.getLocation(), rest));
                left -= size;
            }
        }
        say(sender, "✔ Выдано игроку " + target.getName(), NamedTextColor.GREEN);
    }

    private void safezone(CommandSender sender, String[] args) {
        if (args.length >= 4 && args[1].equalsIgnoreCase("add") && sender instanceof Player player
                && args[2].matches("[A-Za-z0-9_-]+") && args[3].matches("\\d{1,5}")) {
            plugin.safeZones().add(args[2], player.getLocation(), Integer.parseInt(args[3]));
            say(sender, "🛡 Зона " + args[2] + " добавлена", NamedTextColor.GREEN);
        } else if (args.length >= 3 && args[1].equalsIgnoreCase("remove")) {
            boolean removed = plugin.safeZones().remove(args[2]);
            say(sender, removed ? "✔ Зона удалена" : "✖ Нет такой зоны", removed ? NamedTextColor.GREEN : NamedTextColor.RED);
        } else {
            say(sender, "✖ В игре: /bi safezone add <имя латиницей> <радиус>", NamedTextColor.RED);
        }
    }

    private static void say(CommandSender sender, String text, NamedTextColor color) {
        sender.sendMessage(Component.text(text, color));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (!sender.hasPermission("boxitems.admin")) return options;
        if (args.length == 1) options.addAll(List.of("give", "safezone", "resetcd", "reload"));
        else if (args.length == 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("resetcd"))) {
            Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("safezone")) options.addAll(List.of("add", "remove"));
        else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            options.add("all");
            for (CustomItem item : CustomItem.values()) options.add(item.id());
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(last));
        return options;
    }
}
