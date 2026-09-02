package com.playcity.bridge;

interface PlayerLocationsResolver {
    Iterable<PlayerLocationSnapshot> findOnlinePlayers();
}
