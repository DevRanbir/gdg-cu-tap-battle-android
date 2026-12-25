package org.gdgcu.tapbattle.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

enum class SignInProblem { WrongCredentials, ProviderDisabled, BadApiKey, TooManyAttempts, Unknown }
class SignInException(val problem: SignInProblem) : IOException(problem.name)

/**
 * Firebase Authentication over REST. Tokens live only in this object: nothing is written to disk or
 * logged, so the instructor signs in again after the app process ends.
 */
class InstructorAuth(
    private val rest: FirebaseRest,
    private val authBaseUrl: String,
    private val tokenBaseUrl: String,
    private val elapsedMillis: () -> Long,
) {
    private class Session(val uid: String, val idToken: String, val refreshToken: String, val apiKey: String, val expiresAt: Long)

    private val mutex = Mutex()
    @Volatile private var session: Session? = null

    val uid: String? get() = session?.uid

    suspend fun signIn(email: String, password: String, apiKey: String) {
        val url = "$authBaseUrl/v1/accounts:signInWithPassword".toHttpUrl().newBuilder()
            .addQueryParameter("key", apiKey).build()
        val body = JsonObject(
            mapOf(
                "email" to JsonPrimitive(email),
                "password" to JsonPrimitive(password),
                "returnSecureToken" to JsonPrimitive(true),
            ),
        ).toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val reply = translateErrors { rest.postForm(url, body).jsonObject }
        session = Session(
            uid = reply.text("localId"),
            idToken = reply.text("idToken"),
            refreshToken = reply.text("refreshToken"),
            apiKey = apiKey,
            expiresAt = expiry(reply.text("expiresIn")),
        )
    }

    /** ID tokens last an hour; this swaps in a fresh one shortly before that. */
    suspend fun token(): String = mutex.withLock {
        val current = session ?: throw PermissionDeniedException()
        if (elapsedMillis() < current.expiresAt) return@withLock current.idToken
        val url = "$tokenBaseUrl/v1/token".toHttpUrl().newBuilder().addQueryParameter("key", current.apiKey).build()
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", current.refreshToken)
            .build()
        val reply = translateErrors { rest.postForm(url, form).jsonObject }
        val renewed = Session(
            uid = current.uid,
            idToken = reply.text("id_token"),
            refreshToken = reply.text("refresh_token"),
            apiKey = current.apiKey,
            expiresAt = expiry(reply.text("expires_in")),
        )
        session = renewed
        renewed.idToken
    }

    fun signOut() {
        session = null
    }

    private fun expiry(seconds: String) = elapsedMillis() + (seconds.toLong() - 120) * 1_000

    private fun JsonObject.text(key: String) =
        this[key]?.jsonPrimitive?.content ?: throw SignInException(SignInProblem.Unknown)

    private suspend fun translateErrors(block: suspend () -> JsonObject): JsonObject = try {
        block()
    } catch (e: PermissionDeniedException) {
        throw SignInException(SignInProblem.BadApiKey) // The key is restricted or belongs to no project.
    } catch (e: HttpStatusException) {
        throw SignInException(problemFor(e.body))
    }

    companion object {
        internal fun problemFor(body: String): SignInProblem {
            val message = runCatching {
                val error: JsonElement? = Json.parseToJsonElement(body).jsonObject["error"]
                error!!.jsonObject["message"]!!.jsonPrimitive.content
            }.getOrDefault("")
            return when {
                listOf("INVALID_LOGIN_CREDENTIALS", "EMAIL_NOT_FOUND", "INVALID_PASSWORD", "INVALID_EMAIL", "USER_DISABLED")
                    .any(message::startsWith) -> SignInProblem.WrongCredentials
                message.startsWith("OPERATION_NOT_ALLOWED") || message.startsWith("PASSWORD_LOGIN_DISABLED") ||
                    message.startsWith("CONFIGURATION_NOT_FOUND") -> SignInProblem.ProviderDisabled
                message.startsWith("API key not valid") || message.startsWith("API_KEY") -> SignInProblem.BadApiKey
                message.startsWith("TOO_MANY_ATTEMPTS") -> SignInProblem.TooManyAttempts
                else -> SignInProblem.Unknown
            }
        }
    }
}
