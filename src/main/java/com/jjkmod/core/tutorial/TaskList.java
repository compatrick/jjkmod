package com.jjkmod.core.tutorial;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Ordered checklist for an onboarding stage. Tasks can be completed in any order; display follows the order given. */
public final class TaskList {
    private final Map<String, Boolean> tasks = new LinkedHashMap<>();

    public TaskList(String... keys) {
        if (keys.length == 0) throw new IllegalArgumentException("empty task list");
        for (String k : keys) tasks.put(k, false);
    }

    /** Marks a task done. Unknown keys are ignored (returns false). */
    public boolean complete(String key) {
        if (!tasks.containsKey(key)) return false;
        tasks.put(key, true);
        return true;
    }

    public boolean isDone(String key) { return tasks.getOrDefault(key, false); }
    public boolean isComplete() { return !tasks.containsValue(false); }
    public List<String> keys() { return List.copyOf(tasks.keySet()); }

    public Optional<String> current() {
        return tasks.entrySet().stream().filter(e -> !e.getValue()).map(Map.Entry::getKey).findFirst();
    }
}
