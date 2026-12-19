package com.dinodig.reaction;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class ReactionEngineTest {

    private AtomicLong now;
    private ReactionEngine engine;

    @BeforeEach
    void setUp() {
        now = new AtomicLong(1_000_000);
        engine = new ReactionEngine(now::get);
    }

    private ActivityEvent ev(ActivityKind k, String label) {
        return ActivityEvent.of(k, label, now.get());
    }

    @Test
    void eachKindMapsToItsOwnDistinctReaction() {
        assertEquals(Reaction.SNIFF_FILE, ReactionPolicy.forKind(ActivityKind.FILE_OPENED));
        assertEquals(Reaction.FILE_CLOSE_NOD, ReactionPolicy.forKind(ActivityKind.FILE_CLOSED));
        assertEquals(Reaction.HEAD_TURN, ReactionPolicy.forKind(ActivityKind.FOLDER_OPENED));
        assertEquals(Reaction.INVESTIGATE, ReactionPolicy.forKind(ActivityKind.FOLDER_ENTERED_CHILD));
        assertEquals(Reaction.DIG, ReactionPolicy.forKind(ActivityKind.FOLDER_DEEP_DIVE));
        assertEquals(Reaction.LOOK_UP, ReactionPolicy.forKind(ActivityKind.TAB_OPENED));
        assertEquals(Reaction.GLANCE_AT_APP, ReactionPolicy.forKind(ActivityKind.APP_SWITCHED));
    }

    @Test
    void reactionStartsAndReturnsToIdleWhenFinished() {
        var started = engine.offer(ev(ActivityKind.FILE_OPENED, "a"));
        assertTrue(started.isPresent());
        assertTrue(engine.state().reaction().isPresent());
        now.addAndGet(Reaction.SNIFF_FILE.durationMillis());
        assertTrue(engine.state().reaction().isEmpty());
        assertEquals(Posture.AWAKE, engine.state().posture());
    }

    @Test
    void duplicateEventsWithinWindowAreFiltered() {
        assertTrue(engine.offer(ev(ActivityKind.FOLDER_OPENED, "docs")).isPresent());
        now.addAndGet(200);
        assertTrue(engine.offer(ev(ActivityKind.FOLDER_OPENED, "docs")).isEmpty());
    }

    @Test
    void cooldownBlocksRepeatOfSameReaction() {
        engine.offer(ev(ActivityKind.FILE_OPENED, "a"));
        now.addAndGet(Reaction.SNIFF_FILE.durationMillis() + 100); // finished, still cooling down
        assertTrue(engine.offer(ev(ActivityKind.FILE_OPENED, "b")).isEmpty());
        now.addAndGet(Reaction.SNIFF_FILE.cooldownMillis());
        assertTrue(engine.offer(ev(ActivityKind.FILE_OPENED, "c")).isPresent());
    }

    @Test
    void higherPriorityInterruptsLowerButNotViceVersa() {
        engine.offer(ev(ActivityKind.APP_SWITCHED, "chrome.exe"));
        now.addAndGet(50);
        var dig = engine.offer(ev(ActivityKind.FOLDER_DEEP_DIVE, "x"));
        assertTrue(dig.isPresent());
        assertEquals(Reaction.DIG, engine.state().reaction().get().reaction());

        now.addAndGet(50);
        assertTrue(engine.offer(ev(ActivityKind.APP_SWITCHED, "code.exe")).isEmpty());
        assertEquals(Reaction.DIG, engine.state().reaction().get().reaction());
    }

    @Test
    void equalPriorityDoesNotInterruptRunningReaction() {
        engine.offer(ev(ActivityKind.FILE_OPENED, "a"));          // priority 3
        now.addAndGet(100);
        assertTrue(engine.offer(ev(ActivityKind.TAB_OPENED, "")).isEmpty()); // priority 3
    }

    @Test
    void burstOfDistinctLowPriorityReactionsIsRateLimited() {
        // Eight different reactions, 1.5s apart: none is blocked by its own
        // cooldown or by a still-running reaction, so only the burst guard acts.
        ActivityKind[] kinds = {
                ActivityKind.FOLDER_OPENED, ActivityKind.TAB_SWITCHED,
                ActivityKind.FOLDER_RETURNED_PARENT, ActivityKind.TAB_CLOSED,
                ActivityKind.APP_SWITCHED, ActivityKind.FILE_CLOSED,
                ActivityKind.TAB_LINK_OPENED, ActivityKind.TAB_OPENED};
        boolean[] accepted = new boolean[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            accepted[i] = engine.offer(ev(kinds[i], "n" + i)).isPresent();
            now.addAndGet(1500);
        }
        // first five pass, the 6th and 7th exceed 5-per-10s, the 8th is allowed
        // again once the oldest start has left the window
        assertArrayEquals(new boolean[]{true, true, true, true, true, false, false, true}, accepted);
    }

    @Test
    void digIsExemptFromTheBurstLimit() {
        ActivityKind[] fillers = {
                ActivityKind.FOLDER_OPENED, ActivityKind.TAB_SWITCHED,
                ActivityKind.FOLDER_RETURNED_PARENT, ActivityKind.TAB_CLOSED,
                ActivityKind.APP_SWITCHED};
        for (int i = 0; i < fillers.length; i++) {
            assertTrue(engine.offer(ev(fillers[i], "f" + i)).isPresent());
            now.addAndGet(1500);
        }
        // burst window is now saturated: another low-priority reaction is refused...
        assertTrue(engine.offer(ev(ActivityKind.FILE_CLOSED, "late")).isEmpty());
        // ...but the high-priority dig still plays
        assertTrue(engine.offer(ev(ActivityKind.FOLDER_DEEP_DIVE, "deep")).isPresent());
    }

    @Test
    void sitsThenSleepsWhenIdleAndWakesOnActivity() {
        engine.reportIdle(10);
        assertEquals(Posture.AWAKE, engine.state().posture());
        engine.reportIdle(45);
        assertEquals(Posture.SITTING, engine.state().posture());
        engine.reportIdle(300);
        assertEquals(Posture.SLEEPING, engine.state().posture());

        var woke = engine.offer(ev(ActivityKind.FILE_OPENED, "a"));
        assertEquals(Reaction.WAKE_UP, woke.get().reaction());
        assertEquals(Posture.AWAKE, engine.state().posture());
    }

    @Test
    void wakesWhenInputResumesEvenWithoutAnEvent() {
        engine.reportIdle(300);
        var woke = engine.reportIdle(1);
        assertTrue(woke.isPresent());
        assertEquals(Reaction.WAKE_UP, woke.get().reaction());
    }

    @Test
    void sittingDinosaurStandsWithoutWakeAnimation() {
        engine.reportIdle(45);
        assertTrue(engine.reportIdle(0).isEmpty());
        assertEquals(Posture.AWAKE, engine.state().posture());
    }

    @Test
    void progressRunsFromZeroToOne() {
        var r = engine.offer(ev(ActivityKind.FILE_OPENED, "a")).get();
        assertEquals(0.0, r.progress(r.startedAtMillis()), 1e-9);
        assertEquals(0.5, r.progress(r.startedAtMillis() + r.reaction().durationMillis() / 2), 1e-9);
        assertEquals(1.0, r.progress(r.endsAtMillis() + 5000), 1e-9);
    }
}
