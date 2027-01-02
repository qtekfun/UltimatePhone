package com.alforjadigital.ultimatephone.core.sync

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NextcloudLoginTest {
    private val server = MockWebServer()
    private val asked = mutableListOf<RecordedRequest>()
    private var pollsBeforeLogin = 2
    private var status = """{"installed":true,"maintenance":false,"version":"33.0.0.1"}"""
    private var loginPage = "login/v2/flow/abc"

    private val base get() = server.url("/").toString()

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(asked) { asked += request }
                return when (request.path) {
                    "/old/status.php" -> MockResponse().setResponseCode(301).setHeader("Location", "/status.php")
                    "/status.php" -> json(status)
                    "/index.php/login/v2" -> json(
                        """{"poll":{"token":"tok","endpoint":"${base}login/v2/poll"},"login":"${if (":" in loginPage) loginPage else base + loginPage}"}"""
                    )
                    "/login/v2/poll" -> if (pollsBeforeLogin-- > 0) {
                        MockResponse().setResponseCode(404)
                    } else {
                        json("""{"server":"${base.trimEnd('/')}","loginName":"alice@example.com","appPassword":"made-by-the-server"}""")
                    }
                    "/ocs/v2.php/cloud/user?format=json" -> json("""{"ocs":{"data":{"id":"alice"}}}""")
                    else -> MockResponse().setResponseCode(200)
                }
            }
        }
        server.start()
    }

    @After
    fun stop() = server.shutdown()

    private fun json(body: String) = MockResponse().setBody(body).setHeader("Content-Type", "application/json")

    private fun login(validFor: Duration = 10.seconds) =
        NextcloudLogin("UltimatePhone (Test)", requireHttps = false, pollEvery = 10.milliseconds, validFor = validFor)

    private fun steps(address: String = base, login: NextcloudLogin = login()) = runBlocking { login.logIn(address).toList() }

    @Test
    fun theUserLogsInInTheBrowserAndTheAppGetsItsOwnPassword() {
        val steps = steps()
        assertEquals(LoginStep.CheckingServer, steps[0])
        assertEquals(LoginStep.WaitingForBrowser("${base}login/v2/flow/abc"), steps[1])
        val account = (steps[2] as LoginStep.LoggedIn).credentials
        assertEquals("alice@example.com", account.username)
        assertEquals("made-by-the-server", account.password)
        // The files are under the user id, not under the email used to log in.
        assertEquals("alice", account.userId)
        assertEquals(3, asked.count { it.path == "/login/v2/poll" })
        assertEquals("UltimatePhone (Test)", asked.first { it.path == "/index.php/login/v2" }.getHeader("User-Agent"))
        assertTrue(asked.filter { it.path != "/ocs/v2.php/cloud/user?format=json" }.all { it.getHeader("Authorization") == null })
    }

    @Test
    fun anAddressThatRedirectsIsFollowedToTheServer() {
        assertTrue(steps("${base}old").last() is LoginStep.LoggedIn)
    }

    @Test
    fun anotherKindOfServerSaysSo() {
        status = "<html>hello</html>"
        assertEquals(LoginStep.Failed(SyncError.NOT_NEXTCLOUD), steps().last())
    }

    @Test
    fun aLinkThatIsNotAWebPageIsNeverOpened() {
        loginPage = "tel:112"
        val steps = steps()
        assertEquals(LoginStep.Failed(SyncError.NOT_NEXTCLOUD), steps.last())
        assertFalse(steps.any { it is LoginStep.WaitingForBrowser })
    }

    @Test
    fun theLoginExpiresWhenNobodyLogsIn() {
        pollsBeforeLogin = Int.MAX_VALUE
        assertEquals(LoginStep.Failed(SyncError.LOGIN_EXPIRED), steps(login = login(validFor = 200.milliseconds)).last())
    }

    @Test
    fun plainHttpAndNonsenseAreRefusedWithoutAskingAnyone() {
        val strict = NextcloudLogin("test")
        assertEquals(LoginStep.Failed(SyncError.INSECURE_URL), steps(base, strict).last())
        assertEquals(LoginStep.Failed(SyncError.INVALID_URL), steps(" ", strict).last())
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aServerThatIsDownIsANetworkError() {
        val address = base
        server.shutdown()
        assertEquals(LoginStep.Failed(SyncError.NETWORK), steps(address).last())
    }

    @Test
    fun loggingOutClosesTheSessionOnTheServerAndNeverFails() {
        runBlocking { login().logOut(Credentials(base, "alice", "made-by-the-server")) }
        val request = asked.single()
        assertEquals("DELETE", request.method)
        assertEquals("/ocs/v2.php/core/apppassword", request.path)
        assertEquals("true", request.getHeader("OCS-APIRequest"))
        val address = base
        server.shutdown()
        runBlocking { login().logOut(Credentials(address, "alice", "x")) }
    }
}
