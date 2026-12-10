package de.nvclas.flats.core.storage;

import de.nvclas.flats.core.testutil.TestFlatsPlugin;
import de.nvclas.flats.core.volumes.Area;
import de.nvclas.flats.core.volumes.Flat;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.MockBukkitExtension;
import org.mockbukkit.mockbukkit.MockBukkitInject;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@ExtendWith(MockBukkitExtension.class)
@DisplayName("FlatsStorage Migration Tests")
class SqliteStorageTest {

    @MockBukkitInject
    private ServerMock server;
    @MockBukkitInject
    private TestFlatsPlugin plugin;

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
        if (plugin.getDataFolder().exists() && !plugin.getDataFolder().delete()) {
            fail("Could not delete plugin data folder.");
        }
    }

    @Test
    @DisplayName("Loading a flat with areas in an unloaded world preserves all area data")
    void testLoadFlatWithUnloadedWorld() {
        // Bukkit.getWorld("unloaded_world") returns null since we never register this world in MockBukkit.
        // Area.fromRawData() should create an Area that holds the world name and coordinates in memory,
        // with pos1/pos2 carrying a null world reference.
        String worldName = "unloaded_world";
        Area area = Area.fromRawData(worldName, new Area.Bounds(0, 10, 0, 20, 0, 10), "test_flat");

        assertNull(area.getPos1().getWorld(), "World reference should be null for an unloaded world");
        assertEquals(worldName, area.getWorldName(), "World name should be preserved even without a loaded world");

        // Save the flat — saveFlat() uses area.getWorldName(), so no live World is required
        Flat flat = new Flat("test_flat", area);
        plugin.getStorageAdapter().saveFlat(flat);

        Flat loaded = plugin.getStorageAdapter().loadFlat("test_flat");

        assertNotNull(loaded, "Flat should be loaded even when its world is not currently loaded");
        assertEquals(1, loaded.getAreas().size(), "All areas should be preserved when the world is not loaded");

        Area loadedArea = loaded.getAreas().getFirst();
        assertEquals(worldName, loadedArea.getWorldName(), "World name should be preserved after load");
        assertEquals(0, loadedArea.getMinX(), "minX should be preserved");
        assertEquals(10, loadedArea.getMaxX(), "maxX should be preserved");
        assertEquals(0, loadedArea.getMinY(), "minY should be preserved");
        assertEquals(20, loadedArea.getMaxY(), "maxY should be preserved");
        assertEquals(0, loadedArea.getMinZ(), "minZ should be preserved");
        assertEquals(10, loadedArea.getMaxZ(), "maxZ should be preserved");
        assertNull(loadedArea.getPos1().getWorld(), "World reference should remain null for an unloaded world");
    }

    @Test
    @DisplayName("Owner and trusted players are restored after loading a flat")
    void testLoadFlatWithPlayers() {
        PlayerMock owner = server.addPlayer();
        PlayerMock trusted = server.addPlayer();
        Flat flat = new Flat("my_flat",
                Area.fromRawData("world", new Area.Bounds(0, 10, 0, 20, 0, 10), "my_flat"));
        flat.setOwner(owner);
        flat.addTrusted(trusted);
        plugin.getStorageAdapter().saveFlat(flat);

        Flat loaded = plugin.getStorageAdapter().loadFlat("my_flat");

        assertNotNull(loaded, "Flat should be loaded");
        assertTrue(loaded.isOwner(owner), "Owner should be preserved after load");
        assertTrue(loaded.isTrusted(trusted), "Trusted player should be preserved after load");
        assertFalse(loaded.isTrusted(owner), "Owner should not be listed as trusted");
    }

    @Test
    @DisplayName("A failed save is reported and leaves no unsaved state in the cache")
    void testFailedSave() throws SQLException {
        Area area = Area.fromRawData("world", new Area.Bounds(0, 10, 0, 20, 0, 10), "my_flat");
        plugin.getStorageAdapter().saveFlat(new Flat("my_flat", area));
        Flat flat = plugin.getFlatsCache().getExistingFlat("my_flat");
        File dbFile = new File(plugin.getDataFolder(), plugin.getConfigAdapter().getSqliteFileName());
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
                Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TRIGGER fail_update BEFORE UPDATE ON flats BEGIN SELECT RAISE(ABORT, 'fail'); END");
        }
        flat.setOwner(server.addPlayer());

        assertThrows(StorageException.class, () -> plugin.getFlatsCache().save(flat));

        assertFalse(plugin.getFlatsCache().getExistingFlat("my_flat").hasOwner(), "Owner should not be cached");
    }

    @Test
    @DisplayName("Filtering flat names treats wildcards in the prefix literally")
    void testFilteredFlatNames() {
        Area area = Area.fromRawData("world", new Area.Bounds(0, 10, 0, 20, 0, 10), "my_flat");
        plugin.getStorageAdapter().saveFlat(new Flat("my_flat", area));
        plugin.getStorageAdapter().saveFlat(new Flat("myXflat", area));

        assertEquals(List.of("my_flat"), plugin.getStorageAdapter().getFilteredFlatNames("my_", 10),
                "Underscore should not match any character");
    }

    @Test
    @DisplayName("Verify that Flyway migrations are correctly applied")
    void testMigrationsApplied() throws SQLException {
        File dbFile = new File(plugin.getDataFolder(), plugin.getConfigAdapter().getSqliteFileName());
        assertTrue(dbFile.exists(), "Database file should exist after migration");

        String url = "jdbc:sqlite:" + dbFile.getAbsolutePath();
        try (Connection conn = DriverManager.getConnection(url);
                Statement stmt = conn.createStatement()) {

            // Check if tables from initial migration exist
            assertTableExists(stmt, "flats");
            assertTableExists(stmt, "areas");
            assertTableExists(stmt, "trusted");

            // Check if indexes exist
            assertIndexExists(stmt, "idx_flats_owner_uuid");
            assertIndexExists(stmt, "idx_areas_flat_name");
            assertIndexExists(stmt, "idx_areas_spatial");

            // Check if Flyway metadata table exists
            assertTableExists(stmt, "flyway_schema_history");

            // Check if migration version 2.0.0 is successful
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT success FROM flyway_schema_history WHERE version = '2.0.0'")) {
                assertTrue(rs.next(), "Migration version 2.0.0 should be recorded in flyway_schema_history");
                assertTrue(rs.getBoolean("success"), "Migration version 2.0.0 should be successful");
            }
        }
    }

    private void assertTableExists(@NotNull Statement stmt, @NotNull String tableName) throws SQLException {
        String query = "SELECT name FROM sqlite_master WHERE type='table' AND name=?";
        try (PreparedStatement preparedStatement = stmt.getConnection().prepareStatement(query)) {
            preparedStatement.setString(1, tableName);
            try (ResultSet rs = preparedStatement.executeQuery()) {
                assertTrue(rs.next(), "Table '" + tableName + "' should exist in the database");
            }
        }
    }

    private void assertIndexExists(@NotNull Statement stmt, @NotNull String indexName) throws SQLException {
        String query = "SELECT name FROM sqlite_master WHERE type='index' AND name=?";
        try (PreparedStatement preparedStatement = stmt.getConnection().prepareStatement(query)) {
            preparedStatement.setString(1, indexName);
            try (ResultSet rs = preparedStatement.executeQuery()) {
                assertTrue(rs.next(), "Index '" + indexName + "' should exist in the database");
            }
        }
    }
}
