package com.playcity.bridge;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

final class BukkitPlayerLocationsResolver implements PlayerLocationsResolver {
    @Override
    public Iterable<PlayerLocationSnapshot> findOnlinePlayers() {
        int snapshotLimit = PlayerLocationsAction.MAX_PLAYERS + 1;
        List<PlayerLocationSnapshot> snapshots = new ArrayList<>(
            Math.min(Bukkit.getOnlinePlayers().size(), snapshotLimit)
        );
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (snapshots.size() >= snapshotLimit) {
                break;
            }
            Location location = player.getLocation();
            World world = location.getWorld();
            if (world == null) {
                continue;
            }
            snapshots.add(new PlayerLocationSnapshot(
                player.getUniqueId(),
                player.getName(),
                world.getName(),
                world.getKey().toString(),
                location.getX(),
                location.getY(),
                location.getZ()
            ));
        }
        return snapshots;
    }
}
