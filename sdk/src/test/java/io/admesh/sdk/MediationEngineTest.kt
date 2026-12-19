package io.admesh.sdk

import io.admesh.sdk.adapter.BidResult
import io.admesh.sdk.internal.FrequencyCapper
import io.admesh.sdk.mediation.MediationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediationEngineTest {
    @Test
    fun ranksWaterfallByEcpmAndKeepsWinningBids() {
        val pangle = AdSource(AdNetwork.PANGLE, "p1", ecpm = 8.0)
        val gdt = AdSource(AdNetwork.GDT, "g1", ecpm = 12.0)
        val admob = AdSource(AdNetwork.ADMOB, "a1", ecpm = 1.0, bidding = true)
        val mock = AdSource(AdNetwork.MOCK, "m1", ecpm = 0.5)
        val placement = Placement(
            id = "reward_main",
            format = AdFormat.REWARDED,
            sources = listOf(pangle, gdt, admob, mock),
        )

        val ranked = MediationEngine.rankSources(
            placement,
            bids = mapOf(admob to BidResult(15.0)),
        )

        assertEquals(listOf(AdNetwork.ADMOB, AdNetwork.GDT, AdNetwork.PANGLE, AdNetwork.MOCK), ranked.map { it.network })
    }

    @Test
    fun dropsBiddingSourceWhenBidMissing() {
        val admob = AdSource(AdNetwork.ADMOB, "a1", bidding = true)
        val mock = AdSource(AdNetwork.MOCK, "m1", ecpm = 1.0)
        val placement = Placement("p", AdFormat.BANNER, listOf(admob, mock))

        val ranked = MediationEngine.rankSources(placement, emptyMap())
        assertEquals(listOf(AdNetwork.MOCK), ranked.map { it.network })
    }

    @Test
    fun frequencyCapperHonorsHourlyLimit() {
        var now = 1_000L
        val capper = FrequencyCapper { now }
        assertTrue(capper.canShow("p", 2))
        capper.recordShow("p")
        capper.recordShow("p")
        assertFalse(capper.canShow("p", 2))
        now += 60 * 60 * 1000L + 1
        assertTrue(capper.canShow("p", 2))
    }
}
