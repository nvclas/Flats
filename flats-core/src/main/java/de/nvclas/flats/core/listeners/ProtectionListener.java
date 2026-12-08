package de.nvclas.flats.core.listeners;

import de.nvclas.flats.core.BaseFlats;
import de.nvclas.flats.core.cache.FlatsCache;
import de.nvclas.flats.core.util.Permission;
import de.nvclas.flats.core.volumes.Flat;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Handles the protection of flats
 */
public class ProtectionListener implements Listener {

    private final BaseFlats plugin;
    private final FlatsCache flatsCache;

    public ProtectionListener(BaseFlats plugin) {
        this.plugin = plugin;
        this.flatsCache = plugin.getFlatsCache();
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getBlock()), event.getPlayer());
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getBlock()), event.getPlayer());
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        Block clickedBlock = event.getClickedBlock();
        if (clickedBlock != null) {
            cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(clickedBlock), event.getPlayer());
            denyItemUseIntoFlat(event, clickedBlock);
            return;
        }
        if (event.getInteractionPoint() != null) {
            Flat flat = flatsCache.getFlatAtLocation(event.getInteractionPoint());
            cancelEventIfPlayerNotTrustedOrOwner(event, flat, event.getPlayer());
        }
    }

    @EventHandler
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getRightClicked()), event.getPlayer());
    }

    @EventHandler
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
        cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getRightClicked()), event.getPlayer());
    }

    @EventHandler
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getBlock()), event.getPlayer());
    }

    @EventHandler
    public void onBucketFill(PlayerBucketFillEvent event) {
        cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getBlock()), event.getPlayer());
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getEntity()), event.getDamager());
    }

    @EventHandler
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getEntity()), event.getRemover());
    }

    @EventHandler
    public void onVehicleDamage(VehicleDamageEvent event) {
        Entity attacker = event.getAttacker();
        if (attacker != null) {
            cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getVehicle()), attacker);
        }
    }

    @EventHandler
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (!(event.getEntity() instanceof FallingBlock fallingBlock)) {
            cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getBlock()), event.getEntity());
            return;
        }
        Location origin = fallingBlock.getOrigin();
        if (origin != null && reachesIntoFlat(origin.getBlock(), event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockFromTo(BlockFromToEvent event) {
        if (reachesIntoFlat(event.getBlock(), event.getToBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPistonExtend(BlockPistonExtendEvent event) {
        Block piston = event.getBlock();
        BlockFace direction = event.getDirection();

        // The piston head reaches into the next block even if there is nothing to push
        boolean headReachesIntoFlat = reachesIntoFlat(piston, piston.getRelative(direction));
        boolean blocksReachIntoFlat = event.getBlocks()
                .stream()
                .anyMatch(block -> reachesIntoFlat(piston, block)
                        || reachesIntoFlat(piston, block.getRelative(direction)));

        if (headReachesIntoFlat || blocksReachIntoFlat) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> reachesIntoFlat(event.getBlock(), block))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockDispense(BlockDispenseEvent event) {
        Block dispenser = event.getBlock();
        if (!(dispenser.getBlockData() instanceof Directional directional)) {
            return;
        }
        if (reachesIntoFlat(dispenser, dispenser.getRelative(directional.getFacing()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockIgnite(BlockIgniteEvent event) {
        Flat flat = getFlatAt(event.getBlock());
        if (event.getPlayer() != null) {
            cancelEventIfPlayerNotTrustedOrOwner(event, flat, event.getPlayer());
            return;
        }
        Block source = event.getIgnitingBlock();
        if (flat != null && (source == null || reachesIntoFlat(source, event.getBlock()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockBurn(BlockBurnEvent event) {
        if (getFlatAt(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> getFlatAt(block) != null);
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent event) {
        if (getFlatAt(event.getBlock()) == null) {
            event.blockList().removeIf(block -> getFlatAt(block) != null);
        }
    }

    private Flat getFlatAt(@NotNull Block block) {
        return flatsCache.getFlatAtLocation(block.getLocation());
    }

    private Flat getFlatAt(@NotNull Entity entity) {
        return flatsCache.getFlatAtLocation(entity.getLocation());
    }

    private void cancelEventIfPlayerNotTrustedOrOwner(@NotNull Cancellable event, Flat flat, @NotNull Entity entity) {
        if (!mayModify(flat, entity)) {
            event.setCancelled(true);
        }
    }

    private boolean mayModify(Flat flat, @NotNull Entity entity) {
        if (flat == null) {
            return true;
        }
        if (!(entity instanceof Player player)) {
            return false;
        }
        return Permission.hasAdminPermission(plugin, player) || flat.isOwner(player) || flat.isTrusted(player);
    }

    /**
     * Items such as armor stands or spawn eggs appear next to the clicked block. Only the item is denied instead of
     * cancelling the event, so that the clicked block itself (e.g. a door next to a flat) stays usable.
     */
    private void denyItemUseIntoFlat(@NotNull PlayerInteractEvent event, @NotNull Block clickedBlock) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Flat flat = getFlatAt(clickedBlock.getRelative(event.getBlockFace()));
        if (!mayModify(flat, event.getPlayer())) {
            event.setUseItemInHand(Event.Result.DENY);
        }
    }

    /**
     * Whether something coming from {@code source} would affect a flat that {@code source} is not part of.
     */
    private boolean reachesIntoFlat(@NotNull Block source, @NotNull Block target) {
        Flat targetFlat = getFlatAt(target);
        return targetFlat != null && !Flat.isSame(targetFlat, getFlatAt(source));
    }
}
