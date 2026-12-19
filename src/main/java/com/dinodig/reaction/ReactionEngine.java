package com.dinodig.reaction;

import com.dinodig.event.ActivityEvent;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * Decides which reaction the companion plays.
 *
 * <p>Rules: duplicate events are filtered, each reaction has a cooldown, a
 * running reaction is only interrupted by a strictly higher priority, bursts
 * of low-priority reactions are rate limited, and the companion returns to
 * its resting posture when a reaction ends. Long inactivity makes it sit
 * and then sleep; any activity wakes it.
 */
public final class ReactionEngine {

    public static final long SIT_AFTER_IDLE_SECONDS = 30;
    public static final long SLEEP_AFTER_IDLE_SECONDS = 120;

    static final long DUPLICATE_WINDOW_MILLIS = 1500;
    static final long BURST_WINDOW_MILLIS = 10_000;
    static final int BURST_LIMIT = 5;
    static final int BURST_EXEMPT_PRIORITY = 5;

    private final LongSupplier clock;
    private final EnumMap<Reaction, Long> lastStart = new EnumMap<>(Reaction.class);
    private final Map<String, Long> lastAccepted = new HashMap<>();
    private final ArrayDeque<Long> recentStarts = new ArrayDeque<>();

    private ActiveReaction current;
    private Posture posture = Posture.AWAKE;

    public ReactionEngine() {
        this(System::currentTimeMillis);
    }

    public ReactionEngine(LongSupplier clock) {
        this.clock = clock;
    }

    /** Offers an event; returns the reaction started, or empty if dropped. */
    public synchronized Optional<ActiveReaction> offer(ActivityEvent event) {
        long now = clock.getAsLong();
        expire(now);

        boolean wasSleeping = posture == Posture.SLEEPING;
        posture = Posture.AWAKE;

        if (wasSleeping) {
            return Optional.of(start(Reaction.WAKE_UP, event, now));
        }

        Reaction reaction = ReactionPolicy.forKind(event.kind());
        String key = event.kind() + "|" + event.label();

        Long previous = lastAccepted.get(key);
        if (previous != null && now - previous < DUPLICATE_WINDOW_MILLIS) {
            return Optional.empty();
        }

        Long started = lastStart.get(reaction);
        if (started != null && now - started < reaction.cooldownMillis()) {
            return Optional.empty();
        }

        if (current != null && reaction.priority() <= current.reaction().priority()) {
            return Optional.empty();
        }

        if (reaction.priority() < BURST_EXEMPT_PRIORITY) {
            pruneBurst(now);
            if (recentStarts.size() >= BURST_LIMIT) {
                return Optional.empty();
            }
        }

        lastAccepted.put(key, now);
        if (lastAccepted.size() > 64) {
            lastAccepted.values().removeIf(t -> now - t >= DUPLICATE_WINDOW_MILLIS);
        }
        return Optional.of(start(reaction, event, now));
    }

    /** Feeds the current idle time; may start a wake-up reaction. */
    public synchronized Optional<ActiveReaction> reportIdle(long idleSeconds) {
        long now = clock.getAsLong();
        expire(now);

        Posture target = idleSeconds >= SLEEP_AFTER_IDLE_SECONDS ? Posture.SLEEPING
                : idleSeconds >= SIT_AFTER_IDLE_SECONDS ? Posture.SITTING
                : Posture.AWAKE;

        Optional<ActiveReaction> started = Optional.empty();
        if (posture == Posture.SLEEPING && target == Posture.AWAKE) {
            started = Optional.of(start(Reaction.WAKE_UP, null, now));
        }
        posture = target;
        return started;
    }

    public synchronized CompanionState state() {
        expire(clock.getAsLong());
        return new CompanionState(posture, Optional.ofNullable(current));
    }

    private ActiveReaction start(Reaction reaction, ActivityEvent event, long now) {
        ActiveReaction active = new ActiveReaction(
                reaction,
                event == null ? com.dinodig.event.Direction.NONE : event.direction(),
                now,
                now + reaction.durationMillis());
        current = active;
        lastStart.put(reaction, now);
        pruneBurst(now);
        recentStarts.addLast(now);
        return active;
    }

    private void expire(long now) {
        if (current != null && current.isFinished(now)) {
            current = null; // back to resting posture
        }
    }

    private void pruneBurst(long now) {
        while (!recentStarts.isEmpty() && now - recentStarts.peekFirst() >= BURST_WINDOW_MILLIS) {
            recentStarts.removeFirst();
        }
    }
}
