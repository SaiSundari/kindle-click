package com.saisundari.matchakindle;

/** Maps physical phone volume direction to the Kindle page action. */
final class PageTurnMapper {
    enum Action { NEXT, PREVIOUS }

    private PageTurnMapper() { }

    static Action actionForVolumeUp(final boolean volumeUp) {
        return volumeUp ? Action.NEXT : Action.PREVIOUS;
    }
}
