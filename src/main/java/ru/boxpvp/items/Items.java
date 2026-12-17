package ru.boxpvp.items;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.FoodComponent;
import org.bukkit.inventory.meta.components.UseCooldownComponent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

public final class Items {
    private final BoxItemsPlugin plugin;
    private final NamespacedKey idKey;
    private final NamespacedKey usesKey;

    public Items(BoxItemsPlugin plugin) {
        this.plugin = plugin;
        this.idKey = new NamespacedKey(plugin, "item");
        this.usesKey = new NamespacedKey(plugin, "uses");
    }

    /** Сколько применений у нового предмета; 0 = обычный расходуемый. */
    public int maxUses(CustomItem type) {
        return Math.max(0, plugin.getConfig().getInt(type.path("uses"), 0));
    }

    public int usesLeft(ItemStack stack, CustomItem type) {
        return stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(usesKey, PersistentDataType.INTEGER, maxUses(type));
    }

    public ItemStack create(CustomItem type, int amount) {
        return create(type, amount, maxUses(type));
    }

    public ItemStack create(CustomItem type, int amount, int uses) {
        ItemStack stack = new ItemStack(type.base);
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, type.id());
        meta.itemName(text(type.title, TextColor.color(type.color)));
        meta.customName(text(type.title, TextColor.color(type.color)));
        meta.setItemModel(new NamespacedKey("boxpvp", type.id()));
        meta.setTooltipStyle(new NamespacedKey("boxpvp", type.id()));
        meta.setMaxStackSize(type.maxStack);

        ConfigurationSection section = plugin.getConfig().getConfigurationSection(type.section + "." + type.id());
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        for (String line : type.lore) {
            if (section != null) {
                for (String key : section.getKeys(false)) {
                    line = line.replace("%" + key + "%", String.valueOf(section.get(key)));
                }
            }
            lore.add(text(line, NamedTextColor.GRAY));
        }
        lore.add(Component.empty());
        lore.add(text("⌚ Перезарядка: " + plugin.getConfig().getInt(type.path("cooldown")) + " сек.",
                TextColor.color(type.color)));
        int max = maxUses(type);
        if (max > 0) {
            lore.add(text("✦ Применений: " + uses + "/" + max, NamedTextColor.WHITE));
            meta.getPersistentDataContainer().set(usesKey, PersistentDataType.INTEGER, uses);
            if (meta instanceof Damageable bar) { // полоска остатка под иконкой
                bar.setMaxDamage(max);
                bar.setDamage(Math.max(0, max - uses));
            }
        }
        meta.lore(lore);

        UseCooldownComponent cooldown = meta.getUseCooldown();
        cooldown.setCooldownSeconds(Math.max(1, plugin.getConfig().getInt(type.path("cooldown"))));
        cooldown.setCooldownGroup(new NamespacedKey("boxpvp", type.id()));
        meta.setUseCooldown(cooldown);

        if (type.kind == CustomItem.Kind.FOOD) {
            // голод выдаёт плагин, поэтому ванильная сытость нулевая
            FoodComponent food = meta.getFood();
            food.setNutrition(0);
            food.setSaturation(0);
            food.setCanAlwaysEat(true);
            meta.setFood(food);
        }
        stack.setItemMeta(meta);
        stack.setAmount(amount);
        return stack;
    }

    public CustomItem of(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return null;
        String id = stack.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
        return id == null ? null : CustomItem.byId(id);
    }

    public static Component text(String value, TextColor color) {
        return Component.text(value, color).decoration(TextDecoration.ITALIC, false);
    }
}
