package com.jjkmod.client;

import com.jjkmod.network.Payloads;

/** Latest challenge status from the server (Toji, 200% Purple charge, Mahoraga). Display only. */
public final class ClientChallenge {
    private ClientChallenge() {}

    private static String kind = "none";
    private static String stage = "";
    private static int a, b;
    private static long receivedAt;
    private static long awakeningAt = -1;

    public static void update(Payloads.ChallengeStatus s) {
        if ("toji".equals(s.kind()) && "AWAKENING".equals(s.stage()) && !"AWAKENING".equals(stage)) awakeningAt = System.currentTimeMillis();
        kind = s.kind();
        stage = s.stage();
        a = s.a();
        b = s.b();
        receivedAt = System.currentTimeMillis();
    }

    public static void clear() {
        kind = "none";
        stage = "";
        awakeningAt = -1;
    }

    public static boolean is(String k) {
        return k.equals(kind) && System.currentTimeMillis() - receivedAt < 5000;
    }

    public static String kind() { return kind; }
    public static String stage() { return stage; }
    public static int a() { return a; }
    public static int b() { return b; }

    /** Milliseconds since the awakening cinematic started, or -1. */
    public static long sinceAwakening() {
        return awakeningAt < 0 ? -1 : System.currentTimeMillis() - awakeningAt;
    }
}
