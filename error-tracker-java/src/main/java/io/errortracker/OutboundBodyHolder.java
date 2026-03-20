package io.errortracker;

class OutboundBodyHolder {

    private static final ThreadLocal<String> HOLDER = new ThreadLocal<>();

    static void set(String body) {
        HOLDER.set(body);
    }

    static String get() {
        return HOLDER.get();
    }

    static void clear() {
        HOLDER.remove();
    }
}
