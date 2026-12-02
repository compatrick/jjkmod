package com.jjkmod.core.input;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jjkmod.core.math.Vec3d;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SkeletonManifestTest {
    /** Shape of the manifest Vivecraft 1.21.11-1.3.15 writes (pose actions only, no skeletons). */
    static final String VIVECRAFT_MANIFEST = """
            { "default_bindings": [ { "controller_type": "oculus_touch", "binding_url": "oculus_defaults.json" } ],
              "actions": [ { "name": "/actions/global/in/lefthand", "type": "pose" },
                           { "name": "/actions/global/in/righthand", "type": "pose" } ],
              "localization": [ { "language_tag": "en_US", "/actions/global/in/lefthand": "Left Hand Pose" } ] }""";
    static final String OCULUS_BINDING = """
            { "controller_type": "oculus_touch",
              "bindings": { "/actions/global": { "poses": [ { "output": "/actions/global/in/lefthand", "path": "/user/hand/left/pose/raw" } ] } } }""";

    @Test
    void manifestGetsSkeletonActionsOnce() {
        JsonObject m = JsonParser.parseString(VIVECRAFT_MANIFEST).getAsJsonObject();
        assertTrue(SkeletonManifest.patchManifest(m));
        String json = m.toString();
        assertTrue(json.contains(SkeletonManifest.LEFT_ACTION));
        assertTrue(json.contains("\"type\":\"skeleton\""));
        assertTrue(json.contains("/skeleton/hand/right"));
        assertTrue(json.contains("/actions/global/in/lefthand"), "existing actions are kept");
        assertFalse(SkeletonManifest.patchManifest(m), "idempotent");
        assertEquals(4, m.getAsJsonArray("actions").size());
    }

    @Test
    void bindingGetsSkeletonPathsOnce() {
        JsonObject b = JsonParser.parseString(OCULUS_BINDING).getAsJsonObject();
        assertTrue(SkeletonManifest.patchBinding(b));
        var skel = b.getAsJsonObject("bindings").getAsJsonObject("/actions/global").getAsJsonArray("skeleton");
        assertEquals(2, skel.size());
        assertTrue(skel.toString().contains("/user/hand/left/input/skeleton/left"));
        assertFalse(SkeletonManifest.patchBinding(b), "idempotent");
        assertNotNull(b.getAsJsonObject("bindings").getAsJsonObject("/actions/global").get("poses"), "existing bindings kept");
    }

    @Test
    void patchesFilesOnDiskAndSkipsTrackers(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("action_manifest.json"), VIVECRAFT_MANIFEST);
        Files.writeString(dir.resolve("oculus_defaults.json"), OCULUS_BINDING);
        Files.writeString(dir.resolve("tracker_defaults.json"), "{ \"bindings\": {} }");
        assertEquals(2, SkeletonManifest.patchDirectory(dir));
        assertEquals(0, SkeletonManifest.patchDirectory(dir), "second launch: nothing to change");
        assertFalse(Files.readString(dir.resolve("tracker_defaults.json")).contains("skeleton"));
        assertTrue(Files.readString(dir.resolve("oculus_defaults.json")).contains(SkeletonManifest.RIGHT_ACTION));
    }

    @Test
    void missingOrBrokenFilesNeverThrow(@TempDir Path dir) throws Exception {
        assertEquals(-1, SkeletonManifest.patchDirectory(dir));
        Files.writeString(dir.resolve("action_manifest.json"), "{ not json");
        assertEquals(-1, SkeletonManifest.patchDirectory(dir));
    }

    @Test
    void pinchAndCurlMath() {
        Vec3d thumb = new Vec3d(0, 0, 0);
        assertEquals(1.0, FingerMath.pinchStrength(thumb, new Vec3d(0.01, 0, 0)), 1e-9);
        assertEquals(0.0, FingerMath.pinchStrength(thumb, new Vec3d(0.08, 0, 0)), 1e-9);
        double mid = FingerMath.pinchStrength(thumb, new Vec3d((FingerMath.PINCH_CLOSED + FingerMath.PINCH_OPEN) / 2, 0, 0));
        assertEquals(0.5, mid, 1e-9);
        Vec3d[] bones = new Vec3d[FingerMath.BONE_COUNT];
        for (int i = 0; i < bones.length; i++) bones[i] = new Vec3d(0.1, 0.1, 0.1);
        bones[FingerMath.THUMB_TIP] = thumb;
        bones[FingerMath.INDEX_TIP] = new Vec3d(0.005, 0, 0);
        double[] p = FingerMath.pinches(bones);
        assertEquals(1.0, p[0], 1e-9);
        assertEquals(0.0, p[1], 1e-9);
        assertArrayEquals(new double[]{0, 1, 0.5, 0.5, 0.5}, FingerMath.curls(new float[]{-1, 2, 0.5f, 0.5f, 0.5f}), 1e-9);
        assertEquals(0.0, FingerMath.confidence(0), "estimated poses are not real finger data");
        assertTrue(FingerMath.confidence(1) >= 0.6 && FingerMath.confidence(2) == 1.0);
    }

    @org.junit.jupiter.api.Test
    void estimatedFingersCountOnlyOnceTheyMove() {
        FingerMath.LiveCheck live = new FingerMath.LiveCheck();
        double[] still = {0.2, 0.2, 0.2, 0.2, 0.2};
        for (int i = 0; i < 100; i++) org.junit.jupiter.api.Assertions.assertFalse(live.update(still), "a frozen skeleton is not real fingers");
        org.junit.jupiter.api.Assertions.assertFalse(live.update(new double[]{0.2, 0.45, 0.2, 0.2, 0.2}), "small jitter isn't enough");
        org.junit.jupiter.api.Assertions.assertTrue(live.update(new double[]{0.2, 0.9, 0.2, 0.2, 0.2}), "a real curl change is");
        org.junit.jupiter.api.Assertions.assertTrue(live.update(still), "stays live");
        // Controller-sensor ("Estimated") fingers are never used for signs (D-070): their confidence stays 0.
        org.junit.jupiter.api.Assertions.assertEquals(0.0, FingerMath.confidence(0));
    }

    @org.junit.jupiter.api.Test
    void headYawFromVrDirectionPointsWhereThePlayerLooks() {
        // Regression (D-076): Vivecraft getYaw() is radians; treating it as degrees broke every zone and palm check.
        for (int deg = 0; deg < 360; deg += 15) {
            double r = Math.toRadians(deg);
            double x = Math.sin(r), z = Math.cos(r); // an arbitrary horizontal look direction
            var f = com.jjkmod.core.math.Vec3d.forwardFromYaw(com.jjkmod.core.math.Vec3d.yawDegreesFromDir(x, z));
            org.junit.jupiter.api.Assertions.assertEquals(x, f.x(), 1e-9, "x at " + deg);
            org.junit.jupiter.api.Assertions.assertEquals(z, f.z(), 1e-9, "z at " + deg);
        }
        // A hand 40 cm in front of a player facing +X (east) is "front", not "none".
        var head = new com.jjkmod.core.math.Vec3d(0, 1.4, 0);
        double yaw = com.jjkmod.core.math.Vec3d.yawDegreesFromDir(1, 0);
        org.junit.jupiter.api.Assertions.assertEquals(com.jjkmod.core.gesture.Zone.FRONT,
                com.jjkmod.core.gesture.BodyZones.classify(new com.jjkmod.core.math.Vec3d(0.4, 1.3, 0), head, yaw, 1.0, 1.0));
    }
}
