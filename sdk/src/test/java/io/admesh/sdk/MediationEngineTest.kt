package io.admesh.sdk

import android.content.Context
import io.admesh.sdk.adapter.AdapterRegistry
import io.admesh.sdk.adapter.BidResult
import io.admesh.sdk.internal.FrequencyCapper
import io.admesh.sdk.mediation.AdMeshException
import io.admesh.sdk.mediation.MediationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock

class MediationEngineTest {
    private lateinit var context: Context
    private lateinit var scheduler: FakeScheduler

    @Before
    fun setUp() {
        context = mock(Context::class.java)
        scheduler = FakeScheduler()
    }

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

    @Test
    fun fallsBackToNextNetworkWhenFirstHasNoFill() {
        val first = FakeAdapter(AdNetwork.PANGLE, loadResult = FakeAdapter.LoadResult.Fail)
        val second = FakeAdapter(AdNetwork.MOCK)
        val engine = engine(
            adapters = listOf(first, second),
            placement = Placement(
                id = "reward",
                format = AdFormat.REWARDED,
                sources = listOf(
                    AdSource(AdNetwork.PANGLE, "p", ecpm = 10.0),
                    AdSource(AdNetwork.MOCK, "m", ecpm = 1.0),
                ),
            ),
        )

        var loaded: String? = null
        engine.load("reward", AdFormat.REWARDED) { result ->
            loaded = result.getOrNull()?.network?.id
        }

        assertEquals("mock", loaded)
        assertEquals(1, first.loadCount)
        assertEquals(1, second.loadCount)
    }

    @Test
    fun biddingWinnerIsLoadedFirst() {
        val admob = FakeAdapter(AdNetwork.ADMOB, bidEcpm = 20.0)
        val mock = FakeAdapter(AdNetwork.MOCK)
        val engine = engine(
            adapters = listOf(admob, mock),
            placement = Placement(
                id = "reward",
                format = AdFormat.REWARDED,
                sources = listOf(
                    AdSource(AdNetwork.MOCK, "m", ecpm = 5.0),
                    AdSource(AdNetwork.ADMOB, "a", bidding = true, ecpm = 1.0),
                ),
            ),
        )

        var loaded: String? = null
        engine.load("reward", AdFormat.REWARDED) { result ->
            loaded = result.getOrNull()?.network?.id
        }

        assertEquals("admob", loaded)
        assertEquals(1, admob.loadCount)
        assertEquals(0, mock.loadCount)
    }

    @Test
    fun timesOutAndMovesToNextSource() {
        val hanging = FakeAdapter(AdNetwork.PANGLE, hangLoad = true)
        val mock = FakeAdapter(AdNetwork.MOCK)
        val engine = engine(
            adapters = listOf(hanging, mock),
            placement = Placement(
                id = "reward",
                format = AdFormat.REWARDED,
                sources = listOf(
                    AdSource(AdNetwork.PANGLE, "p", ecpm = 10.0, timeoutMs = 100),
                    AdSource(AdNetwork.MOCK, "m", ecpm = 1.0),
                ),
            ),
        )

        var loaded: String? = null
        engine.load("reward", AdFormat.REWARDED) { result ->
            loaded = result.getOrNull()?.network?.id
        }
        assertEquals(null, loaded)
        scheduler.advance(100)
        assertEquals("mock", loaded)
    }

    @Test
    fun cancelsUnfinishedBidsAfterTimeout() {
        val hanging = FakeAdapter(AdNetwork.ADMOB, hangBid = true)
        val mock = FakeAdapter(AdNetwork.MOCK)
        val engine = engine(
            adapters = listOf(hanging, mock),
            placement = Placement(
                id = "reward",
                format = AdFormat.REWARDED,
                bidTimeoutMs = 50,
                sources = listOf(
                    AdSource(AdNetwork.ADMOB, "a", bidding = true),
                    AdSource(AdNetwork.MOCK, "m", ecpm = 1.0),
                ),
            ),
        )

        var loaded: String? = null
        engine.load("reward", AdFormat.REWARDED) { result ->
            loaded = result.getOrNull()?.network?.id
        }
        scheduler.advance(50)
        assertEquals(1, hanging.cancelBidCount)
        assertEquals("mock", loaded)
    }

    @Test
    fun rejectsLoadWhenFrequencyCapped() {
        val mock = FakeAdapter(AdNetwork.MOCK)
        val capper = FrequencyCapper { 1_000L }
        val engine = engine(
            adapters = listOf(mock),
            placement = Placement(
                id = "reward",
                format = AdFormat.REWARDED,
                maxShowsPerHour = 1,
                sources = listOf(AdSource(AdNetwork.MOCK, "m", ecpm = 1.0)),
            ),
            capper = capper,
        )
        capper.recordShow("reward")

        var error: AdError? = null
        engine.load("reward", AdFormat.REWARDED) { result ->
            error = (result.exceptionOrNull() as? AdMeshException)?.error
        }
        assertEquals(AdError.FREQUENCY_CAPPED, error?.code)
        assertEquals(0, mock.loadCount)
    }

    @Test
    fun coalescesConcurrentLoadsForSamePlacement() {
        val hanging = FakeAdapter(AdNetwork.MOCK, hangLoad = true)
        val engine = engine(
            adapters = listOf(hanging),
            placement = Placement(
                id = "reward",
                format = AdFormat.REWARDED,
                sources = listOf(AdSource(AdNetwork.MOCK, "m", ecpm = 1.0, timeoutMs = 1_000)),
            ),
        )

        var first = 0
        var second = 0
        engine.load("reward", AdFormat.REWARDED) { first += 1 }
        engine.load("reward", AdFormat.REWARDED) { second += 1 }
        assertEquals(1, hanging.loadCount)
        scheduler.advance(1_000)
        assertEquals(1, first)
        assertEquals(1, second)
    }

    private fun engine(
        adapters: List<FakeAdapter>,
        placement: Placement,
        capper: FrequencyCapper = FrequencyCapper(),
    ): MediationEngine {
        val registry = AdapterRegistry()
        adapters.forEach { registry.register(it) }
        val engine = MediationEngine(
            context = context,
            config = AdMeshConfig(appId = "test", placements = listOf(placement), initTimeoutMs = 100),
            registry = registry,
            frequencyCapper = capper,
            scheduler = scheduler,
        )
        engine.initializeNetworks { }
        return engine
    }
}
