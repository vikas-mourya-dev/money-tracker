package com.moneytracker.transaction;

import java.util.function.Supplier;

/**
 * Runs code without transaction events, so budget and large-transaction alerts stay silent. Used when bulk-loading
 * history (guest data import), where alerts about old spending would only be noise.
 */
public final class QuietMode {

    private static final ThreadLocal<Boolean> QUIET = ThreadLocal.withInitial(() -> false);

    private QuietMode() {
    }

    public static <T> T run(Supplier<T> work) {
        boolean before = QUIET.get();
        QUIET.set(true);
        try {
            return work.get();
        } finally {
            QUIET.set(before);
        }
    }

    static boolean isOn() {
        return QUIET.get();
    }
}
