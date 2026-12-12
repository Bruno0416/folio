package dev.folio.notes.core.model

import java.time.ZoneId

/**
 * Injectable clock for deterministic timestamps, sorting, and reminder tests.
 */
interface FolioClock {
    fun nowEpochMillis(): Long
    fun zoneId(): ZoneId
}

object SystemFolioClock : FolioClock {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}
