package com.dinodig.reaction;

import com.dinodig.event.ActivityKind;

/** Maps classified activity to the reaction the dinosaur performs. */
public final class ReactionPolicy {

    private ReactionPolicy() { }

    public static Reaction forKind(ActivityKind kind) {
        return switch (kind) {
            case APP_SWITCHED -> Reaction.GLANCE_AT_APP;
            case FILE_OPENED -> Reaction.SNIFF_FILE;
            case FILE_CLOSED -> Reaction.FILE_CLOSE_NOD;
            case FOLDER_OPENED -> Reaction.HEAD_TURN;
            case FOLDER_ENTERED_CHILD -> Reaction.INVESTIGATE;
            case FOLDER_RETURNED_PARENT -> Reaction.LOOK_BACK;
            case FOLDER_DEEP_DIVE -> Reaction.DIG;
            case TAB_OPENED -> Reaction.LOOK_UP;
            case TAB_SWITCHED -> Reaction.TURN_TO_TAB;
            case TAB_LINK_OPENED, TAB_GROUP_NAVIGATED -> Reaction.TAB_EXPLORE;
            case TAB_CLOSED -> Reaction.TAB_CLOSE;
        };
    }
}
