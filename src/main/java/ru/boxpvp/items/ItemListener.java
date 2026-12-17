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
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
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
        } else if (!useTrap(player, type)) {
            return;
        }
        plugin.cooldowns().start(player, type);
        player.swingHand(event.getHand());
        spend(player, type, event.getHand());
    }

    private boolean useTrap(Player player, CustomItem type) {
        if ("SELF".equalsIgnoreCase(plugin.getConfig().getString(type.path("mode")))) {
            if (!plugin.traps().spawn(type, player, player.getLocation())) {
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
        return true;
    }

    /** Тратит одно применение; после последнего предмет исчезает. */
    private void spend(Player player, CustomItem type, EquipmentSlot hand) {
        if (player.getGameMode() == GameMode.CREATIVE) return;
        ItemStack held = player.getInventory().getItem(hand);
        if (plugin.items().maxUses(type) == 0) {
            if (plugin.getConfig().getBoolean(type.path("consume"), true)
                    && type.kind == CustomItem.Kind.TRAP) held.setAmount(held.getAmount() - 1);
            return;
        }
        int left = plugin.items().usesLeft(held, type) - 1;
        ItemStack next = left > 0 ? plugin.items().create(type, 1, left) : null;
        if (held.getAmount() > 1) { // старая стопка из прошлой версии
            held.setAmount(held.getAmount() - 1);
            if (next != null) give(player, next);
        } else {
            player.getInventory().setItem(hand, next);
        }
        if (next == null) player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
    }

    /** Возвращает применение, если брошенная ловушка не смогла появиться. */
    private void refund(Player player, CustomItem type) {
        if (player.getGameMode() == GameMode.CREATIVE) return;
        int max = plugin.items().maxUses(type);
        if (max == 0) {
            if (plugin.getConfig().getBoolean(type.path("consume"), true)) give(player, plugin.items().create(type, 1));
            return;
        }
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            if (plugin.items().of(stack) != type || stack.getAmount() != 1) continue;
            int left = plugin.items().usesLeft(stack, type);
            if (left >= max) continue;
            player.getInventory().setItem(slot, plugin.items().create(type, 1, left + 1));
            return;
        }
        give(player, plugin.items().create(type, 1, 1));
    }

    private void give(Player player, ItemStack stack) {
        player.getInventory().addItem(stack).values()
                .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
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
        // клетка сама подстраивается под положение цели внутри блока
        var point = origin.getLocation().add(0.5, 0, 0.5);
        if (target != null) {
            point.setX(target.getLocation().getX());
            point.setZ(target.getLocation().getZ());
        }
        if (!plugin.traps().spawn(type, owner, point)) refund(owner, type);
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent event) {
        for (ItemStack stack : event.getInventory().getContents()) {
            if (plugin.items().of(stack) != null) event.setResult(null);
        }
    }

    @EventHandler
    public void onGrindstone(PrepareGrindstoneEvent event) {
        for (ItemStack stack : event.getInventory().getContents()) {
            if (plugin.items().of(stack) != null) event.setResult(null);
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
            plugin.cooldowns().resend(player);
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
