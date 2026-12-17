package ru.boxpvp.items;

import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class Abilities {
    private final BoxItemsPlugin plugin;
    private final Map<UUID, Long> shields = new HashMap<>();
    private final Map<UUID, BukkitTask> feeding = new HashMap<>();

    public Abilities(BoxItemsPlugin plugin) {
        this.plugin = plugin;
    }

    public void clear(Player player) {
        shields.remove(player.getUniqueId());
        BukkitTask task = feeding.remove(player.getUniqueId());
        if (task != null) task.cancel();
    }

    // ── ➶ Амулет рывка ──
    public void dash(Player player) {
        double radius = plugin.getConfig().getDouble("artifacts.dash_amulet.push-radius", 1.5);
        double push = plugin.getConfig().getDouble("artifacts.dash_amulet.push-strength", 0.8);
        Location start = player.getLocation();

        for (Entity entity : player.getNearbyEntities(radius, radius, radius)) {
            if (!(entity instanceof Player other) || other.getLocation().distance(start) > radius) continue;
            if (other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR) continue;
            if (!player.canSee(other) || !player.getWorld().getPVP()) continue;
            if (plugin.safeZones().isBlocked(other.getLocation())) continue;
            Vector away = other.getLocation().toVector().subtract(start.toVector()).setY(0);
            if (away.lengthSquared() < 0.01) away = start.getDirection().setY(0);
            other.setVelocity(away.normalize().multiply(push).setY(0.35));
        }

        // скорость, а не телепорт: физика сервера не даст пройти сквозь стену
        Vector direction = start.getDirection().setY(0);
        if (direction.lengthSquared() < 0.01) {
            double yaw = Math.toRadians(start.getYaw());
            direction = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        }
        direction.normalize().multiply(plugin.getConfig().getDouble("artifacts.dash_amulet.strength", 1.1));
        player.setVelocity(direction.setY(plugin.getConfig().getDouble("artifacts.dash_amulet.lift", 0.2)));
        player.setFallDistance(0);

        player.getWorld().playSound(start, Sound.ENTITY_BREEZE_JUMP, 1f, 1.2f);
        player.getWorld().spawnParticle(Particle.GUST, start.clone().add(0, 0.5, 0), 1);
        new BukkitRunnable() {
            int age;

            @Override
            public void run() {
                if (!player.isOnline() || ++age > 8) {
                    cancel();
                    return;
                }
                player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(0, 0.8, 0), 8, 0.2, 0.4, 0.2, 0,
                        new Particle.DustOptions(Color.fromRGB(64, 231, 216), 1.3f));
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ── ⛨ Осколок бастиона ──
    public void shield(Player player) {
        int ticks = (int) (plugin.getConfig().getDouble("artifacts.bastion_shard.duration", 2) * 20);
        long end = System.currentTimeMillis() + ticks * 50L;
        shields.put(player.getUniqueId(), end);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.8f);

        new BukkitRunnable() {
            int age;

            @Override
            public void run() {
                if (!player.isOnline() || !shields.containsKey(player.getUniqueId()) || age >= ticks) {
                    cancel();
                    return;
                }
                for (int i = 0; i < 3; i++) {
                    double angle = age * 0.3 + i * Math.PI * 2 / 3;
                    Location point = player.getLocation().add(Math.cos(angle) * 0.9, 1.0, Math.sin(angle) * 0.9);
                    player.getWorld().spawnParticle(Particle.DUST, point, 3, 0.05, 0.3, 0.05, 0,
                            new Particle.DustOptions(Color.fromRGB(70, 220, 170), 1.2f));
                }
                age += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    public void handleDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Long end = shields.get(victim.getUniqueId());
        if (end == null || end < System.currentTimeMillis()) return;

        Entity damager = event.getDamager();
        Player attacker = null;
        if (damager instanceof Player p) attacker = p;
        else if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player p) attacker = p;
        if (attacker == null || attacker.equals(victim)) return;

        double reduction = plugin.getConfig().getDouble("artifacts.bastion_shard.reduction", 0.3);
        event.setDamage(event.getDamage() * (1 - reduction));
        victim.getWorld().playSound(victim.getLocation(), Sound.ITEM_SHIELD_BLOCK, 0.8f, 1.4f);

        if (damager instanceof Player) {
            Player source = attacker;
            Vector away = source.getLocation().toVector().subtract(victim.getLocation().toVector()).setY(0);
            if (away.lengthSquared() < 0.01) return;
            double power = plugin.getConfig().getDouble("artifacts.bastion_shard.knockback", 0.5);
            Vector velocity = away.normalize().multiply(power).setY(0.25);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (source.isOnline() && !source.isDead()) source.setVelocity(velocity);
            });
        }
    }

    // ── ♨ Огненный рулет ──
    public void fireRoll(Player player) {
        int speed = plugin.getConfig().getInt("food.fire_roll.speed-seconds", 5) * 20;
        int points = plugin.getConfig().getInt("food.fire_roll.hunger-points", 4);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, speed, 0));
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.6f, 1.4f);
        player.getWorld().spawnParticle(Particle.FLAME, player.getLocation().add(0, 1, 0), 30, 0.3, 0.5, 0.3, 0.04);

        BukkitTask old = feeding.remove(player.getUniqueId());
        if (old != null) old.cancel();
        BukkitTask task = new BukkitRunnable() {
            int given;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || given >= points) {
                    feeding.remove(player.getUniqueId());
                    cancel();
                    return;
                }
                player.setFoodLevel(Math.min(20, player.getFoodLevel() + 1));
                given++;
            }
        }.runTaskTimer(plugin, 20L, 20L);
        feeding.put(player.getUniqueId(), task);
    }

    // ── ✿ Мятная ягода ──
    public void mintBerry(Player player) {
        int points = plugin.getConfig().getInt("food.mint_berry.hunger-points", 2);
        player.setFoodLevel(Math.min(20, player.getFoodLevel() + points));
        for (PotionEffect effect : new ArrayList<>(player.getActivePotionEffects())) {
            if (effect.getType().getCategory() == PotionEffectTypeCategory.HARMFUL) {
                player.removePotionEffect(effect.getType());
            }
        }
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.5f);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4);
    }
}
