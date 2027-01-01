package com.alforjadigital.ultimatephone.feature.sync

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.alforjadigital.ultimatephone.core.designsystem.ThemeMode
import com.alforjadigital.ultimatephone.core.designsystem.UltimatePhoneTheme
import com.alforjadigital.ultimatephone.core.sync.BrowserLogin
import com.alforjadigital.ultimatephone.core.sync.Credentials
import com.alforjadigital.ultimatephone.core.sync.LoginStep
import com.alforjadigital.ultimatephone.core.sync.SecretVault
import com.alforjadigital.ultimatephone.core.sync.SyncError
import com.alforjadigital.ultimatephone.sync.DefaultSyncRepository
import com.alforjadigital.ultimatephone.sync.MemoryLists
import com.alforjadigital.ultimatephone.sync.MemorySyncSettings
import com.alforjadigital.ultimatephone.sync.OneFileDav
import com.alforjadigital.ultimatephone.sync.WebDavFactory
import com.alforjadigital.ultimatephone.sync.XorCipher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class SyncScreenTest {
    @get:Rule
    val compose = createComposeRule()

    /** A server whose answers the test sends one by one. */
    private class SteppedLogin : BrowserLogin {
        var steps = Channel<LoginStep>(Channel.UNLIMITED)
        val loggedOut = ArrayList<String>()

        override fun logIn(serverUrl: String) = Channel<LoginStep>(Channel.UNLIMITED).also { steps = it }.consumeAsFlow()

        override suspend fun logOut(credentials: Credentials) {
            loggedOut += credentials.password
        }
    }

    private val login = SteppedLogin()
    private val opened = ArrayList<String>()
    private val browser = object : UriHandler {
        override fun openUri(uri: String) {
            opened += uri
        }
    }
    private val viewModel = SyncViewModel(
        DefaultSyncRepository(MemorySyncSettings(), SecretVault(XorCipher()), MemoryLists(), WebDavFactory { _, _ -> OneFileDav() }, login)
    )

    private fun show() = compose.setContent {
        CompositionLocalProvider(LocalUriHandler provides browser) {
            UltimatePhoneTheme(mode = ThemeMode.LIGHT) { SyncRoute(onBack = {}, viewModel = viewModel) }
        }
    }

    private fun send(step: LoginStep) {
        login.steps.trySend(step)
        compose.waitForIdle()
    }

    private fun startLogin() {
        show()
        compose.onNodeWithText("Log in with the browser").performScrollTo().assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("cloud.example.com")
        compose.onNodeWithText("Log in with the browser").performScrollTo().performClick()
        send(LoginStep.CheckingServer)
        send(LoginStep.WaitingForBrowser(PAGE))
    }

    @Test
    fun theBrowserOpensOnceAndTheAccountAppearsAfterTheLogin() {
        startLogin()
        assertEquals(listOf(PAGE), opened)
        compose.onNodeWithText("Open the browser").performScrollTo().performClick()
        assertEquals(listOf(PAGE, PAGE), opened)
        send(LoginStep.LoggedIn(Credentials("https://cloud.example.com", "alice", "made-by-the-server")))
        compose.onNodeWithText("alice").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Log out").performScrollTo().performClick()
        compose.onNodeWithText("Log out of Nextcloud?").assertIsDisplayed()
    }

    @Test
    fun cancellingOrFailingLeavesTheFormReadyToTryAgain() {
        startLogin()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Log in with the browser").performScrollTo().performClick()
        send(LoginStep.Failed(SyncError.NOT_NEXTCLOUD))
        compose.onNodeWithText("There is no Nextcloud at that address.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Log in with the browser").performScrollTo().assertIsDisplayed()
    }

    private companion object {
        const val PAGE = "https://cloud.example.com/login/v2/flow/abc"
    }
}
