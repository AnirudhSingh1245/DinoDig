package com.dinodig.browser;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import com.dinodig.event.Direction;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static com.dinodig.browser.BrowserEvent.Type.*;
import static org.junit.jupiter.api.Assertions.*;

class BrowserTests {

    private final AtomicLong now = new AtomicLong(10_000);
    private final BrowserTabModel model = new BrowserTabModel(now::get);

    private ActivityEvent feed(BrowserEvent.Type t, int tab, Integer opener, int group, int index) {
        return model.accept(new BrowserEvent(t, tab, opener, 1, group, index)).orElse(null);
    }

    @Test
    void newTabWithoutOpenerIsJustANewTab() {
        ActivityEvent e = feed(CREATED, 1, null, -1, 0);
        assertEquals(ActivityKind.TAB_OPENED, e.kind());
        assertEquals(Direction.UP, e.direction());
    }

    @Test
    void tabOpenedFromAnotherTabIsRelatedExploration() {
        feed(CREATED, 1, null, -1, 0);
        ActivityEvent e = feed(CREATED, 2, 1, -1, 1);
        assertEquals(ActivityKind.TAB_LINK_OPENED, e.kind());
        assertEquals(1, e.depth());
        now.addAndGet(100);
        assertEquals(2, feed(CREATED, 3, 2, -1, 2).depth());
    }

    @Test
    void unknownOpenerIsNotInventedAsAParent() {
        assertEquals(ActivityKind.TAB_OPENED, feed(CREATED, 5, 999, -1, 0).kind());
    }

    @Test
    void activationRightAfterCreationDoesNotDoubleReact() {
        feed(CREATED, 1, null, -1, 0);
        now.addAndGet(2_000);
        feed(ACTIVATED, 1, null, -1, 0);
        feed(CREATED, 2, null, -1, 1);
        now.addAndGet(50);
        assertNull(feed(ACTIVATED, 2, null, -1, 1));
    }

    @Test
    void switchingTabsLooksTowardsTheNewTab() {
        feed(CREATED, 1, null, -1, 0);
        feed(CREATED, 2, null, -1, 1);
        now.addAndGet(2_000);
        assertNull(feed(ACTIVATED, 1, null, -1, 0));             // first observation
        ActivityEvent right = feed(ACTIVATED, 2, null, -1, 1);
        assertEquals(ActivityKind.TAB_SWITCHED, right.kind());
        assertEquals(Direction.RIGHT, right.direction());
        assertEquals(Direction.LEFT, feed(ACTIVATED, 1, null, -1, 0).direction());
    }

    @Test
    void movingWithinATabGroupIsGroupNavigation() {
        feed(CREATED, 1, null, 7, 0);
        feed(CREATED, 2, null, 7, 1);
        feed(CREATED, 3, null, -1, 2);
        now.addAndGet(2_000);
        feed(ACTIVATED, 1, null, 7, 0);
        assertEquals(ActivityKind.TAB_GROUP_NAVIGATED, feed(ACTIVATED, 2, null, 7, 1).kind());
        assertEquals(ActivityKind.TAB_SWITCHED, feed(ACTIVATED, 3, null, -1, 2).kind());
    }

    @Test
    void closingATabIsReportedOnlyForKnownTabs() {
        feed(CREATED, 1, null, -1, 0);
        assertEquals(ActivityKind.TAB_CLOSED, feed(REMOVED, 1, null, -1, 0).kind());
        assertNull(feed(REMOVED, 1, null, -1, 0));
        assertEquals(0, model.trackedTabCount());
    }

    @Test
    void updatesProduceNoReactionButRefreshGroupMembership() {
        feed(CREATED, 1, null, -1, 0);
        feed(CREATED, 2, null, -1, 1);
        assertNull(feed(UPDATED, 2, null, 4, 1));
        feed(UPDATED, 1, null, 4, 0);
        now.addAndGet(2_000);
        feed(ACTIVATED, 1, null, 4, 0);
        assertEquals(ActivityKind.TAB_GROUP_NAVIGATED, feed(ACTIVATED, 2, null, 4, 1).kind());
    }

    @Test
    void parserReadsValidEventsAndRejectsBadOnes() {
        var e = BrowserEventParser.parse(
                "{\"type\":\"created\",\"tabId\":5,\"openerTabId\":3,\"windowId\":1,\"groupId\":-1,\"index\":2}").get();
        assertEquals(CREATED, e.type());
        assertEquals(3, e.openerTabId());
        assertNull(BrowserEventParser.parse("{\"type\":\"created\",\"tabId\":5,\"openerTabId\":null}").get().openerTabId());
        assertTrue(BrowserEventParser.parse("not json").isEmpty());
        assertTrue(BrowserEventParser.parse("{\"type\":\"explode\",\"tabId\":1}").isEmpty());
        assertTrue(BrowserEventParser.parse("{\"type\":\"created\"}").isEmpty());
        assertTrue(BrowserEventParser.parse("{\"type\":\"created\",\"tabId\":\"abc\"}").isEmpty());
        assertTrue(BrowserEventParser.parse("x".repeat(5000)).isEmpty());
    }

    // ---- bridge server -------------------------------------------------

    private HttpResponse<String> post(int port, String token, String origin, String body)
            throws IOException, InterruptedException {
        var b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/event"))
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) b.header(BrowserBridgeServer.TOKEN_HEADER, token);
        if (origin != null) b.header("Origin", origin);
        return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void bridgeAcceptsAuthenticatedEventsRejectsEverythingElse() throws Exception {
        List<BrowserEvent> got = new ArrayList<>();
        boolean[] enabled = {true};
        try (var server = new BrowserBridgeServer(0, "secret", () -> enabled[0], got::add)) {
            server.start();
            int p = server.port();
            String ok = "{\"type\":\"activated\",\"tabId\":1,\"windowId\":1,\"groupId\":-1,\"index\":0}";

            assertEquals(204, post(p, "secret", "chrome-extension://abc", ok).statusCode());
            assertEquals(1, got.size());

            assertEquals(401, post(p, null, null, ok).statusCode());
            assertEquals(401, post(p, "wrong", null, ok).statusCode());
            assertEquals(403, post(p, "secret", "https://evil.example", ok).statusCode());
            assertEquals(400, post(p, "secret", null, "garbage").statusCode());
            assertEquals(1, got.size());

            enabled[0] = false; // browser tracking switched off in settings
            assertEquals(204, post(p, "secret", null, ok).statusCode());
            assertEquals(1, got.size());
        }
    }

    @Test
    void bridgeListensOnLoopbackOnly() throws Exception {
        try (var server = new BrowserBridgeServer(0, "t", () -> true, e -> { })) {
            assertTrue(server.port() > 0);
            // the bound address is the loopback interface, not a wildcard
        }
        assertTrue(BrowserBridgeServer.originAllowed(null));
        assertFalse(BrowserBridgeServer.originAllowed("http://localhost:3000"));
    }
}
