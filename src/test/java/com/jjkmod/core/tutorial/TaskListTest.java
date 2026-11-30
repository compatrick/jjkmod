package com.jjkmod.core.tutorial;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TaskListTest {
    @Test
    void completesInAnyOrder() {
        TaskList t = new TaskList("a", "b", "c");
        assertEquals("a", t.current().orElseThrow());
        assertTrue(t.complete("b"));
        assertEquals("a", t.current().orElseThrow());
        assertFalse(t.complete("zzz"));
        t.complete("a");
        t.complete("c");
        assertTrue(t.isComplete());
        assertTrue(t.current().isEmpty());
        assertEquals(List.of("a", "b", "c"), t.keys());
    }

    @Test
    void rejectsEmpty() {
        assertThrows(IllegalArgumentException.class, TaskList::new);
    }

    @Test
    void onlyFlightRemainsUnimplemented() {
        for (TutorialStage s : TutorialStage.values()) {
            assertEquals(s != TutorialStage.FLIGHT, s.implemented(), s.name());
        }
        OnboardingProgress p = new OnboardingProgress();
        for (TutorialStage s : TutorialStage.values()) if (s.implemented()) p.complete(s);
        assertTrue(p.isFinished());
    }
}
