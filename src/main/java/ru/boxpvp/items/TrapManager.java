package ru.boxpvp.items;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Ставит блоки ловушек только в воздух и убирает только свои блоки.
 * Чужие постройки не ломаются и не заменяются никогда.
 */
public final class TrapManager {

    private static final class Trap {
        CustomItem type;
        UUID owner;
        World world;
        Location center;
        int ticksLeft;
        final Map<Block, BlockData> placed = new HashMap<>();
        final Map<Block, BlockData> pending = new HashMap<>(); // ячейки, где сейчас стоит игрок
        BoundingBox inside;
        final Set<UUID> slowed = new HashSet<>();
    }

    private final BoxItemsPlugin plugin;
    private final List<Trap> traps = new ArrayList<>();
    private final Set<Block> blocks = new HashSet<>();
    private final File store;
    private int tick;

    public TrapManager(BoxItemsPlugin plugin) {
        this.plugin = plugin;
        this.store = new File(plugin.getDataFolder(), "active-blocks.yml");
    }

    public boolean isTrapBlock(Block block) {
        return blocks.contains(block);
    }

    /** @return false, если не удалось поставить ни одного блока */
    public boolean spawn(CustomItem type, Player owner, Location point) {
        if (plugin.safeZones().isBlocked(point)) return false;
        Block origin = point.getBlock();

        Trap trap = new Trap();
        trap.type = type;
        trap.owner = owner.getUniqueId();
        trap.world = origin.getWorld();
        trap.center = origin.getLocation().add(0.5, 0, 0.5);
        trap.ticksLeft = plugin.getConfig().getInt(type.path("duration")) * 20;

        Map<Block, Material> plan = type == CustomItem.SHADOW_SPHERE ? sphere(trap, origin) : cage(trap, point);
        plan.keySet().removeIf(block -> !canPlace(block));
        if (plan.isEmpty()) return false;

        // соединяем прутья и стёкла между собой и с соседними стенами
        for (Map.Entry<Block, Material> entry : plan.entrySet()) {
            BlockData data = entry.getValue().createBlockData();
            if (data instanceof MultipleFacing facing) {
                for (BlockFace face : facing.getAllowedFaces()) {
                    Block neighbour = entry.getKey().getRelative(face);
                    facing.setFace(face, plan.containsKey(neighbour) || neighbour.getType().isOccluding());
                }
            }
            trap.pending.put(entry.getKey(), data);
        }

        traps.add(trap);
        placePending(trap);
        save();
        effects(trap, true);
        return true;
    }

    private Map<Block, Material> cage(Trap trap, Location point) {
        int inner = Math.max(1, Math.min(7, plugin.getConfig().getInt(trap.type.path("inner"), 2)));
        int height = Math.max(2, Math.min(6, plugin.getConfig().getInt(trap.type.path("height"), 2)));
        Material material = material(trap.type.path("block"), Material.IRON_BARS);

        // первая свободная клетка внутри, чтобы цель оказалась как можно ближе к центру
        int x0 = (int) Math.floor(point.getX() - (inner - 1) / 2.0);
        int z0 = (int) Math.floor(point.getZ() - (inner - 1) / 2.0);
        int y0 = point.getBlockY();

        Map<Block, Material> plan = new HashMap<>();
        for (int x = -1; x <= inner; x++) {
            for (int z = -1; z <= inner; z++) {
                boolean wall = x == -1 || z == -1 || x == inner || z == inner;
                for (int y = 0; y <= height; y++) {
                    if (wall || y == height) plan.put(trap.world.getBlockAt(x0 + x, y0 + y, z0 + z), material);
                }
                // пол нужен только если клетка повисла в воздухе
                plan.put(trap.world.getBlockAt(x0 + x, y0 - 1, z0 + z), material);
            }
        }
        trap.center = new Location(trap.world, x0 + inner / 2.0, y0, z0 + inner / 2.0);
        trap.inside = new BoundingBox(x0, y0 - 0.5, z0, x0 + inner, y0 + height, z0 + inner);
        return plan;
    }

