package com.dinodig.reaction;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import com.dinodig.event.Direction;
import com.dinodig.privacy.PrivacyFilter;
import com.dinodig.tracking.ApplicationChangeEvent;

import java.util.Optional;

/** Converts the existing foreground-app change into a companion event. */
public final class AppSwitchAdapter {

    private AppSwitchAdapter() { }

    /** Empty if either application is excluded; excluded names are never exposed. */
    public static Optional<ActivityEvent> adapt(ApplicationChangeEvent change, PrivacyFilter filter) {
        if (!filter.allowsApp(change.currentApplication()) || !filter.allowsApp(change.previousApplication())) {
            return Optional.empty();
        }
        return Optional.of(new ActivityEvent(ActivityKind.APP_SWITCHED, Direction.RIGHT,
                change.currentApplication(), 0, change.occurredAt().toEpochMilli()));
    }
}
