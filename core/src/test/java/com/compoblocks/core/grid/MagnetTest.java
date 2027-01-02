package com.compoblocks.core.grid;

import org.junit.jupiter.api.Test;

class MagnetTest {
    @Test void simultaneousSourcesAndEquilibrium() { MagnetChecks.mutual(); }
    @Test void movingMagnetIsOnlyAReceiver() { MagnetChecks.capture(); }
    @Test void rangeWallsAndLossOfContact() { MagnetChecks.rangeAndOcclusion(); }
    @Test void compensationAndTakeover() { MagnetChecks.crossing(); }
    @Test void instantSetupAndUndo() { MagnetChecks.editor(); }
}
