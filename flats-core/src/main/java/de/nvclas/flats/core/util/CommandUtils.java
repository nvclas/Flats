package de.nvclas.flats.core.util;

import de.nvclas.flats.core.BaseFlats;
import de.nvclas.flats.core.schedulers.CommandDelayScheduler;
import lombok.experimental.UtilityClass;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Utility class that provides methods for working with commands and player-related operations.
 */
@UtilityClass
public class CommandUtils {

    /**
     * Finds an offline player by name, if the player is cached.
     * Sends an error message to the command sender if the player is not found.
     *
     * @param plugin            The {@link BaseFlats} plugin instance. Must not be null.
     * @param commandSender     The {@link Player} sending the command. Must not be null.
     * @param offlinePlayerName The name of the offline player to search for. Must not be null.
     * @return The {@link OfflinePlayer} if found, or {@code null} if the player is not cached.
     */
    public @Nullable OfflinePlayer findOfflinePlayer(@NotNull BaseFlats plugin, @NotNull Player commandSender,
            @NotNull String offlinePlayerName) {
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(offlinePlayerName);
        if (target == null) {
            commandSender.sendMessage(plugin.getPrefix() + I18n.translate("error.player_not_found", offlinePlayerName));
            return null;
        }
        return target;
    }

    /**
     * Finds the last known name of a player.
     *
     * @param playerId The unique id of the player. Must not be null.
     * @return The name of the player, or {@code null} if the server does not know it.
     */
    public @Nullable String findPlayerName(@NotNull UUID playerId) {
        return Bukkit.getOfflinePlayer(playerId).getName();
    }

    /**
     * Checks if the specified command is on cooldown for the given player.
     * <p>
     * If the command is on cooldown, informs the player of the remaining delay.
     *
     * @param plugin          The {@link BaseFlats} plugin instance. Must not be null.
     * @param player          The {@link Player} for whom the cooldown is being checked. Must not be null.
     * @param fullCommandName The name of the command to check. Must not be null.
     * @return {@code true} if the command is on cooldown for the player, {@code false} otherwise.
     */
    public boolean isCommandOnCooldown(@NotNull BaseFlats plugin, @NotNull Player player,
            @NotNull String fullCommandName) {
        long delay = CommandDelayScheduler.getDelay(player, fullCommandName);
        if (delay != 0) {
            player.sendMessage(plugin.getPrefix() + I18n.translate("error.command_delay", delay));
            return true;
        }
        return false;
    }
}
