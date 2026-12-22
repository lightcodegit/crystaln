package com.crystaln.vpn.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for issue #31: in "only selected" mode the selected app's
 * traffic went direct. Root cause: CrystalVpnService disallowed every
 * installed app first and then called addAllowedApplication for the selected
 * ones — VpnService.Builder forbids mixing allowed+disallowed lists
 * (UnsupportedOperationException, silently swallowed), so the allowed list
 * never took effect.
 */
class SplitTunnelPlanTest {

    private val own = "com.crystaln.vpn"
    private val firefox = "org.mozilla.firefox"

    @Test
    fun onlySelectedUsesAllowedListOnly() {
        val plan = splitTunnelPlan(mode = 2, splitApps = setOf(firefox), ownPackage = own)
        assertEquals(setOf(firefox), plan.allowed)
        assertTrue(plan.disallowed.isEmpty())
        assertFalse(plan.disallowAllInstalled)
    }

    @Test
    fun onlySelectedNeverIncludesOwnPackage() {
        val plan = splitTunnelPlan(mode = 2, splitApps = setOf(firefox, own), ownPackage = own)
        assertEquals(setOf(firefox), plan.allowed)
    }

    @Test
    fun onlySelectedWithEmptySelectionDisallowsEverything() {
        val plan = splitTunnelPlan(mode = 2, splitApps = emptySet(), ownPackage = own)
        assertTrue(plan.allowed.isEmpty())
        assertTrue(plan.disallowAllInstalled)
    }

    @Test
    fun onlySelectedWithOnlyOwnPackageSelectedDisallowsEverything() {
        val plan = splitTunnelPlan(mode = 2, splitApps = setOf(own), ownPackage = own)
        assertTrue(plan.allowed.isEmpty())
        assertTrue(plan.disallowAllInstalled)
    }

    @Test
    fun excludeUsesDisallowedListOnly() {
        val plan = splitTunnelPlan(mode = 1, splitApps = setOf(firefox), ownPackage = own)
        assertTrue(plan.allowed.isEmpty())
        assertEquals(setOf(firefox, own), plan.disallowed)
        assertFalse(plan.disallowAllInstalled)
    }

    @Test
    fun offDisallowsOnlyOwnPackage() {
        val plan = splitTunnelPlan(mode = 0, splitApps = setOf(firefox), ownPackage = own)
        assertTrue(plan.allowed.isEmpty())
        assertEquals(setOf(own), plan.disallowed)
        assertFalse(plan.disallowAllInstalled)
    }

    @Test
    fun builderNeverGetsMixedLists() {
        // VpnService.Builder throws UnsupportedOperationException when both
        // lists are used — the plan must keep them mutually exclusive.
        for (mode in 0..2) {
            for (apps in listOf(emptySet(), setOf(firefox), setOf(own), setOf(firefox, own))) {
                val plan = splitTunnelPlan(mode, apps, own)
                assertFalse(
                    "mode=$mode apps=$apps allowed=${plan.allowed} disallowed=${plan.disallowed}",
                    plan.allowed.isNotEmpty() && plan.disallowed.isNotEmpty(),
                )
            }
        }
    }
}
