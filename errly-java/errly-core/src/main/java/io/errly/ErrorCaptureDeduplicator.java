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
        Deque<WeakReference<Throwable>> captured = CAPTURED_THROWABLES.get();
        cleanupStaleReferences(captured);

        Throwable current = throwable;
        while (current != null) {
            if (!containsSameInstance(captured, current)) {
                captured.addLast(new WeakReference<>(current));
            }
            current = current.getCause();
        }
    }

    public static boolean isCaptured(Throwable throwable) {
        Deque<WeakReference<Throwable>> captured = CAPTURED_THROWABLES.get();
        cleanupStaleReferences(captured);

        if (containsSameInstance(captured, throwable)) {
            return true;
        }

        clearIfEmpty(captured);
        return false;
    }

    private static boolean containsSameInstance(Deque<WeakReference<Throwable>> captured, Throwable throwable) {
        Iterator<WeakReference<Throwable>> iterator = captured.iterator();
        while (iterator.hasNext()) {
            Throwable candidate = iterator.next().get();
            if (candidate == throwable) {
                return true;
            }
        }
        return false;
    }

    private static void cleanupStaleReferences(Deque<WeakReference<Throwable>> captured) {
        Iterator<WeakReference<Throwable>> iterator = captured.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().get() == null) {
                iterator.remove();
            }
        }
    }

    private static void clearIfEmpty(Deque<WeakReference<Throwable>> captured) {
        if (captured.isEmpty()) {
            CAPTURED_THROWABLES.remove();
        }
    }
}
