package com.dinodig.browser;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Loopback-only receiver for the browser extension. */
public final class BrowserBridgeServer implements AutoCloseable {

    public static final int DEFAULT_PORT = 48731;
    public static final String TOKEN_HEADER = "X-DinoDig-Token";

    private final HttpServer server;
    private final String token;

    public BrowserBridgeServer(int port, String token, BooleanSupplier enabled,
                               Consumer<BrowserEvent> sink) throws IOException {
        this.token = token;
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
        server.createContext("/ping", ex -> handle(ex, "GET", enabled, null));
        server.createContext("/event", ex -> handle(ex, "POST", enabled, sink));
        server.setExecutor(null);
    }

    public void start() { server.start(); }
    public int port() { return server.getAddress().getPort(); }
    @Override public void close() { server.stop(0); }

    private void handle(HttpExchange ex, String method, BooleanSupplier enabled,
                        Consumer<BrowserEvent> sink) throws IOException {
        try (ex) {
            if (!method.equals(ex.getRequestMethod())) { reply(ex, 405); return; }
            if (!originAllowed(ex.getRequestHeaders().getFirst("Origin"))) { reply(ex, 403); return; }
            String supplied = ex.getRequestHeaders().getFirst(TOKEN_HEADER);
            if (supplied == null || !MessageDigest.isEqual(
                    supplied.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
                reply(ex, 401); return;
            }
            if (sink == null) { reply(ex, 200); return; }
            if (!enabled.getAsBoolean()) {
                ex.getRequestBody().readNBytes(BrowserEventParser.MAX_BODY_CHARS + 1);
                reply(ex, 204);
                return;
            }
            String body = readBounded(ex.getRequestBody());
            var event = BrowserEventParser.parse(body);
            if (event.isEmpty()) { reply(ex, 400); return; }
            sink.accept(event.get());
            reply(ex, 204);
        }
    }

    static boolean originAllowed(String origin) {
        if (origin == null) return true;
        return validExtensionOrigin(origin, "chrome-extension://")
                || validExtensionOrigin(origin, "moz-extension://");
    }

    private static boolean validExtensionOrigin(String origin, String scheme) {
        return origin.startsWith(scheme) && origin.length() > scheme.length()
                && origin.indexOf('/', scheme.length()) == -1;
    }

    private static String readBounded(InputStream in) throws IOException {
        byte[] b = in.readNBytes(BrowserEventParser.MAX_BODY_CHARS + 1);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static void reply(HttpExchange ex, int code) throws IOException {
        ex.sendResponseHeaders(code, -1);
    }
}
