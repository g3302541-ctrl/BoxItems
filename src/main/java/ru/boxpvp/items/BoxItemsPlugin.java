package ru.boxpvp.items;

import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class BoxItemsPlugin extends JavaPlugin {
    private Items items;
    private Cooldowns cooldowns;
    private SafeZones safeZones;
    private TrapManager traps;
    private Abilities abilities;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        upgradeConfig();
        items = new Items(this);
        cooldowns = new Cooldowns(this);
        safeZones = new SafeZones(this);
        traps = new TrapManager(this);
        abilities = new Abilities(this);

        getServer().getPluginManager().registerEvents(new ItemListener(this), this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(traps), this);

        PluginCommand command = getCommand("boxitems");
        if (command != null) {
            BoxItemsCommand executor = new BoxItemsCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        // после загрузки всех миров убираем блоки, оставшиеся после краша
        getServer().getScheduler().runTask(this, traps::cleanupAfterCrash);
        getServer().getScheduler().runTaskTimer(this, traps::tick, 2L, 1L);
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (!getConfig().getBoolean("show-actionbar", true)) return;
            for (Player player : getServer().getOnlinePlayers()) cooldowns.actionBar(player);
        }, 20L, 10L);
    }

    /** Старый config.yml на сервере получает новые значения, зоны и остальное сохраняются. */
    private void upgradeConfig() {
        int version = getConfig().getInt("config-version", 1);
        if (version >= 3) return;
        if (version < 2) upgradeToVersion2();
        getConfig().set("food.fire_roll.cooldown", 15);
        getConfig().set("food.mint_berry.cooldown", 15);
        getConfig().set("config-version", 3);
        saveConfig();
    }

    private void upgradeToVersion2() {
        for (String cage : new String[]{"traps.iron_trap.", "traps.ice_trap."}) {
            getConfig().set(cage + "size", null);
            getConfig().set(cage + "consume", null);
            getConfig().set(cage + "inner", 2);
            getConfig().set(cage + "height", 2);
            getConfig().set(cage + "duration", 10);
            getConfig().set(cage + "cooldown", 30);
            getConfig().set(cage + "uses", 2);
        }
        getConfig().set("artifacts.dash_amulet.uses", 5);
        getConfig().set("artifacts.dash_amulet.strength", 1.65);
        getConfig().set("artifacts.bastion_shard.uses", 5);
    }

    @Override
    public void onDisable() {
        if (traps != null) traps.removeAll();
    }

    public Items items() { return items; }
    public Cooldowns cooldowns() { return cooldowns; }
    public SafeZones safeZones() { return safeZones; }
    public TrapManager traps() { return traps; }
    public Abilities abilities() { return abilities; }
}
