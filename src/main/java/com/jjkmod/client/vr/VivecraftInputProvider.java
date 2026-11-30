package com.jjkmod.client.vr;

import com.jjkmod.JjkMod;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.InputCapabilities;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.input.InputProvider;
import com.jjkmod.core.math.Vec3d;
import net.minecraft.world.phys.Vec3;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRBodyPartData;
import org.vivecraft.api.data.VRPose;

/**
 * Reads hand/head poses through Vivecraft's public client API (verified against Vivecraft 1.21.11-1.3.15).
 *
 * <p><b>Finger tracking is NOT available:</b> Vivecraft's API exposes only body-part position/rotation, not finger
 * joints, so this provider reports {@code fingerTracking = false}. The mod therefore runs in controller mode under
 * Vivecraft; hand-sign recognition needs a future provider with real finger data (see docs/DECISIONS.md, D-003).
 *
 * <p>Only instantiated through {@link VivecraftCompat} after {@code ModList.isLoaded("vivecraft")}, on the client.
 * Untested on a headset.
 */
public final class VivecraftInputProvider implements InputProvider {
    static {
        JjkMod.clientVrClassesLoaded = true;
    }

    private final VRClientAPI api = VRClientAPI.instance();

    @Override
    public String id() {
        return "vivecraft";
    }

    @Override
    public InputCapabilities capabilities() {
        boolean active = api.isVRActive();
        return new InputCapabilities(active, false, active, true);
    }

    @Override
    public InputFrame poll(long tick) {
        if (!api.isVRActive()) {
            return new InputFrame(tick, Vec3d.ZERO, 0, HandFrame.UNTRACKED, HandFrame.UNTRACKED);
        }
        // Room pose: metres relative to the play space, which is what body calibration needs.
        VRPose pose = api.getLatestRoomPose();
        if (pose == null) {
            return new InputFrame(tick, Vec3d.ZERO, 0, HandFrame.UNTRACKED, HandFrame.UNTRACKED);
        }
        VRBodyPartData head = pose.getHead();
        boolean leftHanded = pose.isLeftHanded();
        // MAIN_HAND is the dominant controller in Vivecraft; map back to physical sides.
        VRBodyPartData main = pose.getBodyPartData(VRBodyPart.MAIN_HAND);
        VRBodyPartData off = pose.getBodyPartData(VRBodyPart.OFF_HAND);
        HandFrame mainF = toHand(main);
        HandFrame offF = toHand(off);
        HandFrame left = leftHanded ? mainF : offF;
        HandFrame right = leftHanded ? offF : mainF;
        return new InputFrame(tick, head == null ? Vec3d.ZERO : vec(head.getPos()),
                head == null ? 0 : head.getYaw(), left, right);
    }

    private static HandFrame toHand(VRBodyPartData d) {
        if (d == null) return HandFrame.UNTRACKED;
        // Position/orientation are real; finger fields are placeholders and capabilities say fingers are unavailable.
        return HandFrame.builder()
                .position(vec(d.getPos()))
                .palmNormal(vec(d.getDir()))
                .confidence(1.0)
                .build();
    }

    private static Vec3d vec(Vec3 v) {
        return new Vec3d(v.x, v.y, v.z);
    }
}
