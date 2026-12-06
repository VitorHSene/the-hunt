package com.sene.vitor.npcailab.werewolf.director;

import org.joml.Vector3d;

public interface DirectorHooks {

    default void onTick(Director director, Vector3d player, Vector3d wolf) {}

    default void onBackStage(Director director) {}

    default boolean ambushThroughFloor(Director director, Vector3d noise, double loudness) { return false; }

    default Vector3d foodWindow(Director director, Vector3d wolf) { return null; }

    default double protectionRange(Director director, double secondsIntoMatch) { return 0; }

    DirectorHooks NONE = new DirectorHooks() {};
}
