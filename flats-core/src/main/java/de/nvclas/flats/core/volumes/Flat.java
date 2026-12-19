package de.nvclas.flats.core.volumes;

import lombok.Getter;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.SequencedSet;
import java.util.UUID;

/**
 * Represents a flat composed of multiple {@link Area} objects.
 * A flat can have an owner and a unique name.
 */
@Getter
public class Flat {

    private final List<Area> areas;
    private final SequencedSet<UUID> trusted;
    private final String name;
    private UUID owner;

    public Flat(String name, Area area) {
        this.name = name;
        areas = new ArrayList<>(List.of(area));
        trusted = new LinkedHashSet<>();
    }

    public Flat(String name, UUID owner, List<Area> areas, SequencedSet<UUID> trusted) {
        this.name = name;
        this.owner = owner;
        this.areas = areas;
        this.trusted = trusted;
    }

    /**
     * Checks if two {@link Flat} instances are considered the same based on their names.
     *
     * @param flat      The first {@link Flat} instance to compare.
     * @param otherFlat The second {@link Flat} instance to compare.
     * @return {@code true} if the flats have the same name; {@code false} otherwise.
     */
    public static boolean isSame(Flat flat, Flat otherFlat) {
        if (flat == null || otherFlat == null) {
            return flat == otherFlat;
        }
        return flat.getName().equals(otherFlat.getName());
    }

    /**
     * Checks whether the specified {@link OfflinePlayer} is the owner of this {@code Flat}.
     *
     * @param player The {@link OfflinePlayer} to check. Must not be null.
     * @return {@code true} if the given player is the owner of this flat; {@code false} otherwise.
     */
    public boolean isOwner(@NotNull OfflinePlayer player) {
        return player.getUniqueId().equals(owner);
    }

    /**
     * Sets the owner of this {@code Flat}.
     *
     * @param player The new owner, must not be null.
     */
    public void setOwner(@NotNull OfflinePlayer player) {
        owner = player.getUniqueId();
    }

    /**
     * Removes the owner of this {@code Flat}.
     */
    public void removeOwner() {
        owner = null;
    }

    /**
     * Determines whether this {@link Flat} has an owner assigned.
     *
     * @return {@code true} if an owner is assigned to this flat; {@code false} otherwise.
     */
    public boolean hasOwner() {
        return owner != null;
    }

    /**
     * Checks if the given {@link OfflinePlayer} is one of the trusted players for this flat.
     *
     * @param player The {@link OfflinePlayer} to check. Must not be null.
     * @return {@code true} if the specified player is trusted; {@code false} otherwise.
     */
    public boolean isTrusted(@NotNull OfflinePlayer player) {
        return trusted.contains(player.getUniqueId());
    }

    /**
     * Adds the specified {@link OfflinePlayer} to the trusted players of this flat.
     * <p>
     * Trusted players have access to this flat's resources.
     *
     * @param player The {@link OfflinePlayer} to be added to the trusted players. Must not be null.
     */
    public void addTrusted(@NotNull OfflinePlayer player) {
        trusted.add(player.getUniqueId());
    }

    /**
     * Removes the specified {@link OfflinePlayer} from the trusted players of this flat.
     *
     * @param player The {@link OfflinePlayer} to be removed from the trusted players. Must not be null.
     */
    public void removeTrusted(@NotNull OfflinePlayer player) {
        trusted.remove(player.getUniqueId());
    }

    /**
     * Adds a new {@link Area} to the list of areas associated with this flat.
     *
     * @param area The {@link Area} to add. Must not be null.
     */
    public void addArea(@NotNull Area area) {
        areas.add(area);
    }
}
