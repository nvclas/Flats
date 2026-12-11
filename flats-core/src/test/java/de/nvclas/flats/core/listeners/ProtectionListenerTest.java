package de.nvclas.flats.core.listeners;

import de.nvclas.flats.core.testutil.TestFlatsPlugin;
import de.nvclas.flats.core.volumes.Area;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.MockBukkitExtension;
import org.mockbukkit.mockbukkit.MockBukkitInject;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@ExtendWith(MockBukkitExtension.class)
@DisplayName("Flats Protection Tests")
@SuppressWarnings("UnstableApiUsage")
class ProtectionListenerTest {

    @MockBukkitInject
    private TestFlatsPlugin plugin;
    @MockBukkitInject
    private PlayerMock player;
    @MockBukkitInject
    private WorldMock world;

    private ProtectionListener listener;
    private Block insideBlock;
    private Block belowBlock;
    private Block besideBlock;

    @BeforeEach
    void setUp() {
        Area area = new Area(new Location(world, 0, 64, 0), new Location(world, 9, 70, 9), "protected");
        plugin.getFlatsCache().create("protected", area);
        listener = new ProtectionListener(plugin);

        insideBlock = world.getBlockAt(0, 64, 0);
        belowBlock = world.getBlockAt(0, 63, 0);
        besideBlock = world.getBlockAt(-1, 64, 0);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
        if (plugin.getDataFolder().exists() && !plugin.getDataFolder().delete()) {
            fail("Could not delete plugin data folder.");
        }
    }

    @Test
    @DisplayName("Items cannot be used from outside into a flat")
    void itemUseIntoFlat() {
        PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                new ItemStack(Material.ARMOR_STAND), belowBlock, BlockFace.UP);

        listener.onPlayerInteract(event);

        assertEquals(Event.Result.DENY, event.useItemInHand());
        assertEquals(Event.Result.ALLOW, event.useInteractedBlock(), "The block outside stays usable.");
    }

    @Test
    @DisplayName("Food can be used next to a flat")
    void foodNextToFlat() {
        PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                new ItemStack(Material.COOKED_BEEF), belowBlock, BlockFace.UP);

        listener.onPlayerInteract(event);

        assertEquals(Event.Result.DEFAULT, event.useItemInHand());
    }

    @Test
    @DisplayName("Buckets cannot be emptied or filled inside a flat")
    void buckets() {
        PlayerBucketEmptyEvent empty = new PlayerBucketEmptyEvent(player, insideBlock, belowBlock, BlockFace.UP,
                Material.WATER_BUCKET, new ItemStack(Material.BUCKET), EquipmentSlot.HAND);
        PlayerBucketFillEvent fill = new PlayerBucketFillEvent(player, insideBlock, insideBlock, BlockFace.UP,
                Material.BUCKET, new ItemStack(Material.WATER_BUCKET), EquipmentSlot.HAND);

        listener.onBucketEmpty(empty);
        listener.onBucketFill(fill);

        assertTrue(empty.isCancelled());
        assertTrue(fill.isCancelled());
    }

    @Test
    @DisplayName("Armor stands inside a flat cannot be manipulated")
    void armorStand() {
        ArmorStand armorStand = world.spawn(insideBlock.getLocation(), ArmorStand.class);
        PlayerArmorStandManipulateEvent event = new PlayerArmorStandManipulateEvent(player, armorStand,
                new ItemStack(Material.AIR), new ItemStack(Material.IRON_HELMET), EquipmentSlot.HEAD,
                EquipmentSlot.HAND);

        listener.onArmorStandManipulate(event);

        assertTrue(event.isCancelled());
    }

    @Test
    @DisplayName("Pistons cannot move blocks into or out of a flat")
    void pistons() {
        Block outsidePiston = world.getBlockAt(-2, 64, 0);
        BlockPistonExtendEvent extend = new BlockPistonExtendEvent(outsidePiston, List.of(besideBlock),
                BlockFace.EAST);
        BlockPistonRetractEvent retract = new BlockPistonRetractEvent(outsidePiston, List.of(insideBlock),
                BlockFace.WEST);

        listener.onPistonExtend(extend);
        listener.onPistonRetract(retract);

        assertTrue(extend.isCancelled());
        assertTrue(retract.isCancelled());
    }

    @Test
    @DisplayName("Pistons inside a flat keep working")
    void pistonInsideFlat() {
        BlockPistonExtendEvent event = new BlockPistonExtendEvent(insideBlock,
                List.of(world.getBlockAt(1, 64, 0)), BlockFace.EAST);

        listener.onPistonExtend(event);

        assertFalse(event.isCancelled());
    }

    @Test
    @DisplayName("Blocks inside a flat cannot burn or be ignited from outside")
    void fire() {
        BlockBurnEvent burn = new BlockBurnEvent(insideBlock, besideBlock);
        BlockIgniteEvent ignite = new BlockIgniteEvent(insideBlock, BlockIgniteEvent.IgniteCause.SPREAD,
                besideBlock);

        listener.onBlockBurn(burn);
        listener.onBlockIgnite(ignite);

        assertTrue(burn.isCancelled());
        assertTrue(ignite.isCancelled());
    }

    @Test
    @DisplayName("Blocks cannot be broken where the storage cannot be checked")
    void unavailableStorage() throws SQLException {
        File dbFile = new File(plugin.getDataFolder(), plugin.getConfigAdapter().getSqliteFileName());
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
                Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE areas");
        }
        BlockBreakEvent event = new BlockBreakEvent(world.getBlockAt(5_000, 64, 5_000), player);

        listener.onBlockBreak(event);

        assertTrue(event.isCancelled());
    }
}
