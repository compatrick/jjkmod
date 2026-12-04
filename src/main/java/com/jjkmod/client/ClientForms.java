package com.jjkmod.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every visible player's current form (entity id -> form id), from the server's FormSync messages. Used to draw form
 * models (Full God regalia, Fox Spirit). Cleared on logout because entity ids are per-world.
 */
public final class ClientForms {
    private ClientForms() {}

    private static final Map<Integer, String> FORMS = new ConcurrentHashMap<>();

    public static void set(int entityId, String form) {
        if (form == null || form.isEmpty()) FORMS.remove(entityId);
        else FORMS.put(entityId, form);
    }

    public static String get(int entityId) {
        return FORMS.getOrDefault(entityId, "");
    }

    public static void clear() {
        FORMS.clear();
    }
}
