package com.jjkmod.core.input;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Adds SteamVR hand-skeleton actions to Vivecraft's generated action manifest and default bindings, so SteamVR
 * delivers per-finger data to the game (fixes "hand gestures don't work", DECISIONS D-051).
 *
 * <p>Vivecraft regenerates {@code openvr/input/action_manifest.json} and the {@code *_defaults.json} bindings on every
 * launch and declares only pose actions. This patch runs just before Vivecraft hands the manifest to SteamVR.
 * Idempotent: patching twice changes nothing.
 */
public final class SkeletonManifest {
    private SkeletonManifest() {}

    public static final String LEFT_ACTION = "/actions/global/in/jjkmod_lefthandskeleton";
    public static final String RIGHT_ACTION = "/actions/global/in/jjkmod_righthandskeleton";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Adds the two skeleton actions. Returns true if anything changed. */
    public static boolean patchManifest(JsonObject manifest) {
        JsonArray actions = manifest.has("actions") ? manifest.getAsJsonArray("actions") : new JsonArray();
        if (!manifest.has("actions")) manifest.add("actions", actions);
        boolean changed = false;
        changed |= addAction(actions, LEFT_ACTION, "/skeleton/hand/left");
        changed |= addAction(actions, RIGHT_ACTION, "/skeleton/hand/right");
        if (changed && manifest.has("localization") && manifest.get("localization").isJsonArray()) {
            for (JsonElement loc : manifest.getAsJsonArray("localization")) {
                if (loc.isJsonObject()) {
                    loc.getAsJsonObject().addProperty(LEFT_ACTION, "Jujutsu VR: left hand skeleton");
                    loc.getAsJsonObject().addProperty(RIGHT_ACTION, "Jujutsu VR: right hand skeleton");
                }
            }
        }
        return changed;
    }

    private static boolean addAction(JsonArray actions, String name, String skeleton) {
        for (JsonElement e : actions) {
            if (e.isJsonObject() && name.equals(str(e.getAsJsonObject(), "name"))) return false;
        }
        JsonObject a = new JsonObject();
        a.addProperty("name", name);
        a.addProperty("type", "skeleton");
        a.addProperty("skeleton", skeleton);
        a.addProperty("requirement", "optional");
        actions.add(a);
        return true;
    }

    /** Binds the skeleton actions in one controller binding file. Returns true if anything changed. */
    public static boolean patchBinding(JsonObject binding) {
        JsonObject bindings = binding.has("bindings") ? binding.getAsJsonObject("bindings") : new JsonObject();
        if (!binding.has("bindings")) binding.add("bindings", bindings);
        JsonObject global = bindings.has("/actions/global") ? bindings.getAsJsonObject("/actions/global") : new JsonObject();
        if (!bindings.has("/actions/global")) bindings.add("/actions/global", global);
        JsonArray skel = global.has("skeleton") ? global.getAsJsonArray("skeleton") : new JsonArray();
        if (!global.has("skeleton")) global.add("skeleton", skel);
        boolean changed = false;
        changed |= addSkeletonBinding(skel, LEFT_ACTION, "/user/hand/left/input/skeleton/left");
        changed |= addSkeletonBinding(skel, RIGHT_ACTION, "/user/hand/right/input/skeleton/right");
        return changed;
    }

    private static boolean addSkeletonBinding(JsonArray skel, String output, String path) {
        for (JsonElement e : skel) {
            if (e.isJsonObject() && output.equals(str(e.getAsJsonObject(), "output"))) return false;
        }
        JsonObject b = new JsonObject();
        b.addProperty("output", output);
        b.addProperty("path", path);
        skel.add(b);
        return true;
    }

    /**
     * Patches the files Vivecraft wrote into {@code inputDir}. Never throws: on any problem the game keeps running in
     * controller mode, exactly as before.
     *
     * @return number of files changed, or -1 if the manifest was missing/unreadable
     */
    public static int patchDirectory(Path inputDir) {
        Path manifest = inputDir.resolve("action_manifest.json");
        if (!Files.isRegularFile(manifest)) return -1;
        int changed = 0;
        try {
            JsonObject m = JsonParser.parseString(Files.readString(manifest, StandardCharsets.UTF_8)).getAsJsonObject();
            if (patchManifest(m)) {
                Files.writeString(manifest, GSON.toJson(m), StandardCharsets.UTF_8);
                changed++;
            }
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(inputDir, "*_defaults*.json")) {
                for (Path f : ds) {
                    if (f.getFileName().toString().startsWith("tracker")) continue; // trackers have no hands
                    JsonObject b = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
                    if (patchBinding(b)) {
                        Files.writeString(f, GSON.toJson(b), StandardCharsets.UTF_8);
                        changed++;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            return -1;
        }
        return changed;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }
}
