package com.example

import com.example.data.ai.RouteSummaryPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteSummaryPolicyTest {
    @Test fun driveUsesOnlySuppliedDistanceAndEta() {
        assertEquals("12 km · 18 min", RouteSummaryPolicy.summarize("drive", "12 km", "18 min"))
    }

    @Test fun driveOmitsBlankProviderFields() {
        assertEquals("12 km", RouteSummaryPolicy.summarize("drive", "12 km", " "))
        assertEquals("Live route estimate unavailable", RouteSummaryPolicy.summarize("drive", "", ""))
    }

    @Test fun flightAndTransitNeverReuseDrivingEstimates() {
        assertEquals("Flight estimate unavailable", RouteSummaryPolicy.summarize("flight", "12 km", "18 min"))
        assertEquals("Transit estimate unavailable", RouteSummaryPolicy.summarize("transit", "12 km", "18 min"))
    }

    @Test fun modeMatchingIsWhitespaceAndCaseTolerant() {
        assertEquals("12 km · 18 min", RouteSummaryPolicy.summarize(" DRIVE ", "12 km", "18 min"))
    }

    @Test fun unknownModesDoNotExposeUnrelatedEstimates() {
        assertEquals("Live route estimate unavailable", RouteSummaryPolicy.summarize("cycle", "12 km", "18 min"))
    }
}
