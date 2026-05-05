package io.errly;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

public final class ErrorCaptureDeduplicator {

    private static final ThreadLocal<Deque<WeakReference<Throwable>>> CAPTURED_THROWABLES =
        ThreadLocal.withInitial(ArrayDeque::new);

    private ErrorCaptureDeduplicator() {
    }

    public static void markCaptured(Throwable throwable) {
        cleanupStaleReferences(CAPTURED_THROWABLES.get());
        CAPTURED_THROWABLES.get().addLast(new WeakReference<>(throwable));
    }

    public static boolean isCaptured(Throwable throwable) {
        Deque<WeakReference<Throwable>> captured = CAPTURED_THROWABLES.get();
        cleanupStaleReferences(captured);

        Iterator<WeakReference<Throwable>> iterator = captured.iterator();
        while (iterator.hasNext()) {
            Throwable candidate = iterator.next().get();
            if (candidate == throwable) {
                return true;
            }
        }

        clearIfEmpty(captured);
        return false;
    }

    private static void cleanupStaleReferences(Deque<WeakReference<Throwable>> captured) {
        Iterator<WeakReference<Throwable>> iterator = captured.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().get() == null) {
                iterator.remove();
            }
        }
        clearIfEmpty(captured);
    }

    private static void clearIfEmpty(Deque<WeakReference<Throwable>> captured) {
        if (captured.isEmpty()) {
            CAPTURED_THROWABLES.remove();
        }
    }
}
