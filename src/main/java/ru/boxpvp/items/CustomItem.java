package ru.boxpvp.items;

import org.bukkit.Material;

import java.util.List;
import java.util.Locale;

public enum CustomItem {
    IRON_TRAP(Kind.TRAP, "traps", Material.IRON_NUGGET, "⛓ Железная клетка", 0xD5DCE4, 16, '\uE000',
            List.of("▸ ПКМ: клетка из железных прутьев", "⌛ Держится %duration% сек.")),
    ICE_TRAP(Kind.TRAP, "traps", Material.SNOWBALL, "❄ Ледяная клетка", 0x7FDBFF, 16, '\uE001',
            List.of("▸ ПКМ: клетка из голубого льда", "❄ Замедляет противника внутри", "⌛ Держится %duration% сек.")),
    SHADOW_SPHERE(Kind.TRAP, "traps", Material.FLINT, "☯ Теневая сфера", 0xB57CFF, 16, '\uE002',
            List.of("▸ ПКМ: большая сфера тьмы", "◉ Радиус %radius% блока", "⌛ Держится %duration% сек.")),
    FIRE_ROLL(Kind.FOOD, "food", Material.BREAD, "♨ Огненный рулет", 0xFF8A2A, 16, '\uE003',
            List.of("➤ Скорость I на %speed-seconds% сек.", "◆ +%hunger-points% голода постепенно")),
    MINT_BERRY(Kind.FOOD, "food", Material.APPLE, "✿ Мятная ягода", 0x45F0C8, 16, '\uE004',
            List.of("✔ Снимает негативные эффекты", "◆ +%hunger-points% голода")),
    DASH_AMULET(Kind.ARTIFACT, "artifacts", Material.FEATHER, "➶ Амулет рывка", 0x3FE7D8, 1, '\uE005',
            List.of("▸ ПКМ: рывок вперёд", "✦ Отталкивает врагов рядом")),
    BASTION_SHARD(Kind.ARTIFACT, "artifacts", Material.PRISMARINE_SHARD, "⛨ Осколок бастиона", 0x4FD6A8, 1, '\uE006',
            List.of("▸ ПКМ: щит на %duration% сек.", "◈ Урон от игроков снижен", "↺ Отталкивает атакующего"));

    public enum Kind { TRAP, FOOD, ARTIFACT }

    public final Kind kind;
    public final String section;
    public final Material base;
    public final String title;
    public final int color;
    public final int maxStack;
    public final char icon;
    public final List<String> lore;

    CustomItem(Kind kind, String section, Material base, String title, int color, int maxStack, char icon, List<String> lore) {
        this.kind = kind;
        this.section = section;
        this.base = base;
        this.title = title;
        this.color = color;
        this.maxStack = maxStack;
        this.icon = icon;
        this.lore = lore;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String path(String key) {
        return section + "." + id() + "." + key;
    }

    public static CustomItem byId(String id) {
        for (CustomItem item : values()) {
            if (item.id().equalsIgnoreCase(id)) return item;
        }
        return null;
    }
}
