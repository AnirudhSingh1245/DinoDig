package com.dinodig.reaction;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import com.dinodig.privacy.PrivacyFilter;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Single entry point for every activity source. Applies privacy rules, then
 * drives the reaction engine and any registered listeners (gameplay, storage).
 */
public final class ActivityPipeline {

    private final PrivacyFilter privacy;
    private final ReactionEngine engine;
    private final List<Consumer<ActivityEvent>> listeners = new CopyOnWriteArrayList<>();

    public ActivityPipeline(PrivacyFilter privacy, ReactionEngine engine) {
        this.privacy = privacy;
        this.engine = engine;
    }

    public void addListener(Consumer<ActivityEvent> listener) { listeners.add(listener); }

    /** Returns the reaction started, if any. Listeners only see accepted events. */
    public Optional<ActiveReaction> submit(ActivityEvent event) {
        if (!privacy.collectingEvents() || !sourceAllowed(event.kind())) {
            return Optional.empty();
        }
        listeners.forEach(l -> l.accept(event));
        return engine.offer(event);
    }

    private boolean sourceAllowed(ActivityKind kind) {
        return switch (kind) {
            case FILE_OPENED, FILE_CLOSED -> privacy.allowsFiles();
            case FOLDER_OPENED, FOLDER_ENTERED_CHILD, FOLDER_RETURNED_PARENT, FOLDER_DEEP_DIVE -> privacy.allowsFolder("C:/DinoDig-Privacy-Check");
            case TAB_OPENED, TAB_SWITCHED, TAB_LINK_OPENED, TAB_GROUP_NAVIGATED, TAB_CLOSED -> privacy.allowsBrowser();
            default -> true;
        };
    }

    public ReactionEngine engine() { return engine; }
}
