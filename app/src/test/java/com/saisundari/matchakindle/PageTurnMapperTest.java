package com.saisundari.matchakindle;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class PageTurnMapperTest {
    @Test public void volumeUpAdvances() {
        assertEquals(PageTurnMapper.Action.NEXT, PageTurnMapper.actionForVolumeUp(true));
    }

    @Test public void volumeDownGoesBack() {
        assertEquals(PageTurnMapper.Action.PREVIOUS, PageTurnMapper.actionForVolumeUp(false));
    }
}
