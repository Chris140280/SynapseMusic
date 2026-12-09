package com.synapsemusic.dev2

import com.synapsemusic.dev2.update.GitHubUpdateChecker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class UpdateCheckerTest {

    @Test
    fun newerVersionIsDetected() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.0.14", "1.0.13"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.0.14", "1.0.13"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.1.0", "1.0.13"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("2.0.0", "1.99.99"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.0.13.1", "1.0.13"))
    }

    @Test
    fun sameOrOlderVersionIsNotAnUpdate() {
        assertFalse(GitHubUpdateChecker.isNewerVersion("1.0.13", "1.0.13"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v1.0.13", "1.0.13"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("1.0.12", "1.0.13"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("1.0.13", "1.0.14"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("1.0.13-beta", "1.0.13"))
    }

    @Test
    fun edgeCases() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.0.13", "1.0.12"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("", "1.0.13"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.0.13", ""))
    }
}
