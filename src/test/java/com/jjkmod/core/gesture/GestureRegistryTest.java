package com.jjkmod.core.gesture;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GestureRegistryTest {

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test
    void loadsShippedRegistry() {
        GestureRegistry reg = GestureRegistry.loadDefault();
        assertEquals(15, reg.size());
        for (String id : new String[]{"jjkmod:walk", "jjkmod:turn", "jjkmod:jump", "jjkmod:emergency_menu",
                "jjkmod:focused_recharge", "jjkmod:rct", "jjkmod:simple_domain", "jjkmod:black_flash_prime",
                "jjkmod:reinforcement", "jjkmod:detection", "jjkmod:barrier", "jjkmod:restriction_switch", "jjkmod:finger_extraction"}) {
            assertTrue(reg.get(id).isPresent(), "missing " + id);
        }
    }

    @Test
    void shippedRegistryHasNoConflictingGestures() {
        GestureRegistry reg = GestureRegistry.loadDefault();
        assertEquals(java.util.List.of(), reg.findConflicts());
    }

    @Test
    void everyGestureHasCompleteGuideEntry() {
        // Hand Sign Guide sync rule (spec 2.1): every gesture needs name + gesture, controller and desktop instructions.
        for (GestureDefinition g : GestureRegistry.loadDefault().all()) {
            assertFalse(g.name().isBlank(), g.id() + " name");
            assertNotEquals(g.id(), g.name(), g.id() + " needs a display name");
            assertFalse(g.instructions().isBlank(), g.id() + " instructions");
            assertFalse(g.controllerInstructions().isBlank(), g.id() + " controller instructions");
            assertFalse(g.desktopInstructions().isBlank(), g.id() + " desktop instructions");
        }
    }

    @Test
    void detectsIdenticalGesturesAsConflict() {
        GestureRegistry reg = new GestureRegistry();
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:a\",\"hands\":{\"main\":{\"pinch\":\"index\"}}}")));
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:b\",\"hands\":{\"main\":{\"pinch\":\"index\",\"zone\":\"waist\"}}}")));
        assertEquals(1, reg.findConflicts().size());
    }

    @Test
    void eitherHandGestureConflictsWithOffHandGesture() {
        GestureRegistry reg = new GestureRegistry();
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:a\",\"hands\":{\"either\":{\"fingers\":{\"all\":\"extended\"}}}}")));
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:b\",\"hands\":{\"off\":{\"palm\":\"up\"}}}")));
        assertEquals(1, reg.findConflicts().size());
    }

    @Test
    void exclusiveConstraintsDoNotConflict() {
        GestureRegistry reg = new GestureRegistry();
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:a\",\"hands\":{\"main\":{\"fingers\":{\"pinky\":\"curled\"}}}}")));
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:b\",\"hands\":{\"main\":{\"fingers\":{\"pinky\":\"extended\"}}}}")));
        assertEquals(java.util.List.of(), reg.findConflicts());
    }

    @Test
    void oneHandedSignsCountForEitherHandExceptMovement() {
        // One-handed signs work with either hand (D-072), so a main-hand and an off-hand sign with the same shape conflict...
        GestureRegistry reg = new GestureRegistry();
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:a\",\"category\":\"system\",\"hands\":{\"main\":{\"fingers\":{\"pinky\":\"curled\"}}}}")));
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:c\",\"category\":\"system\",\"hands\":{\"off\":{\"fingers\":{\"pinky\":\"curled\"}}}}")));
        assertEquals(1, reg.findConflicts().size());
        // ...but movement gestures stay bound to their hand role.
        GestureRegistry mov = new GestureRegistry();
        mov.register(GestureRegistry.parse(json("{\"id\":\"t:a\",\"category\":\"movement\",\"hands\":{\"main\":{\"fingers\":{\"pinky\":\"curled\"}}}}")));
        mov.register(GestureRegistry.parse(json("{\"id\":\"t:c\",\"category\":\"movement\",\"hands\":{\"off\":{\"fingers\":{\"pinky\":\"curled\"}}}}")));
        assertTrue(mov.findConflicts().isEmpty());
    }

    @Test
    void allFingersMeansIndexToPinkyNotTheThumb() {
        GestureDefinition g = GestureRegistry.parse(json("{\"id\":\"t:fist\",\"hands\":{\"main\":{\"fingers\":{\"all\":\"curled\"}}}}"));
        assertEquals(com.jjkmod.core.gesture.FingerState.ANY, g.main().finger(com.jjkmod.core.input.Finger.THUMB));
        assertEquals(com.jjkmod.core.gesture.FingerState.CURLED, g.main().finger(com.jjkmod.core.input.Finger.INDEX));
    }

    @Test
    void stillVersusFastMotionDoesNotConflict() {
        GestureRegistry reg = new GestureRegistry();
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:a\",\"hands\":{\"main\":{\"motion\":{\"kind\":\"still\",\"maxSpeed\":0.1}}}}")));
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:b\",\"hands\":{\"main\":{\"motion\":{\"kind\":\"up\",\"minSpeed\":0.5}}}}")));
        assertTrue(reg.findConflicts().isEmpty());
    }

    @Test
    void allFingersDefaultIsOverriddenByExplicitFinger() {
        GestureDefinition g = GestureRegistry.parse(json(
                "{\"id\":\"t:a\",\"hands\":{\"main\":{\"fingers\":{\"pinky\":\"curled\",\"all\":\"extended\"}}}}"));
        assertEquals(FingerState.CURLED, g.main().finger(com.jjkmod.core.input.Finger.PINKY));
        assertEquals(FingerState.EXTENDED, g.main().finger(com.jjkmod.core.input.Finger.INDEX));
    }

    @Test
    void rejectsMalformedDefinitions() {
        assertThrows(GestureFormatException.class, () -> GestureRegistry.parse(json("{\"hands\":{\"main\":{}}}")));
        assertThrows(GestureFormatException.class, () -> GestureRegistry.parse(json("{\"id\":\"t:a\"}")));
        assertThrows(GestureFormatException.class, () -> GestureRegistry.parse(json(
                "{\"id\":\"t:a\",\"hands\":{\"either\":{},\"main\":{}}}")));
        assertThrows(GestureFormatException.class, () -> GestureRegistry.parse(json(
                "{\"id\":\"t:a\",\"hands\":{\"left\":{}}}")));
        assertThrows(GestureFormatException.class, () -> GestureRegistry.parse(json(
                "{\"id\":\"t:a\",\"hands\":{\"main\":{\"motion\":{\"kind\":\"up\"}}}}")));
        assertThrows(GestureFormatException.class, () -> GestureRegistry.parse(json(
                "{\"id\":\"t:a\",\"hands\":{\"main\":{\"pinch\":\"thumb\"}}}")));
        assertThrows(GestureFormatException.class, () -> GestureRegistry.parse(json(
                "{\"id\":\"t:a\",\"holdTicks\":0,\"hands\":{\"main\":{}}}")));
        assertThrows(GestureFormatException.class, () -> GestureRegistry.parse(json(
                "{\"id\":\"t:a\",\"maxHandDistance\":0.2,\"hands\":{\"main\":{}}}")));
        assertThrows(GestureFormatException.class, () -> GestureRegistry.parse(json(
                "{\"id\":\"t:a\",\"hands\":{\"main\":{\"zone\":\"belly\"}}}")));
    }

    @Test
    void rejectsDuplicateAndInvalidIds() {
        GestureRegistry reg = new GestureRegistry();
        reg.register(GestureRegistry.parse(json("{\"id\":\"t:a\",\"hands\":{\"main\":{}}}")));
        assertThrows(GestureFormatException.class,
                () -> reg.register(GestureRegistry.parse(json("{\"id\":\"t:a\",\"hands\":{\"main\":{}}}"))));
        assertThrows(GestureFormatException.class,
                () -> reg.register(GestureRegistry.parse(json("{\"id\":\"NoNamespace\",\"hands\":{\"main\":{}}}"))));
    }
}
