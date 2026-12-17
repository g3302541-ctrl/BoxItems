package ru.boxpvp.items;

import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;

/** Блоки ловушек нельзя сломать, взорвать, сдвинуть или использовать как опору. */
public final class ProtectionListener implements Listener {
    private final TrapManager traps;

    public ProtectionListener(TrapManager traps) {
        this.traps = traps;
    }

    // LOWEST: отменяем раньше плагинов, которые выдают награды за ломание блоков
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (traps.isTrapBlock(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent event) {
        if (traps.isTrapBlock(event.getBlockAgainst()) || traps.isTrapBlock(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBucket(PlayerBucketEmptyEvent event) {
        if (traps.isTrapBlock(event.getBlock()) || traps.isTrapBlock(event.getBlockClicked())) event.setCancelled(true);
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(traps::isTrapBlock);
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(traps::isTrapBlock);
    }

    @EventHandler
    public void onExtend(BlockPistonExtendEvent event) {
        for (Block block : event.getBlocks()) {
            if (traps.isTrapBlock(block)) event.setCancelled(true);
        }
    }

    @EventHandler
    public void onRetract(BlockPistonRetractEvent event) {
        for (Block block : event.getBlocks()) {
            if (traps.isTrapBlock(block)) event.setCancelled(true);
        }
    }

    @EventHandler
    public void onFade(BlockFadeEvent event) {
        if (traps.isTrapBlock(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler
    public void onBurn(BlockBurnEvent event) {
        if (traps.isTrapBlock(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler
    public void onEntityChange(EntityChangeBlockEvent event) {
        if (traps.isTrapBlock(event.getBlock())) event.setCancelled(true);
    }
}
