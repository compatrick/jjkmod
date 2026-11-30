package com.jjkmod.core.innate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** The data-driven innate roster (stable namespaced ids, spec section 20). */
public final class InnateRoster {
    public static final String DEFAULT_PATH = "/data/jjkmod/jujutsu/innates.json";
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private static InnateRoster defaultRoster;

    private final Map<String, Innate> byId = new LinkedHashMap<>();

    public InnateRoster(List<Innate> innates) {
        for (Innate i : innates) {
            if (!ID.matcher(i.id()).matches()) throw new IllegalArgumentException("Invalid innate id '" + i.id() + "'");
            if (byId.putIfAbsent(i.id(), i) != null) throw new IllegalArgumentException("Duplicate innate id " + i.id());
            boolean spinGrade = i.grade().spinnable();
            if (spinGrade != (i.unlock() == UnlockMethod.SPIN)) {
                throw new IllegalArgumentException(i.id() + ": grade " + i.grade() + " is incompatible with unlock " + i.unlock());
            }
            if (i.weight() <= 0) throw new IllegalArgumentException(i.id() + ": weight must be > 0");
        }
    }

    /** Shared roster loaded from the bundled data file. */
    public static synchronized InnateRoster defaults() {
        if (defaultRoster == null) defaultRoster = loadFromClasspath(DEFAULT_PATH);
        return defaultRoster;
    }

    public static InnateRoster loadFromClasspath(String path) {
        InputStream in = InnateRoster.class.getResourceAsStream(path);
        if (in == null) throw new IllegalStateException("Missing roster resource " + path);
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(r).getAsJsonObject());
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + path, e);
        }
    }

    public static InnateRoster parse(JsonObject root) {
        List<Innate> list = new ArrayList<>();
        for (JsonElement e : root.getAsJsonArray("innates")) {
            JsonObject o = e.getAsJsonObject();
            String id = o.get("id").getAsString();
            list.add(new Innate(id,
                    o.get("name").getAsString(),
                    Grade.valueOf(o.get("grade").getAsString().toUpperCase(Locale.ROOT)),
                    UnlockMethod.valueOf(o.get("unlock").getAsString().toUpperCase(Locale.ROOT)),
                    o.has("summary") ? o.get("summary").getAsString() : "",
                    o.has("weight") ? o.get("weight").getAsDouble() : 1.0));
        }
        return new InnateRoster(list);
    }

    public Optional<Innate> get(String id) { return Optional.ofNullable(id == null ? null : byId.get(id)); }
    public boolean contains(String id) { return id != null && byId.containsKey(id); }
    public List<Innate> all() { return Collections.unmodifiableList(new ArrayList<>(byId.values())); }
    public int size() { return byId.size(); }

    public List<Innate> ofGrade(Grade g) {
        return byId.values().stream().filter(i -> i.grade() == g).toList();
    }
}
