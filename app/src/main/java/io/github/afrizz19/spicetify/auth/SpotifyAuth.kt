package io.github.afrizz19.spicetify.auth

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import io.github.afrizz19.spicetify.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Spotify Authorization Code flow with PKCE. No client secret is stored in the app:
 * the user registers their own (free) Spotify developer app and enters its Client ID.
 */
class SpotifyAuth(
    private val settings: SettingsStore,
    private val http: OkHttpClient,
) {
    companion object {
        const val REDIRECT_URI = "spicetify-android://auth"
        private const val AUTHORIZE = "https://accounts.spotify.com/authorize"
        private const val TOKEN = "https://accounts.spotify.com/api/token"
        val SCOPES = listOf(
            "user-read-private",
            "user-read-playback-state",
            "user-modify-playback-state",
            "user-read-currently-playing",
            "user-read-recently-played",
            "user-top-read",
            "user-follow-read",
            "playlist-read-private",
            "playlist-read-collaborative",
        )
    }

    class AuthException(message: String) : Exception(message)

    @Serializable
    private data class TokenResponse(
        @SerialName("access_token") val accessToken: String,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val random = SecureRandom()

    suspend fun beginLogin(context: Context) {
        val clientId = settings.current().clientId
        if (clientId.isBlank()) throw AuthException("Enter your Spotify Client ID first.")
        val verifier = randomString(64)
        val state = randomString(16)
        settings.savePkce(verifier, state)
        val challenge = base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val uri = Uri.parse(AUTHORIZE).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("state", state)
            .appendQueryParameter("scope", SCOPES.joinToString(" "))
            .build()
        withContext(Dispatchers.Main) {
            CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
        }
    }

    /** Called by MainActivity with the redirect URI. */
    suspend fun handleRedirect(uri: Uri) {
        uri.getQueryParameter("error")?.let { throw AuthException("Spotify said: $it") }
        val code = uri.getQueryParameter("code") ?: throw AuthException("No authorization code returned.")
        val (verifier, expectedState) = settings.pkce() ?: throw AuthException("Login session expired, try again.")
        if (uri.getQueryParameter("state") != expectedState) throw AuthException("State mismatch, try again.")
        val clientId = settings.current().clientId
        val token = postToken(
            FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", REDIRECT_URI)
                .add("client_id", clientId)
                .add("code_verifier", verifier)
                .build()
        )
        store(token)
    }

    /** Returns a non-expired access token, refreshing if needed. Null if not logged in. */
    suspend fun accessToken(forceRefresh: Boolean = false): String? = mutex.withLock {
        val p = settings.current()
        val refresh = p.refreshToken ?: return null
        val fresh = p.accessToken != null && System.currentTimeMillis() < p.expiresAt - 60_000
        if (fresh && !forceRefresh) return p.accessToken
        val token = postToken(
            FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refresh)
                .add("client_id", p.clientId)
                .build()
        )
        store(token)
        token.accessToken
    }

    suspend fun logout() = settings.clearTokens()

    private suspend fun store(t: TokenResponse) =
        settings.saveTokens(t.accessToken, t.refreshToken, System.currentTimeMillis() + t.expiresIn * 1000)

    private suspend fun postToken(body: FormBody): TokenResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(TOKEN).post(body).build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                if (res.code == 400 && text.contains("invalid_grant")) settings.clearTokens()
                throw AuthException("Token request failed (${res.code}): $text")
            }
            json.decodeFromString(TokenResponse.serializer(), text)
        }
    }

    private fun randomString(len: Int): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        return buildString { repeat(len) { append(chars[random.nextInt(chars.length)]) } }
    }

    private fun base64Url(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}
