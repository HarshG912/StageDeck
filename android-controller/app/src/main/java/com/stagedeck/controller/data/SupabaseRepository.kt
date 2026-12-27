package com.stagedeck.controller.data

import com.stagedeck.controller.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.util.UUID

@Serializable
data class SessionInsertRow(
    val id: String,
    val code: String,
    @SerialName("slide_count") val slideCount: Int,
    @SerialName("privacy_mode") val privacyMode: Boolean,
    val status: String = "active",
)

@Serializable
data class EndSessionRequest(
    @SerialName("session_id") val sessionId: String,
    val code: String,
)

data class ActiveSessionInfo(
    val sessionId: String,
    val code: String,
    val slideCount: Int,
    val privacyMode: Boolean,
)

class SupabaseRepository {
    private val random = SecureRandom()
    private var activeChannel: RealtimeChannel? = null

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() &&
            BuildConfig.SUPABASE_ANON_KEY.isNotBlank() &&
            !BuildConfig.SUPABASE_URL.contains("your-project-ref")

    private val client: SupabaseClient by lazy {
        check(isConfigured) {
            "Supabase credentials missing. Set SUPABASE_URL and SUPABASE_ANON_KEY in local.properties."
        }
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_ANON_KEY,
        ) {
            install(Postgrest)
            install(Storage)
            install(Realtime)
            install(Functions)
        }
    }

    fun generateSixDigitCode(): String {
        val number = random.nextInt(1_000_000)
        return "%06d".format(number)
    }

    suspend fun createSessionRecord(
        sessionId: String = UUID.randomUUID().toString(),
        slideCount: Int,
        privacyMode: Boolean,
    ): ActiveSessionInfo {
        var lastError: Exception? = null

        repeat(5) {
            val code = generateSixDigitCode()
            try {
                client.from("sessions").insert(
                    SessionInsertRow(
                        id = sessionId,
                        code = code,
                        slideCount = slideCount,
                        privacyMode = privacyMode,
                        status = "active",
                    ),
                )
                return ActiveSessionInfo(
                    sessionId = sessionId,
                    code = code,
                    slideCount = slideCount,
                    privacyMode = privacyMode,
                )
            } catch (e: Exception) {
                lastError = e
            }
        }

        throw IllegalStateException(
            "Unable to allocate unique 6-digit session code: ${lastError?.message ?: "unknown error"}",
            lastError,
        )
    }

    suspend fun uploadSlides(
        sessionId: String,
        slides: List<RenderedSlide>,
        onProgress: (uploaded: Int, total: Int) -> Unit,
    ) {
        val bucket = client.storage.from("decks")
        val total = slides.size

        for (slide in slides) {
            val objectPath = "$sessionId/slide_${slide.index}.webp"
            val bytes = slide.file.readBytes()
            bucket.upload(path = objectPath, data = bytes) {
                upsert = false
                contentType = ContentType("image", "webp")
            }
            onProgress(slide.index, total)
        }
    }

    suspend fun connectRoomChannel(code: String) {
        disconnectRoomChannel()
        val channel = client.channel("room:$code") {
            broadcast {
                acknowledgeBroadcasts = false
            }
        }
        channel.subscribe(blockUntilSubscribed = true)
        activeChannel = channel
    }

    suspend fun broadcastControl(code: String, action: String, slide: Int? = null) {
        val channel = activeChannel ?: run {
            connectRoomChannel(code)
            activeChannel!!
        }

        val payload = buildJsonObject {
            put("action", action)
            if (slide != null) {
                put("slide", slide)
            }
        }

        channel.broadcast(event = "control", message = payload)
    }

    suspend fun endSession(sessionId: String, code: String) {
        // 1. Notify guest viewer immediately so it revokes all Blob URLs from RAM
        runCatching {
            broadcastControl(code = code, action = "TERMINATE")
        }

        // 2. Call Edge Function to close session & purge Storage objects
        runCatching {
            client.functions.invoke(
                function = "end-session",
                body = EndSessionRequest(sessionId = sessionId, code = code),
            )
        }

        disconnectRoomChannel()
    }

    private suspend fun disconnectRoomChannel() {
        val channel = activeChannel ?: return
        activeChannel = null
        runCatching {
            client.realtime.removeChannel(channel)
        }
    }
}
