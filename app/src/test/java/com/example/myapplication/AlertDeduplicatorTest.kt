package com.example.myapplication.alert

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertDeduplicatorTest {
    @Test
    fun sameSignatureWithinWindowIsSuppressed() {
        val deduplicator = AlertDeduplicator(10_000L)

        assertTrue(deduplicator.shouldTrigger("sms|A|立即驶离", 1_000L))
        assertFalse(deduplicator.shouldTrigger("sms|A|立即驶离", 5_999L))
        assertFalse(deduplicator.shouldTrigger("sms|A|立即驶离", 10_999L))
    }

    @Test
    fun sameSignatureAfterWindowTriggersAgain() {
        val deduplicator = AlertDeduplicator(10_000L)

        assertTrue(deduplicator.shouldTrigger("sms|A|立即驶离", 1_000L))
        assertTrue(deduplicator.shouldTrigger("sms|A|立即驶离", 11_000L))
    }

    @Test
    fun differentSignatureTriggersImmediately() {
        val deduplicator = AlertDeduplicator(10_000L)

        assertTrue(deduplicator.shouldTrigger("sms|A|立即驶离", 1_000L))
        assertTrue(deduplicator.shouldTrigger("notification|交管12123|立即驶离", 1_001L))
    }
}