    private Map<Block, Material> sphere(Trap trap, Block origin) {
        int radius = Math.max(2, Math.min(8, plugin.getConfig().getInt(trap.type.path("radius"), 4)));
        Material main = material(trap.type.path("block"), Material.BLACK_STAINED_GLASS);
        Material accent = material(trap.type.path("accent-block"), Material.AIR);
        double limit = (radius + 0.5) * (radius + 0.5);
        Map<Block, Material> plan = new HashMap<>();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    int distance = x * x + y * y + z * z;
                    if (distance > limit) continue;
                    // оболочка: хотя бы один сосед по грани уже снаружи
                    int far = distance + 2 * Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) + 1;
                    if (far <= limit) continue;
                    boolean isAccent = !accent.isAir() && ThreadLocalRandom.current().nextInt(12) == 0;
                    plan.put(origin.getRelative(x, y + 1, z), isAccent ? accent : main);
                }
            }
        }
        return plan;
    }

    private Material material(String path, Material fallback) {
        Material material = Material.matchMaterial(plugin.getConfig().getString(path, ""));
        return material != null && material.isBlock() ? material : fallback;
    }

    private boolean canPlace(Block block) {
        World world = block.getWorld();
        if (block.getY() < world.getMinHeight() || block.getY() >= world.getMaxHeight()) return false;
        if (!block.getType().isAir()) return false;
        if (!world.getWorldBorder().isInside(block.getLocation().add(0.5, 0, 0.5))) return false;
        if (plugin.safeZones().isBlocked(block.getLocation())) return false;
        return world.getNearbyEntities(BoundingBox.of(block), e -> e instanceof Hanging).isEmpty();
    }

    private void placePending(Trap trap) {
        Iterator<Map.Entry<Block, BlockData>> iterator = trap.pending.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Block, BlockData> entry = iterator.next();
            Block block = entry.getKey();
            if (!block.getType().isAir()) continue;
            // не замуровываем игроков в блок
            BoundingBox cell = BoundingBox.of(block);
            boolean occupied = !trap.world.getNearbyEntities(cell,
                    e -> e instanceof Player p && p.getGameMode() != org.bukkit.GameMode.SPECTATOR
                            && p.getBoundingBox().overlaps(cell)).isEmpty();
            if (occupied) continue;
            block.setBlockData(entry.getValue(), false);
            trap.placed.put(block, entry.getValue());
            blocks.add(block);
            iterator.remove();
        }
    }

    /** Вызывается каждый тик. */
    public void tick() {
        tick++;
        boolean changed = false;
        Iterator<Trap> iterator = traps.iterator();
        while (iterator.hasNext()) {
            Trap trap = iterator.next();
            if (--trap.ticksLeft <= 0) {
                remove(trap);
                iterator.remove();
                changed = true;
                continue;
            }
            if (tick % 4 != 0) continue;
            if (!trap.pending.isEmpty()) {
                int before = trap.pending.size();
                placePending(trap);
                changed |= before != trap.pending.size();
            }
            if (trap.type == CustomItem.ICE_TRAP) slow(trap);
            ambient(trap);
        }
        if (changed) save();
    }

    private void slow(Trap trap) {
        int after = plugin.getConfig().getInt(trap.type.path("slowness-after"), 2) * 20;
        for (Player player : trap.world.getPlayers()) {
            if (player.getUniqueId().equals(trap.owner) || !trap.inside.contains(player.getLocation().toVector())) continue;
            applySlow(player, trap, after);
            trap.slowed.add(player.getUniqueId());
        }
    }

    private void applySlow(LivingEntity target, Trap trap, int ticks) {
        int level = Math.max(1, plugin.getConfig().getInt(trap.type.path("slowness-level"), 2));
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks + 5, level - 1));
    }

    private void remove(Trap trap) {
        if (trap.type == CustomItem.ICE_TRAP) {
            int after = plugin.getConfig().getInt(trap.type.path("slowness-after"), 2) * 20;
            for (UUID id : trap.slowed) {
                Player player = Bukkit.getPlayer(id);
                if (player != null && !player.isDead() && player.getWorld().equals(trap.world)
                        && trap.inside.contains(player.getLocation().toVector())) {
                    applySlow(player, trap, after);
                }
            }
        }
        effects(trap, false);
        for (Map.Entry<Block, BlockData> entry : trap.placed.entrySet()) {
            Block block = entry.getKey();
            if (block.getType() == entry.getValue().getMaterial()) block.setType(Material.AIR, false);
            blocks.remove(block);
        }
    }

    private void effects(Trap trap, boolean appear) {
        Location at = trap.center.clone().add(0, 1, 0);
        World world = trap.world;
        switch (trap.type) {
            case IRON_TRAP -> {
                world.playSound(at, appear ? Sound.BLOCK_ANVIL_PLACE : Sound.BLOCK_CHAIN_BREAK, 0.7f, appear ? 1.3f : 0.8f);
                world.spawnParticle(Particle.CRIT, at, 40, 1.2, 1.2, 1.2, 0.2);
            }
            case ICE_TRAP -> {
                world.playSound(at, appear ? Sound.BLOCK_GLASS_PLACE : Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
                world.spawnParticle(Particle.SNOWFLAKE, at, 60, 1.3, 1.3, 1.3, 0.05);
            }
            default -> {
                world.playSound(at, appear ? Sound.ENTITY_WARDEN_SONIC_CHARGE : Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 0.8f);
                world.spawnParticle(Particle.REVERSE_PORTAL, at, 200, 2.5, 2.5, 2.5, 0.1);
            }
        }
    }

    private void ambient(Trap trap) {
        Location at = trap.center.clone().add(0, 1.2, 0);
        switch (trap.type) {
            case ICE_TRAP -> trap.world.spawnParticle(Particle.SNOWFLAKE, at, 4, 0.8, 0.8, 0.8, 0.01);
            case SHADOW_SPHERE -> trap.world.spawnParticle(Particle.DUST, at, 14, 2.5, 2, 2.5, 0,
                    new Particle.DustOptions(Color.fromRGB(70, 20, 110), 1.6f));
            default -> trap.world.spawnParticle(Particle.ELECTRIC_SPARK, at, 2, 0.8, 0.8, 0.8, 0);
        }
    }

    public void removeAll() {
        traps.forEach(this::remove);
        traps.clear();
        save();
    }

    /** Список блоков на диске: после краша сервера "вечных" клеток не останется. */
    private void save() {
        List<String> lines = new ArrayList<>();
        for (Trap trap : traps) {
            trap.placed.forEach((block, data) -> lines.add(block.getWorld().getName() + ";" + block.getX() + ";"
                    + block.getY() + ";" + block.getZ() + ";" + data.getMaterial().name()));
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("blocks", lines);
        try {
            yaml.save(store);
        } catch (IOException e) {
            plugin.getLogger().warning("Не удалось сохранить блоки ловушек: " + e.getMessage());
        }
    }

    public void cleanupAfterCrash() {
        if (!store.exists()) return;
        for (String line : YamlConfiguration.loadConfiguration(store).getStringList("blocks")) {
            String[] part = line.split(";");
            World world = Bukkit.getWorld(part[0]);
            if (world == null) continue;
            Block block = world.getBlockAt(Integer.parseInt(part[1]), Integer.parseInt(part[2]), Integer.parseInt(part[3]));
            if (block.getType().name().equals(part[4])) block.setType(Material.AIR, false);
        }
        save();
    }
}
