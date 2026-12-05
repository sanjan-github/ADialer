package com.adialer.app.domain

import java.time.ZoneId

/**
 * Time source abstraction allowing deterministic unit tests without sleeping or Android APIs.
 */
interface Clock {
    fun nowMillis(): Long
    fun defaultZoneId(): ZoneId
}

object SystemClockUtc : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun defaultZoneId(): ZoneId = ZoneId.systemDefault()
}
