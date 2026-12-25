package org.gdgcu.tapbattle

import android.app.Application
import android.content.Context
import android.os.SystemClock
import org.gdgcu.tapbattle.data.FirebaseRest
import org.gdgcu.tapbattle.data.HostRepository
import org.gdgcu.tapbattle.data.InstructorAuth
import org.gdgcu.tapbattle.data.RoomRepository
import org.gdgcu.tapbattle.game.Callsign
import org.gdgcu.tapbattle.game.RoomCode
import org.gdgcu.tapbattle.game.ServerClock
import java.util.UUID

/** Device-local settings. Holds no password or token. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("tap-battle-live", Context.MODE_PRIVATE)

    private val deviceId: String = prefs.getString("playerId", null)
        ?: UUID.randomUUID().toString().also { prefs.edit().putString("playerId", it).apply() }

    /** The name the player typed; empty for a random one. */
    var playerName: String
        get() = prefs.getString("playerName", "").orEmpty()
        set(value) {
            prefs.edit().putString("playerName", value).apply()
            playerId = idFor(value)
        }

    var playerId: String = idFor(playerName)
        private set

    fun idFor(name: String) = Callsign.idFor(name, deviceId)

    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(value) = prefs.edit().putBoolean("haptics", value).apply()

    /** Rooms opened on this phone, newest first. Versions before 1.2 kept only one, as "hostedRoom". */
    var hostedRooms: List<String>
        get() = (prefs.getString("hostedRooms", null) ?: prefs.getString("hostedRoom", null))
            .orEmpty().split(',').filter(RoomCode::isValid)
        set(value) = prefs.edit().putString("hostedRooms", value.joinToString(",")).apply()

    /** Public client configuration, needed on the device only when the build does not include it. */
    var webApiKey: String
        get() = BuildConfig.FIREBASE_WEB_API_KEY.ifBlank { prefs.getString("webApiKey", "").orEmpty() }
        set(value) = prefs.edit().putString("webApiKey", value).apply()
}

class AppContainer private constructor(app: Application) {
    val settings = Settings(app)
    val clock = ServerClock(SystemClock::elapsedRealtime)
    private val rest = FirebaseRest(BuildConfig.FIREBASE_DATABASE_URL, clock)
    val rooms = RoomRepository(rest)
    val auth = InstructorAuth(rest, BuildConfig.AUTH_BASE_URL, BuildConfig.TOKEN_BASE_URL, SystemClock::elapsedRealtime)
    val host = HostRepository(rest, auth)

    companion object {
        @Volatile private var instance: AppContainer? = null
        fun of(app: Application) = instance ?: synchronized(this) {
            instance ?: AppContainer(app).also { instance = it }
        }
    }
}
