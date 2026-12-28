package com.sleekydz86.idolglow.eventinfo.past.application.port.out

fun interface KopisPastRunLockPort {
    fun tryAcquire(): AutoCloseable?
}
