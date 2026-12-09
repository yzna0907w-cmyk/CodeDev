package com.yznacodedev

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorSmokeTest {
    @Test
    fun appVersionIsInitialRelease() {
        assertEquals("1.0.0", BuildConfig.VERSION_NAME)
    }
}
