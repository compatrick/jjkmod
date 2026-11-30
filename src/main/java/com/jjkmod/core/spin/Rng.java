package com.jjkmod.core.spin;

import java.util.SplittableRandom;

/** Random source for spins: injectable so pity behaviour can be tested deterministically. */
@FunctionalInterface
public interface Rng {
    /** Uniform value in [0, 1). */
    double nextDouble();

    static Rng seeded(long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        return r::nextDouble;
    }

    static Rng secure() {
        SplittableRandom r = new SplittableRandom(new java.security.SecureRandom().nextLong());
        return r::nextDouble;
    }
}
