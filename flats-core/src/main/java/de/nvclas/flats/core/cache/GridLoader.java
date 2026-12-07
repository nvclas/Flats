package de.nvclas.flats.core.cache;

import de.nvclas.flats.core.storage.StorageAdapter;
import de.nvclas.flats.core.volumes.Area;
import lombok.RequiredArgsConstructor;
import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class GridLoader {

    private final StorageAdapter storageAdapter;
    private final SpatialIndex spatialIndex;
    /**
     * Receives the names of all flats found in a freshly loaded grid cell, before the cell becomes visible
     * in the spatial index. Used to warm the flat cache.
     */
    private final Consumer<Collection<String>> flatPreloader;

    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Flats-DB-Worker");
        thread.setDaemon(true);
        return thread;
    });

    private final ConcurrentHashMap<SpatialIndex.GridKey, CompletableFuture<Void>> loadingFutures = new ConcurrentHashMap<>();

    /**
     * Initiates asynchronous loading of grid cell data for the specified world and coordinates.
     * If the grid cell is already loaded, a completed future is returned immediately.
     * The loaded data is stored in the spatial index for future use.
     *
     * @param worldName the name of the world
     * @param gridX     the X coordinate of the grid cell
     * @param gridZ     the Z coordinate of the grid cell
     * @return a {@link CompletableFuture} that completes when the grid cell data is loaded
     */
    public @NotNull CompletableFuture<Void> prefetchGridCell(@NotNull String worldName, int gridX, int gridZ) {
        SpatialIndex.GridKey key = new SpatialIndex.GridKey(worldName, gridX, gridZ);
        if (spatialIndex.isLoaded(key)) {
            return CompletableFuture.completedFuture(null);
        }

        CompletableFuture<Void> future = loadingFutures.computeIfAbsent(key, this::loadCellAsync);
        future.whenComplete((result, error) -> loadingFutures.remove(key, future));
        return future;
    }

    private @NotNull CompletableFuture<Void> loadCellAsync(@NotNull SpatialIndex.GridKey key) {
        return CompletableFuture.runAsync(() -> loadCell(key), dbExecutor);
    }

    /**
     * Loads a grid cell from storage and makes it available in the spatial index.
     * <p>
     * The flats of the cell are put into the flat cache first, so they are already available
     * as soon as the cell becomes visible.
     */
    private void loadCell(@NotNull SpatialIndex.GridKey key) {
        List<Area> areas = queryAreas(key);
        preloadFlats(areas);
        spatialIndex.setAreas(key.worldName(), key.x(), key.z(), areas);
    }

    private @NotNull List<Area> queryAreas(@NotNull SpatialIndex.GridKey key) {
        int minX = key.x() * SpatialIndex.GRID_SIZE;
        int minZ = key.z() * SpatialIndex.GRID_SIZE;
        int maxX = minX + SpatialIndex.GRID_SIZE - 1;
        int maxZ = minZ + SpatialIndex.GRID_SIZE - 1;
        return storageAdapter.getAreasIntersecting(key.worldName(), minX, maxX, minZ, maxZ);
    }

    private void preloadFlats(@NotNull List<Area> areas) {
        if (areas.isEmpty()) {
            return;
        }
        Set<String> flatNames = areas.stream().map(Area::getFlatName).collect(Collectors.toSet());
        flatPreloader.accept(flatNames);
    }

    /**
     * Initiates asynchronous loading of grid cell data for a square region surrounding the specified location.
     * <p>
     * The method calculates the grid coordinates based on the provided location and loads all cells
     * within the defined radius in both X and Z directions.
     *
     * @param location the central {@code Location} used to determine the starting grid cell.
     * @param radius   the distance (in grid units) from the center to the farthest grid cell to be loaded.
     */
    public void prefetchSurroundingGridCells(@NotNull Location location, int radius) {
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        int centerGridX = Math.floorDiv(location.getBlockX(), SpatialIndex.GRID_SIZE);
        int centerGridZ = Math.floorDiv(location.getBlockZ(), SpatialIndex.GRID_SIZE);
        String worldName = world.getName();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                prefetchGridCell(worldName, centerGridX + dx, centerGridZ + dz);
            }
        }
    }

    /**
     * Makes sure the grid cell containing the given location is loaded.
     * <p>
     * If it is not, the cell is loaded synchronously on the calling thread instead of waiting for the single
     * background worker, so the caller never queues up behind pending prefetches. Storage access is serialized
     * by the storage adapter, so at worst this waits for the one query the worker is currently running.
     *
     * @param location the {@code Location} used to determine the grid cell that needs to be loaded.
     */
    public void ensureLoaded(@NotNull Location location) {
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        SpatialIndex.GridKey key = spatialIndex.getGridKey(location);
        if (!spatialIndex.isLoaded(key)) {
            loadCell(key);
        }
    }

    /**
     * Shuts down the background data loading executor and attempts to gracefully terminate all ongoing tasks.
     * <p>
     * If the executor does not terminate within a specified timeout, it forces immediate shutdown.
     * <p>
     * If the current thread is interrupted during shutdown, it forces immediate shutdown and re-interrupts the current thread.
     */
    public void shutdown() {
        dbExecutor.shutdown();
        try {
            if (!dbExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                dbExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            dbExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
