package ru.boxpvp.items;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Отдельная перезарядка для каждого предмета. Переживает перезаход игрока. */
public final class Cooldowns {
    private final BoxItemsPlugin plugin;
    private final Map<UUID, EnumMap<CustomItem, Long>> ends = new HashMap<>();

    public Cooldowns(BoxItemsPlugin plugin) {
        this.plugin = plugin;
    }

    public long remainingMillis(Player player, CustomItem item) {
        Map<CustomItem, Long> map = ends.get(player.getUniqueId());
        if (map == null) return 0;
        return Math.max(0, map.getOrDefault(item, 0L) - System.currentTimeMillis());
    }

    public boolean check(Player player, CustomItem item) {
        long left = remainingMillis(player, item);
        if (left <= 0) return true;
        player.sendActionBar(Component.text().append(icon(item)).append(Component.text(
                " ⌛ Подожди ещё " + seconds(left) + " сек.", NamedTextColor.RED)).build());
        return false;
    }

    public void start(Player player, CustomItem item) {
        int seconds = plugin.getConfig().getInt(item.path("cooldown"));
        ends.computeIfAbsent(player.getUniqueId(), k -> new EnumMap<>(CustomItem.class))
                .put(item, System.currentTimeMillis() + seconds * 1000L);
        show(player, item, seconds * 20);
    }

    /** Ванильная "шторка" перезарядки на иконке предмета. */
    private void show(Player player, CustomItem item, int ticks) {
        player.setCooldown(plugin.items().create(item, 1), ticks);
    }

    public void resend(Player player) {
        for (CustomItem item : CustomItem.values()) {
            long left = remainingMillis(player, item);
            if (left > 0) show(player, item, (int) (left / 50));
        }
    }

    public void reset(Player player) {
        ends.remove(player.getUniqueId());
        for (CustomItem item : CustomItem.values()) show(player, item, 0);
    }

    public void actionBar(Player player) {
        CustomItem held = plugin.items().of(player.getInventory().getItemInMainHand());
        if (held == null) held = plugin.items().of(player.getInventory().getItemInOffHand());
        if (held == null) return;

        TextComponent.Builder line = Component.text();
        long left = remainingMillis(player, held);
        line.append(icon(held)).append(Component.text(" " + held.title.substring(2) + " ", TextColor.color(held.color)));
        line.append(left > 0
                ? Component.text("⌛ " + seconds(left) + "с", NamedTextColor.RED)
                : Component.text("✔ готово", NamedTextColor.GREEN));
        for (CustomItem other : CustomItem.values()) {
            long otherLeft = remainingMillis(player, other);
            if (other == held || otherLeft <= 0) continue;
            line.append(Component.text("  ┃  ", NamedTextColor.DARK_GRAY)).append(icon(other))
                    .append(Component.text(" " + seconds(otherLeft) + "с", NamedTextColor.GRAY));
        }
        player.sendActionBar(line.build());
    }

    private static Component icon(CustomItem item) {
        return Component.text(String.valueOf(item.icon), NamedTextColor.WHITE).font(Key.key("boxpvp", "icons"));
    }

    private static long seconds(long millis) {
        return (millis + 999) / 1000;
    }
}
