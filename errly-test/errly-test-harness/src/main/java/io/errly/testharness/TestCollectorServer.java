package io.errly.testharness;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

public final class TestCollectorServer implements AutoCloseable {

    private final HttpServer server;
    private final List<CapturedEvent> events = new CopyOnWriteArrayList<>();

    private TestCollectorServer(HttpServer server) {
        this.server = server;
    }

    public static TestCollectorServer startRandomPort() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
            TestCollectorServer collector = new TestCollectorServer(server);
            server.createContext("/api/errors", collector::handle);
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            return collector;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void reset() {
        events.clear();
    }

    public int countByMarker(String marker) {
        return (int) events.stream().filter(event -> event.containsMarker(marker)).count();
    }

    public List<CapturedEvent> events() {
        return List.copyOf(events);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body;
        try (InputStream stream = exchange.getRequestBody()) {
            body = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        events.add(new CapturedEvent(body));
        exchange.sendResponseHeaders(202, -1);
        exchange.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
