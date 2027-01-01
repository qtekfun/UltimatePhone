package com.alforjadigital.ultimatephone.core.sync

import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Credentials as BasicCredentials
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Progress of a login made in the browser. */
sealed interface LoginStep {
    data object CheckingServer : LoginStep

    /** The user has to log in at [page]; the server is asked every few seconds whether they have. */
    data class WaitingForBrowser(val page: String) : LoginStep

    data class LoggedIn(val credentials: Credentials) : LoginStep

    data class Failed(val error: SyncError) : LoginStep
}

/** Logging in and out of a Nextcloud server. The user's own password is typed only on the server's page. */
interface BrowserLogin {
    fun logIn(serverUrl: String): Flow<LoginStep>

    /** Closes the session that [credentials] belong to. Best effort: a server that cannot be reached changes nothing. */
    suspend fun logOut(credentials: Credentials)
}

/**
 * Nextcloud Login Flow v2: the server gives a page to open in the browser and a token to ask with. When the user has logged
 * in there, it answers once with a password made for this app, which the user never sees. [userAgent] is the name that the
 * session gets in Nextcloud, under Security. [requireHttps] exists for tests against a local plain-HTTP server.
 */
class NextcloudLogin(
    private val userAgent: String,
    private val client: OkHttpClient = OkHttpWebDav.defaultClient(),
    private val requireHttps: Boolean = true,
    private val pollEvery: Duration = 2.seconds,
    /** The tokens of the server are valid for this long. */
    private val validFor: Duration = 20.minutes
) : BrowserLogin {
    private class Answer(val code: Int, val url: HttpUrl, val json: JsonObject?)

    /** Only for the anonymous question of whether this is a Nextcloud: an address may redirect to where it really is. */
    private val following = client.newBuilder().followRedirects(true).build()

    override fun logIn(serverUrl: String): Flow<LoginStep> = flow {
        emit(LoginStep.CheckingServer)
        val last = try {
            val root = findServer(NextcloudEndpoint.serverRoot(serverUrl, requireHttps))
            val start = send(request(root, "index.php/login/v2").post(ByteArray(0).toRequestBody())).json
            val poll = start?.get("poll") as? JsonObject
            val page = start.text("login")?.let { webPage(it, root) }
            val endpoint = poll.text("endpoint")?.let { webPage(it, root) }
            val token = poll.text("token")
            if (page == null || endpoint == null || token == null) throw SyncException(SyncError.NOT_NEXTCLOUD, "No login page")
            emit(LoginStep.WaitingForBrowser(page.toString()))
            LoginStep.LoggedIn(waitForUser(root, endpoint, token))
        } catch (e: SyncException) {
            LoginStep.Failed(e.error)
        }
        emit(last)
    }

    override suspend fun logOut(credentials: Credentials) {
        try {
            val root = NextcloudEndpoint.serverRoot(credentials.serverUrl, requireHttps)
            send(signed(root, "ocs/v2.php/core/apppassword", credentials).delete())
        } catch (_: SyncException) {
            // Nextcloud's advice: the account goes from the phone anyway.
        }
    }

    private suspend fun findServer(typed: HttpUrl): HttpUrl {
        val answer = send(request(typed, STATUS), following)
        val installed = (answer.json?.get("installed") as? JsonPrimitive)?.contentOrNull == "true"
        if (!installed || answer.url.pathSegments.last() != STATUS) throw SyncException(SyncError.NOT_NEXTCLOUD, "No $STATUS here")
        if (requireHttps && !answer.url.isHttps) throw SyncException(SyncError.INSECURE_URL, "Redirected to a non-https address")
        return answer.url.newBuilder().query(null).removePathSegment(answer.url.pathSize - 1).build()
    }

    private suspend fun waitForUser(root: HttpUrl, endpoint: HttpUrl, token: String): Credentials {
        val question = FormBody.Builder().add("token", token).build()
        val answer = withTimeoutOrNull(validFor) {
            var found: JsonObject? = null
            while (found == null) {
                // 404 until the user finishes. A lost connection means the same: not yet.
                found = try {
                    send(Request.Builder().url(endpoint).post(question)).takeIf { it.code == HTTP_OK }?.json
                } catch (_: SyncException) {
                    null
                }
                if (found == null) delay(pollEvery)
            }
            found
        } ?: throw SyncException(SyncError.LOGIN_EXPIRED, "Nobody logged in")
        val name = answer.text("loginName")
        val password = answer.text("appPassword")
        if (name == null || password == null) throw SyncException(SyncError.NOT_NEXTCLOUD, "No account in the answer")
        // The address the server gives itself, unless it is an inner one that is not https.
        val server = answer.text("server")?.let { runCatching { NextcloudEndpoint.serverRoot(it, requireHttps) }.getOrNull() } ?: root
        val credentials = Credentials(server.toString().trimEnd('/'), name, password)
        return credentials.copy(userId = userIdOf(server, credentials))
    }

    /** Files are under the user id. It is not always the name used to log in, which may be an email address. */
    private suspend fun userIdOf(server: HttpUrl, credentials: Credentials): String {
        repeat(USER_ID_TRIES) { attempt ->
            val answer = try {
                send(signed(server, "ocs/v2.php/cloud/user?format=json", credentials))
            } catch (e: SyncException) {
                if (attempt == USER_ID_TRIES - 1) throw e
                null
            }
            val id = ((answer?.json?.get("ocs") as? JsonObject)?.get("data") as? JsonObject).text("id")
            if (id != null) return id
            delay(USER_ID_PAUSE)
        }
        logOut(credentials)
        throw SyncException(SyncError.AUTH, "The server does not say who the user is")
    }

    private fun request(root: HttpUrl, path: String): Request.Builder =
        Request.Builder().url(requireNotNull(root.newBuilder().addPathSegment("").build().resolve(path)))

    private fun signed(root: HttpUrl, path: String, credentials: Credentials): Request.Builder = request(root, path)
        .header("Authorization", BasicCredentials.basic(credentials.username, credentials.password, Charsets.UTF_8))
        .header("OCS-APIRequest", "true")

    private suspend fun send(request: Request.Builder, with: OkHttpClient = client): Answer = try {
        val built = request.header("User-Agent", userAgent).header("Accept", "application/json").build()
        runInterruptible(Dispatchers.IO) {
            with.newCall(built).execute().use { response ->
                val text = response.peekBody(MAX_ANSWER_BYTES).string()
                Answer(response.code, response.request.url, runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull())
            }
        }
    } catch (e: IOException) {
        throw networkFailure(e)
    }

    /**
     * An address the server gave. Behind a badly set up proxy it may be plain http: on the same host it becomes https, and
     * anything else that is not a secure web page is refused.
     */
    private fun webPage(address: String, root: HttpUrl): HttpUrl? {
        val url = address.toHttpUrlOrNull() ?: return null
        return when {
            url.isHttps || !requireHttps -> url
            url.host == root.host -> url.newBuilder().scheme("https").port(root.port).build()
            else -> null
        }
    }

    private fun JsonObject?.text(name: String): String? = (this?.get(name) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

    private companion object {
        const val STATUS = "status.php"
        const val HTTP_OK = 200
        const val MAX_ANSWER_BYTES = 256L * 1024
        const val USER_ID_TRIES = 3
        val USER_ID_PAUSE = 500.milliseconds
    }
}
