package com.sene.vitor.npcailab.hearing;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

public record Noise(String kind, Vector3d position, double startDistance, double maxDistance,
        Ref<EntityStore> source) {}
