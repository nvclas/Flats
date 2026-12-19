package de.nvclas.flats.core.listeners;

import de.nvclas.flats.core.BaseFlats;
import de.nvclas.flats.core.cache.FlatsCache;
import de.nvclas.flats.core.storage.StorageException;
import de.nvclas.flats.core.util.Permission;
import de.nvclas.flats.core.volumes.Flat;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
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
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * Handles the protection of flats
 */
public class ProtectionListener implements Listener {

    /**
     * Stands in for the flat of a location that cannot be checked because the storage is not accessible. It has
     * neither an owner nor trusted players, so only admins may modify it.
     */
    private static final Flat UNKNOWN_FLAT = new Flat("", null, List.of(), new LinkedHashSet<>());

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
            Flat flat = getFlatAt(event.getInteractionPoint());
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
        Entity damager = resolveShooter(event.getDamager());
        if (damager instanceof Player) {
            cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getEntity()), damager);
        }
    }

    @EventHandler
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        cancelEventIfPlayerNotTrustedOrOwner(event, getFlatAt(event.getEntity()), event.getRemover());
    }

    @EventHandler
    public void onVehicleDamage(VehicleDamageEvent event) {
        Entity attacker = resolveShooter(event.getAttacker());
        if (attacker instanceof Player) {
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
        event.blockList().removeIf(block -> reachesIntoFlat(event.getBlock(), block));
    }

    private Flat getFlatAt(@NotNull Block block) {
        return getFlatAt(block.getLocation());
    }

    private Flat getFlatAt(@NotNull Entity entity) {
        return getFlatAt(entity.getLocation());
    }

    private Flat getFlatAt(@NotNull Location location) {
        try {
            return flatsCache.getFlatAtLocation(location);
        } catch (StorageException e) {
            return UNKNOWN_FLAT;
        }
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
     * Denies the use of the held item if it would affect a flat next to the clicked block, e.g. by placing an armor
     * stand or using a spawn egg. Food stays usable. The interaction with the clicked block itself stays unaffected.
     */
    private void denyItemUseIntoFlat(@NotNull PlayerInteractEvent event, @NotNull Block clickedBlock) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (isFood(event.getItem())) {
            return;
        }
        Flat flat = getFlatAt(clickedBlock.getRelative(event.getBlockFace()));
        if (!mayModify(flat, event.getPlayer())) {
            event.setUseItemInHand(Event.Result.DENY);
        }
    }

    private boolean isFood(@Nullable ItemStack item) {
        return item != null && item.getType().isEdible();
    }

    /**
     * Returns the shooter if the entity is a projectile, otherwise the entity itself.
     */
    private @Nullable Entity resolveShooter(@Nullable Entity entity) {
        if (entity instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
            return shooter;
        }
        return entity;
    }

    /**
     * Whether something coming from {@code source} would affect a flat that {@code source} is not part of.
     */
    private boolean reachesIntoFlat(@NotNull Block source, @NotNull Block target) {
        Flat targetFlat = getFlatAt(target);
        return targetFlat == UNKNOWN_FLAT || targetFlat != null && !Flat.isSame(targetFlat, getFlatAt(source));
    }
}
