package com.jjkmod.core.input;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InputModeSelectorTest {
    static final InputCapabilities VIVECRAFT_NO_FINGERS = new InputCapabilities(true, false, true, true);
    static final InputCapabilities FULL = new InputCapabilities(true, true, true, true);
    static final InputCapabilities OPTICAL_ONLY = new InputCapabilities(true, true, false, true);

    @Test
    void desktopWhenNoVr() {
        assertEquals(InputMode.DESKTOP, new InputModeSelector().update(InputCapabilities.DESKTOP, false));
    }

    @Test
    void controllersWhenVivecraftHasNoFingerData() {
        assertEquals(InputMode.VR_CONTROLLERS, new InputModeSelector().update(VIVECRAFT_NO_FINGERS, true));
    }

    @Test
    void handTrackingWhenFingersAvailable() {
        assertEquals(InputMode.HAND_TRACKING, new InputModeSelector().update(FULL, true));
    }

    @Test
    void fallsBackToControllersAfterSustainedTrackingFailureAndRecovers() {
        InputModeSelector s = new InputModeSelector();
        s.update(FULL, true);
        for (int i = 0; i < InputModeSelector.TRACKING_FAILURE_TICKS - 1; i++) {
            assertEquals(InputMode.HAND_TRACKING, s.update(FULL, false));
        }
        assertEquals(InputMode.VR_CONTROLLERS, s.update(FULL, false));
        assertTrue(s.changedLastUpdate());
        assertEquals(InputMode.HAND_TRACKING, s.update(FULL, true));
        assertTrue(s.changedLastUpdate());
        assertFalse(new InputModeSelector().changedLastUpdate());
    }

    @Test
    void opticalWithoutControllersFallsBackToDesktop() {
        InputModeSelector s = new InputModeSelector();
        for (int i = 0; i < InputModeSelector.TRACKING_FAILURE_TICKS; i++) s.update(OPTICAL_ONLY, false);
        assertEquals(InputMode.DESKTOP, s.current());
    }

    @Test
    void preferenceRespectedWhenAvailableOtherwiseBestAvailable() {
        InputModeSelector s = new InputModeSelector();
        s.setPreference(InputModeSelector.Preference.VR_CONTROLLERS);
        assertEquals(InputMode.VR_CONTROLLERS, s.update(FULL, true));
        s.setPreference(InputModeSelector.Preference.DESKTOP);
        assertEquals(InputMode.DESKTOP, s.update(FULL, true));
        s.setPreference(InputModeSelector.Preference.HAND_TRACKING);
        assertEquals(InputMode.VR_CONTROLLERS, s.update(VIVECRAFT_NO_FINGERS, true));
    }

    @Test
    void mockProviderReportsCapabilitiesAndFrames() {
        MockInputProvider p = new MockInputProvider(FULL);
        assertEquals("mock", p.id());
        assertEquals(FULL, p.capabilities());
        assertFalse(p.poll(1).left().tracked());
        p.setLeft(HandFrame.builder().build());
        assertTrue(p.poll(2).left().tracked());
        assertEquals(2, p.poll(2).tick());
    }
}
