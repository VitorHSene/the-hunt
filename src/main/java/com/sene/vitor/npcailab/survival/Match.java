package com.sene.vitor.npcailab.survival;

import com.sene.vitor.npcailab.survival.MapLayout.Spot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The match state machine (lobby, intro, running, ended), plus keys and the player queue.
 * No engine types, so the rules are unit tested. chooseKeys takes keys from each spot kind in turn,
 * so they spread across floors.
 */
public final class Match {

    public enum State { LOBBY, INTRO, RUNNING, ENDED }

    public enum Outcome { CAUGHT, ESCAPED, BOSS_UNLOCKED }

    private State state = State.LOBBY;
    private Outcome outcome;
    private UUID player;
    private final List<Spot> keys = new ArrayList<>();
    private final Set<Spot> found = new HashSet<>();
    private int needed;
    private final Deque<UUID> queue = new ArrayDeque<>();

    public State state() { return state; }
    public Outcome outcome() { return outcome; }
    public UUID player() { return player; }
    public int keysFound() { return found.size(); }
    public int keysNeeded() { return needed; }
    public boolean doorUnlocked() { return state == State.RUNNING && needed > 0 && found.size() >= needed; }

    public List<Spot> remainingKeys() {
        return keys.stream().filter(k -> !found.contains(k)).toList();
    }

    public boolean begin(UUID who, List<Spot> chosenKeys) {
        if (state != State.LOBBY || who == null) return false;
        player = who;
        queue.remove(who);
        keys.clear();
        keys.addAll(chosenKeys);
        found.clear();
        needed = chosenKeys.size();
        outcome = null;
        state = State.INTRO;
        return true;
    }

    public boolean run() {
        if (state != State.INTRO) return false;
        state = State.RUNNING;
        return true;
    }

    public boolean end(Outcome how) {
        if (state != State.RUNNING && state != State.INTRO) return false;
        outcome = how;
        state = State.ENDED;
        return true;
    }

    public UUID reset() {
        UUID was = player;
        state = State.LOBBY;
        player = null;
        outcome = null;
        keys.clear();
        found.clear();
        needed = 0;
        return was;
    }

    public boolean pickKey(Spot key) {
        return state == State.RUNNING && keys.contains(key) && found.add(key);
    }

    public int enqueue(UUID who) {
        if (who.equals(player)) return 0;
        if (!queue.contains(who)) queue.addLast(who);
        return new ArrayList<>(queue).indexOf(who) + 1;
    }

    public void dequeue(UUID who) {
        queue.remove(who);
    }

    public UUID nextInQueue() {
        return queue.peekFirst();
    }

    public int queued() {
        return queue.size();
    }

    public static List<Spot> chooseKeys(List<Spot> candidates, int n, Random random) {
        List<Spot> shuffled = new ArrayList<>(candidates);
        Collections.shuffle(shuffled, random);
        Map<String, List<Spot>> byFloor = new LinkedHashMap<>();
        for (Spot s : shuffled) byFloor.computeIfAbsent(s.kind, k -> new ArrayList<>()).add(s);
        List<Spot> out = new ArrayList<>();
        while (out.size() < n && !byFloor.isEmpty()) {
            for (var it = byFloor.values().iterator(); it.hasNext() && out.size() < n; ) {
                List<Spot> floor = it.next();
                out.add(floor.removeFirst());
                if (floor.isEmpty()) it.remove();
            }
        }
        return out;
    }
}
