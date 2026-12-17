package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorSmokeTest {
    @Test
    fun appVersionIsEarlyAccess() {
        assertEquals("1.1.6-early-access", BuildConfig.VERSION_NAME)
    }
}
