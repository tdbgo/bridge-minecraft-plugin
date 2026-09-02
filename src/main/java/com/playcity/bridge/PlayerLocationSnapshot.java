package com.playcity.bridge;

import java.util.UUID;

record PlayerLocationSnapshot(
    UUID uuid,
    String username,
    String world,
    String worldKey,
    double x,
    double y,
    double z
) {}
