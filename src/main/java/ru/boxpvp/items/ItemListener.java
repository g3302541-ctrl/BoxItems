package ru.boxpvp.items;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

public final class ItemListener implements Listener {
    private final BoxItemsPlugin plugin;
    private final NamespacedKey projectileKey;

    public ItemListener(BoxItemsPlugin plugin) {
        this.plugin = plugin;
        this.projectileKey = new NamespacedKey(plugin, "trap");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack stack = event.getItem();
        CustomItem type = plugin.items().of(stack);
        if (type == null || event.useItemInHand() == Event.Result.DENY) return;

        Player player = event.getPlayer();
        Block clicked = event.getClickedBlock();
        // сундуки, двери и кнопки работают как обычно (с Shift сработает предмет)
        if (clicked != null && clicked.getType().isInteractable() && !player.isSneaking()) return;
        if (player.getGameMode() == GameMode.SPECTATOR) return;

        boolean blocked = plugin.safeZones().isBlocked(player.getLocation());
        if (type.kind == CustomItem.Kind.FOOD) {
            if (blocked || !plugin.cooldowns().check(player, type)) event.setCancelled(true);
            return; // дальше обычное поедание
        }

        event.setCancelled(true);
        if (blocked) {
            player.sendActionBar(Component.text("✖ Здесь предметы не работают", NamedTextColor.RED));
            return;
        }
        if (!plugin.cooldowns().check(player, type)) return;

        if (type == CustomItem.DASH_AMULET) {
            plugin.abilities().dash(player);
        } else if (type == CustomItem.BASTION_SHARD) {
            plugin.abilities().shield(player);
        } else if (!useTrap(player, type, event.getHand())) {
            return;
        }
        plugin.cooldowns().start(player, type);
    }

    private boolean useTrap(Player player, CustomItem type, EquipmentSlot hand) {
        if ("SELF".equalsIgnoreCase(plugin.getConfig().getString(type.path("mode")))) {
            if (!plugin.traps().spawn(type, player, player.getLocation().getBlock())) {
                player.sendActionBar(Component.text("✖ Тут нет места для ловушки", NamedTextColor.RED));
                return false;
            }
        } else {
            ItemStack visual = plugin.items().create(type, 1);
            player.launchProjectile(Snowball.class, player.getLocation().getDirection().multiply(1.6), ball -> {
                ball.setItem(visual);
                ball.getPersistentDataContainer().set(projectileKey, PersistentDataType.STRING, type.id());
            });
            player.playSound(player.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 1f, 0.6f);
        }
        player.swingHand(hand);
        if (plugin.getConfig().getBoolean(type.path("consume"), true) && player.getGameMode() != GameMode.CREATIVE) {
            ItemStack held = player.getInventory().getItem(hand);
            held.setAmount(held.getAmount() - 1);
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball ball)) return;
        String id = ball.getPersistentDataContainer().get(projectileKey, PersistentDataType.STRING);
        if (id == null) return;
        CustomItem type = CustomItem.byId(id);
        event.setCancelled(true);
        ball.remove();
        if (type == null || !(ball.getShooter() instanceof Player owner) || !owner.isOnline()) return;

        Entity target = event.getHitEntity();
        Block origin;
        if (target != null) {
            origin = target.getLocation().getBlock();
        } else if (event.getHitBlock() != null && event.getHitBlockFace() != null) {
            origin = event.getHitBlock().getRelative(event.getHitBlockFace());
        } else {
            origin = ball.getLocation().getBlock();
        }
        // опускаем клетку к земле, если снаряд попал чуть выше неё
        for (int i = 0; i < 2 && origin.getRelative(0, -1, 0).getType().isAir(); i++) {
            origin = origin.getRelative(0, -1, 0);
        }
        // ставим попавшегося по центру, чтобы стенки не резали его хитбокс
        if (target instanceof Player victim && !plugin.safeZones().isBlocked(victim.getLocation())) {
            var spot = victim.getLocation();
            spot.setX(spot.getBlockX() + 0.5);
            spot.setZ(spot.getBlockZ() + 0.5);
            victim.teleport(spot);
        }

        if (!plugin.traps().spawn(type, owner, origin)
                && plugin.getConfig().getBoolean(type.path("consume"), true) && owner.getGameMode() != GameMode.CREATIVE) {
            owner.getInventory().addItem(plugin.items().create(type, 1)).values()
                    .forEach(left -> owner.getWorld().dropItem(owner.getLocation(), left));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        CustomItem type = plugin.items().of(event.getItem());
        if (type == null || type.kind != CustomItem.Kind.FOOD) return;
        Player player = event.getPlayer();
        if (plugin.safeZones().isBlocked(player.getLocation()) || !plugin.cooldowns().check(player, type)) {
            event.setCancelled(true);
            return;
        }
        plugin.cooldowns().start(player, type);
        // на следующий тик, чтобы ванильное поедание уже завершилось
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead()) return;
            if (type == CustomItem.FIRE_ROLL) plugin.abilities().fireRoll(player);
            else plugin.abilities().mintBerry(player);
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        plugin.abilities().handleDamage(event);
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack stack : event.getInventory().getMatrix()) {
            if (plugin.items().of(stack) != null) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onDispense(BlockDispenseEvent event) {
        if (plugin.items().of(event.getItem()) != null) event.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (event.getPlayer().isOnline()) plugin.cooldowns().resend(event.getPlayer());
        }, 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.abilities().clear(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        plugin.abilities().clear(event.getPlayer());
    }
}
