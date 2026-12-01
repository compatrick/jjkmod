package com.jjkmod.client.vr;

import com.jjkmod.JjkMod;
import com.jjkmod.core.input.FingerMath;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputCapabilities;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.input.InputProvider;
import com.jjkmod.core.input.SkeletonManifest;
import com.jjkmod.core.math.Vec3d;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.openvr.VR;
import org.lwjgl.openvr.VRBoneTransform;
import org.lwjgl.openvr.VRInput;
import org.lwjgl.openvr.VRSkeletalSummaryData;
import org.lwjgl.system.MemoryStack;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRBodyPartData;
import org.vivecraft.api.data.VRPose;

import java.nio.IntBuffer;
import java.nio.LongBuffer;

/**
 * Hand and head poses from Vivecraft's public API, plus real finger data read from SteamVR's hand-skeleton actions
 * (added to Vivecraft's manifest by {@code VivecraftManifestMixin}, D-051).
 *
 * <p>Finger tracking is reported only while SteamVR says a hand's skeleton is tracked at least at "Partial" level
 * (capacitive controllers) or "Full" (optical hand tracking / finger-tracking controllers). "Estimated" poses are not
 * real finger data and are ignored. If the skeleton actions are missing (e.g. a custom SteamVR binding without them),
 * the provider reports no finger tracking and the mod stays in controller mode.
 *
 * <p>Only instantiated through {@link VivecraftCompat} on the client when Vivecraft is installed.
 */
public final class VivecraftInputProvider implements InputProvider {
    static {
        JjkMod.clientVrClassesLoaded = true;
    }

    private final VRClientAPI api = VRClientAPI.instance();
    private long leftAction = -1, rightAction = -1;
    private boolean handlesTried;
    private boolean fingerData;
    private int noFingerTicks;
    private final Vec3d[] lastPos = new Vec3d[2];
    private final VRSkeletalSummaryData summary = VRSkeletalSummaryData.calloc();
    private final VRBoneTransform.Buffer bones = VRBoneTransform.calloc(FingerMath.BONE_COUNT);

    @Override
    public String id() {
        return "vivecraft";
    }

    @Override
    public InputCapabilities capabilities() {
        boolean active = api.isVRActive();
        return new InputCapabilities(active, active && fingerData, active, true);
    }

    @Override
    public InputFrame poll(long tick) {
        if (!api.isVRActive()) {
            fingerData = false;
            return new InputFrame(tick, Vec3d.ZERO, 0, HandFrame.UNTRACKED, HandFrame.UNTRACKED);
        }
        VRPose pose = api.getLatestRoomPose();
        if (pose == null) return new InputFrame(tick, Vec3d.ZERO, 0, HandFrame.UNTRACKED, HandFrame.UNTRACKED);
        VRBodyPartData head = pose.getHead();
        boolean leftHanded = pose.isLeftHanded();
        VRBodyPartData main = pose.getBodyPartData(VRBodyPart.MAIN_HAND);
        VRBodyPartData off = pose.getBodyPartData(VRBodyPart.OFF_HAND);
        VRBodyPartData leftData = leftHanded ? main : off;
        VRBodyPartData rightData = leftHanded ? off : main;

        ensureHandles();
        HandFrame left = hand(leftData, HandSide.LEFT, leftAction);
        HandFrame right = hand(rightData, HandSide.RIGHT, rightAction);
        boolean anyFingers = left.confidence() > 0 || right.confidence() > 0;
        // Debounce: brief dropouts don't flip the whole input mode back and forth.
        noFingerTicks = anyFingers ? 0 : noFingerTicks + 1;
        fingerData = anyFingers || (fingerData && noFingerTicks < 40);
        return new InputFrame(tick, head == null ? Vec3d.ZERO : vec(head.getPos()), head == null ? 0 : head.getYaw(), left, right);
    }

    private void ensureHandles() {
        if (handlesTried) return;
        handlesTried = true;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer h = stack.mallocLong(1);
            if (VRInput.VRInput_GetActionHandle(SkeletonManifest.LEFT_ACTION, h) == VR.EVRInputError_VRInputError_None) leftAction = h.get(0);
            if (VRInput.VRInput_GetActionHandle(SkeletonManifest.RIGHT_ACTION, h) == VR.EVRInputError_VRInputError_None) rightAction = h.get(0);
        } catch (Throwable t) {
            JjkMod.LOGGER.warn("Jujutsu VR: SteamVR skeleton actions unavailable ({}); finger tracking off", t.toString());
        }
        JjkMod.LOGGER.info("Jujutsu VR: hand skeleton actions {}", leftAction > 0 || rightAction > 0 ? "found" : "not found");
    }

    private HandFrame hand(VRBodyPartData d, HandSide side, long action) {
        if (d == null) return HandFrame.UNTRACKED;
        Vec3d pos = vec(d.getPos());
        int i = side.ordinal();
        Vec3d vel = lastPos[i] == null ? Vec3d.ZERO : pos.sub(lastPos[i]).scale(20); // metres per second
        lastPos[i] = pos;

        // Palm normal: the controller/hand's local X axis rotated into the room (palms face inward: -X right, +X left).
        Quaternionf q = new Quaternionf(d.getRotation());
        Vector3f n = q.transform(new Vector3f(side == HandSide.RIGHT ? -1 : 1, 0, 0));
        HandFrame.Builder b = HandFrame.builder().position(pos).velocity(vel).palmNormal(new Vec3d(n.x, n.y, n.z));

        double confidence = 0;
        if (action > 0) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer level = stack.mallocInt(1);
                if (VRInput.VRInput_GetSkeletalTrackingLevel(action, level) == VR.EVRInputError_VRInputError_None) {
                    confidence = FingerMath.confidence(level.get(0));
                }
                if (confidence > 0 && VRInput.VRInput_GetSkeletalSummaryData(action, VR.EVRSummaryType_VRSummaryType_FromDevice, summary)
                        == VR.EVRInputError_VRInputError_None) {
                    float[] raw = new float[5];
                    for (int f = 0; f < 5; f++) raw[f] = summary.flFingerCurl(f);
                    double[] curls = FingerMath.curls(raw);
                    for (int f = 0; f < 5; f++) b.curl(com.jjkmod.core.input.Finger.values()[f], curls[f]);
                    if (VRInput.VRInput_GetSkeletalBoneData(action, VR.EVRSkeletalTransformSpace_VRSkeletalTransformSpace_Model,
                            VR.EVRSkeletalMotionRange_VRSkeletalMotionRange_WithoutController, bones) == VR.EVRInputError_VRInputError_None) {
                        Vec3d[] p = new Vec3d[FingerMath.BONE_COUNT];
                        for (int k = 0; k < FingerMath.BONE_COUNT; k++) {
                            var v = bones.get(k).position$();
                            p[k] = new Vec3d(v.v(0), v.v(1), v.v(2));
                        }
                        double[] pinch = FingerMath.pinches(p);
                        for (int f = 0; f < 4; f++) b.pinch(com.jjkmod.core.input.Finger.PINCHABLE[f], pinch[f]);
                    }
                } else {
                    confidence = 0;
                }
            } catch (Throwable t) {
                confidence = 0;
            }
        }
        return b.confidence(confidence).build();
    }

    private static Vec3d vec(Vec3 v) {
        return new Vec3d(v.x, v.y, v.z);
    }
}
