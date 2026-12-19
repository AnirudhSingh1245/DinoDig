package com.dinodig.event;

/** Every kind of real computer activity DinoDig can react to. */
public enum ActivityKind {
    APP_SWITCHED,
    FILE_OPENED,
    FILE_CLOSED,
    FOLDER_OPENED,
    FOLDER_ENTERED_CHILD,
    FOLDER_RETURNED_PARENT,
    FOLDER_DEEP_DIVE,
    TAB_OPENED,
    TAB_SWITCHED,
    TAB_LINK_OPENED,
    TAB_GROUP_NAVIGATED,
    TAB_CLOSED
}
