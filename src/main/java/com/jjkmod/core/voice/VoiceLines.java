package com.jjkmod.core.voice;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The voice-line script (spec 19: original voice lines), from {@code assets/jjkmod/voice/lines.json}: who says what,
 * and when. Recordings are optional: a line plays only if its file is installed in the mod (see ServerVoice).
 */
public final class VoiceLines {
    public record Line(String id, String speaker, String text, String when) {}

    private final Map<String, Line> lines;

    public VoiceLines(Map<String, Line> lines) {
        this.lines = Collections.unmodifiableMap(new LinkedHashMap<>(lines));
    }

    private static VoiceLines defaults;

    public static synchronized VoiceLines defaults() {
        if (defaults == null) defaults = load("/assets/jjkmod/voice/lines.json");
        return defaults;
    }

    public static VoiceLines load(String path) {
        try (InputStream in = VoiceLines.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("missing " + path);
            return parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (java.io.IOException e) {
            throw new IllegalStateException("can't read " + path, e);
        }
    }

    public static VoiceLines parse(JsonObject root) {
        Map<String, Line> out = new LinkedHashMap<>();
        for (JsonElement e : root.getAsJsonArray("lines")) {
            JsonObject o = e.getAsJsonObject();
            String id = o.get("id").getAsString();
            if (!id.matches("[a-z0-9_]+")) throw new IllegalArgumentException("bad voice line id: " + id);
            if (out.put(id, new Line(id, o.get("speaker").getAsString(), o.get("text").getAsString(), o.get("when").getAsString())) != null) {
                throw new IllegalArgumentException("duplicate voice line " + id);
            }
        }
        return new VoiceLines(out);
    }

    public Optional<Line> get(String id) {
        return Optional.ofNullable(lines.get(id));
    }

    public Map<String, Line> all() {
        return lines;
    }

    /** The line for a domain: its own (e.g. "domain_malevolent_shrine") if recorded, else the generic call. */
    public static String domainLine(String domainId, java.util.function.Predicate<String> installed) {
        String own = "domain_" + domainId.substring(domainId.indexOf(':') + 1).replace("_vessel", "");
        return installed.test(own) ? own : "domain_expansion";
    }
}
