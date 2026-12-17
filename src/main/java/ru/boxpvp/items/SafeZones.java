package ru.boxpvp.items;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

/** Квадратные зоны (на всю высоту), где предметы отключены: спавн, магазин и т.п. */
public final class SafeZones {
    private final BoxItemsPlugin plugin;

    public SafeZones(BoxItemsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isBlocked(Location location) {
        String world = location.getWorld().getName();
        if (plugin.getConfig().getStringList("disabled-worlds").contains(world)) return true;
        ConfigurationSection zones = plugin.getConfig().getConfigurationSection("safezones");
        if (zones == null) return false;
        for (String name : zones.getKeys(false)) {
            ConfigurationSection zone = zones.getConfigurationSection(name);
            if (zone == null || !world.equals(zone.getString("world"))) continue;
            int radius = zone.getInt("radius");
            if (Math.abs(location.getBlockX() - zone.getInt("x")) <= radius
                    && Math.abs(location.getBlockZ() - zone.getInt("z")) <= radius) return true;
        }
        return false;
    }

    public void add(String name, Location center, int radius) {
        String base = "safezones." + name + ".";
        plugin.getConfig().set(base + "world", center.getWorld().getName());
        plugin.getConfig().set(base + "x", center.getBlockX());
        plugin.getConfig().set(base + "z", center.getBlockZ());
        plugin.getConfig().set(base + "radius", radius);
        plugin.saveConfig();
    }

    public boolean remove(String name) {
        if (!plugin.getConfig().contains("safezones." + name)) return false;
        plugin.getConfig().set("safezones." + name, null);
        plugin.saveConfig();
        return true;
    }
}
