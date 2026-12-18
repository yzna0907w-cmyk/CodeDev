package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorSmokeTest {
    @Test
    fun appVersionIsEarlyAccess() {
        assertEquals("1.1.8-early-access", BuildConfig.VERSION_NAME)
    }
}
