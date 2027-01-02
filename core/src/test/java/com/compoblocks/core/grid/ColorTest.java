package com.compoblocks.core.grid;

import org.junit.jupiter.api.Test;

class ColorTest {
    @Test void contactsAndSourceIdentity() { ColorChecks.joints(); }
    @Test void sideAndHeadOnPickup() { ColorChecks.pickup(); }
    @Test void coordinatedLaunchAndIndependentStops() { ColorChecks.parallel(); }
    @Test void perpendicularAndOppositeMovement() { ColorChecks.collision(); }
    @Test void partialSupportAndMagneticComponents() { ColorChecks.supportAndFields(); }
}
