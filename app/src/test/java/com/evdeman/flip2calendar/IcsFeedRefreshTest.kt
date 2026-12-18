package com.evdeman.flip2calendar

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class IcsFeedRefreshTest {
    @Test
    fun refreshesEnabledFeedsAndContinuesAfterFailure() {
        val feeds = listOf(
            IcsFeed("1", "First", "https://example.com/1"),
            IcsFeed("2", "Disabled", "https://example.com/2", enabled = false),
            IcsFeed("3", "Last", "https://example.com/3")
        )
        val attempted = mutableListOf<String>()
        val failed = mutableListOf<String>()
        refreshEnabledFeeds(feeds, {
            attempted.add(it.id)
            if (it.id == "1") throw IOException("offline")
        }, { feed, _ -> failed.add(feed.id) })

        assertEquals(listOf("1", "3"), attempted)
        assertEquals(listOf("1"), failed)
    }

    @Test(expected = InterruptedException::class)
    fun interruptionStopsRefresh() {
        refreshEnabledFeeds(
            listOf(IcsFeed("1", "First", "https://example.com/1")),
            { throw InterruptedException() },
            { _, _ -> throw AssertionError("Interruption must not be swallowed") }
        )
    }
}
