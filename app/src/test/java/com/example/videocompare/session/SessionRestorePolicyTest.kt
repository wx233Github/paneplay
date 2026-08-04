package com.example.videocompare.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRestorePolicyTest {
    @Test
    fun launchDoesNotAutomaticallyRestoreTheLatestSession() {
        assertFalse(SessionRestorePolicy.restoreOnLaunch())
    }

    @Test
    fun explicitUserActionRestoresTheLatestSession() {
        assertTrue(SessionRestorePolicy.restoreAfterUserSelection())
    }
}
