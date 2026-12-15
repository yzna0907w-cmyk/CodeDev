package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorSmokeTest {
    @Test
    fun appVersionIsEarlyAccess() {
        assertEquals("0.1.0-early-access", BuildConfig.VERSION_NAME)
    }
}
