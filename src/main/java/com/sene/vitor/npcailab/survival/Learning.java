package com.sene.vitor.npcailab.survival;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class Learning {

    private final Map<String, Integer> counts = new TreeMap<>();
    private final Set<String> unlocked = new TreeSet<>();

    public String record(String tactic, SurvivalConfig c) {
        int count = counts.merge(tactic, 1, Integer::sum);
        String unlock;
        int needed;
        if (tactic.startsWith("hide:")) {
            unlock = "check:" + tactic.substring(5);
            needed = c.hideLearnCount;
        } else if (tactic.equals("torch")) {
            unlock = "flankTorch";
            needed = c.torchLearnCount;
        } else if (tactic.equals("lure")) {
            unlock = "doubtLures";
            needed = c.lureLearnCount;
        } else {
            return null;
        }
        return count >= needed && unlocked.add(unlock) ? unlock : null;
    }

    public boolean knows(String behaviour) {
        return unlocked.contains(behaviour);
    }

    public List<String> checkedKinds() {
        List<String> kinds = new ArrayList<>();
        for (String u : unlocked) if (u.startsWith("check:")) kinds.add(u.substring(6));
        return kinds;
    }

    public int count(String tactic) {
        return counts.getOrDefault(tactic, 0);
    }

    public String describe() {
        return "counts " + counts + ", learned " + unlocked;
    }
}
