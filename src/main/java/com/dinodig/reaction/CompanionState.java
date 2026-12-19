package com.dinodig.reaction;

import java.util.Optional;

/** What the companion should be showing right now. */
public record CompanionState(Posture posture, Optional<ActiveReaction> reaction) {
}
