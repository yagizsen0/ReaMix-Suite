package com.reamix.remote.data.network

import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.data.model.BridgeCmdResult
import com.reamix.remote.data.model.BridgeState
import com.reamix.remote.data.model.ConnectionProfile
import com.reamix.remote.data.model.ConnectionTestResult
import com.reamix.remote.data.model.FxParamAck
import com.reamix.remote.data.model.FxPluginInfo
import com.reamix.remote.data.model.InputsSnapshot
import com.reamix.remote.data.model.InstalledFxPage
import com.reamix.remote.data.model.MarkersRegionsSnapshot
import com.reamix.remote.data.model.ReaEqBandAck
import com.reamix.remote.data.model.ReaperPollSnapshot
import com.reamix.remote.data.model.RtaData
import com.reamix.remote.data.model.TimelineData
import com.reamix.remote.data.model.TimelinePeaksSnapshot
import com.reamix.remote.data.model.TrackFxItem
import com.reamix.remote.data.model.TrackSend
import com.reamix.remote.data.parser.ReaperResponseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Low-latency OkHttp client for Cockos REAPER's built-in Web Control Interface (WebRC).
 * Uses persistent HTTP Keep-Alive connection pooling for fast local LAN polling and control.
 */
class ReaperApiClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val usbHttpClient: OkHttpClient = defaultUsbOkHttpClient()
) {

    /**
     * Requests `/_/NTRACK;TRACK;TRANSPORT` for the main polling loop, returning parsed snapshot + RTT ms.
     */
    suspend fun pollStateWithLatency(
        profile: ConnectionProfile,
        useUsbTimeouts: Boolean = false
    ): Result<Pair<ReaperPollSnapshot, Long>> {
        val startNs = System.nanoTime()
        return executeCommand(profile, "NTRACK;TRACK;TRANSPORT", useUsbTimeouts).map { body ->
            val rttMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            ReaperResponseParser.parsePollResponse(body) to rttMs
        }
    }

    /**
     * Requests `/_/NTRACK;TRACK;TRANSPORT` for the main polling loop.
     */
    suspend fun pollState(profile: ConnectionProfile): Result<ReaperPollSnapshot> =
        executeCommand(profile, "NTRACK;TRACK;TRANSPORT").map { body ->
            ReaperResponseParser.parsePollResponse(body)
        }

    /**
     * Queries REAPER's metronome toggle state via `/_/GET/40364`.
     */
    suspend fun getMetronomeState(profile: ConnectionProfile): Result<Boolean?> =
        executeCommand(profile, "GET/40364").map { body ->
            ReaperResponseParser.parsePollResponse(body).metronomeState
        }

    /**
     * Tests connectivity, authentication, latency, and verifies that the target responds
     * with valid REAPER WebRC protocol data.
     */
    suspend fun testConnection(
        profile: ConnectionProfile,
        useUsbTimeouts: Boolean = false
    ): ConnectionTestResult =
        withContext(Dispatchers.IO) {
            if (profile.cleanHost.isBlank()) {
                return@withContext ConnectionTestResult.NetworkError("Please enter a valid host IP address or hostname.")
            }
            if (profile.port !in 1..65535) {
                return@withContext ConnectionTestResult.NetworkError("Port must be between 1 and 65535.")
            }

            val startNs = System.nanoTime()
            val request = try {
                buildRequest(profile, "NTRACK;TRANSPORT")
            } catch (e: IllegalArgumentException) {
                return@withContext ConnectionTestResult.NetworkError("Invalid address format: ${e.message}")
            }

            val client = if (useUsbTimeouts) usbHttpClient else httpClient
            try {
                client.newCall(request).execute().use { response ->
                    val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    when (response.code) {
                        401, 403 -> {
                            ConnectionTestResult.AuthError(
                                httpCode = response.code,
                                message = "Authentication failed (HTTP ${response.code}). Check Username & Password in REAPER WebRC settings."
                            )
                        }
                        in 200..299 -> {
                            val body = response.body?.string().orEmpty()
                            val snapshot = ReaperResponseParser.parsePollResponse(body)
                            if (snapshot.trackCount != null || snapshot.transport != null) {
                                ConnectionTestResult.Success(
                                    trackCount = snapshot.trackCount ?: 0,
                                    latencyMs = latencyMs,
                                    endpoint = profile.displayEndpoint
                                )
                            } else {
                                ConnectionTestResult.InvalidResponse(
                                    "Server responded (HTTP ${response.code}) but did not return valid REAPER WebRC data. Verify the port points to REAPER's Web Control Interface."
                                )
                            }
                        }
                        else -> {
                            ConnectionTestResult.NetworkError(
                                "Unexpected HTTP error ${response.code}: ${response.message.ifBlank { "Server error" }}"
                            )
                        }
                    }
                }
            } catch (e: SocketTimeoutException) {
                ConnectionTestResult.Timeout(
                    "Connection timed out reaching ${profile.displayEndpoint}. Verify both devices are on the same Wi-Fi LAN and Windows/macOS firewall allows port ${profile.port}."
                )
            } catch (e: UnknownHostException) {
                ConnectionTestResult.NetworkError(
                    "Host '${profile.cleanHost}' could not be resolved. Check the IP address."
                )
            } catch (e: ConnectException) {
                ConnectionTestResult.NetworkError(
                    "Connection refused by ${profile.displayEndpoint}. Make sure REAPER is running and the Web Control Interface is enabled on port ${profile.port}."
                )
            } catch (e: IOException) {
                ConnectionTestResult.NetworkError(
                    "Network error: ${e.localizedMessage ?: e.javaClass.simpleName}"
                )
            }
        }

    // --- Track Mixer Controls ---

    suspend fun setTrackVolume(profile: ConnectionProfile, trackIndex: Int, linearVolume: Float): Result<String> {
        val formatted = AudioMath.formatLinearForReaper(linearVolume)
        return executeCommand(profile, "SET/TRACK/$trackIndex/VOL/$formatted")
    }

    suspend fun setTrackPan(profile: ConnectionProfile, trackIndex: Int, pan: Float): Result<String> {
        val formatted = AudioMath.formatPanForReaper(pan)
        return executeCommand(profile, "SET/TRACK/$trackIndex/PAN/$formatted")
    }

    suspend fun toggleTrackMute(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "SET/TRACK/$trackIndex/MUTE/-1")

    suspend fun toggleTrackSolo(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "SET/TRACK/$trackIndex/SOLO/-1")

    suspend fun toggleTrackRecArm(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "SET/TRACK/$trackIndex/RECARM/-1")

    /**
     * Sets REAPER track record monitoring mode natively over WebRC:
     * `0` = Off, `1` = On (Normal), `2` = Auto (Tape Auto Style).
     */
    suspend fun setTrackRecMonitor(profile: ConnectionProfile, trackIndex: Int, mode: Int): Result<String> =
        executeCommand(profile, "SET/TRACK/$trackIndex/RECMON/${mode.coerceIn(0, 2)}")

    suspend fun toggleTrackSelect(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "SET/TRACK/$trackIndex/SELECT/-1")

    suspend fun toggleTrackFxChainBypass(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "SET/TRACK/$trackIndex/FX/-1")

    /**
     * Native WebRC fallback for setting Track Automation Mode (`0..5`) when Bridge is offline.
     */
    suspend fun setTrackAutomationModeNative(
        profile: ConnectionProfile,
        trackIndex: Int,
        mode: Int
    ): Result<String> =
        executeCommand(
            profile,
            "SET/TRACK/$trackIndex/I_AUTOMODE/${mode.coerceIn(0, 5)};SET/UNDO/Set%20Automation%20Mode"
        )

    // --- Native Track Management (Works Without Bridge) ---

    suspend fun getTrackCount(profile: ConnectionProfile): Result<Int?> =
        executeCommand(profile, "NTRACK").map { body ->
            ReaperResponseParser.parsePollResponse(body).trackCount
        }

    suspend fun addTrackAtEnd(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_ADD_TRACK_END)

    suspend fun insertTrackAfter(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "40297;SET/TRACK/$trackIndex/SEL/1;40001")

    suspend fun duplicateTrack(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "40297;SET/TRACK/$trackIndex/SEL/1;40062")

    suspend fun deleteTrack(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "40297;SET/TRACK/$trackIndex/SEL/1;40005")

    suspend fun setTrackRandomColorNative(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "40297;SET/TRACK/$trackIndex/SEL/1;40359")

    suspend fun resetTrackDefaultColorNative(profile: ConnectionProfile, trackIndex: Int): Result<String> =
        executeCommand(profile, "40297;SET/TRACK/$trackIndex/SEL/1;40360")

    /**
     * Executes any REAPER Main action ID natively over WebRC (`/_/<actionId>`).
     * Works for standard numeric action IDs even when ReaMix_Bridge.lua is offline.
     */
    suspend fun runNativeAction(profile: ConnectionProfile, actionId: String): Result<String> =
        executeCommand(profile, actionId.trim())

    // --- ReaMix_Bridge.lua EXTSTATE Communication ---

    suspend fun sendBridgeCommand(profile: ConnectionProfile, payload: String): Result<String> {
        val encoded = URLEncoder.encode(payload, "UTF-8").replace("+", "%20")
        return executeCommand(profile, "SET/EXTSTATE/ReaMix/cmd/$encoded")
    }

    suspend fun getBridgeState(profile: ConnectionProfile): Result<BridgeState> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/state").map { body ->
            ReaperResponseParser.parseBridgeState(body)
        }

    suspend fun getBridgeFxList(profile: ConnectionProfile): Result<Pair<Int, List<TrackFxItem>>?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/fx_list").map { body ->
            ReaperResponseParser.parseBridgeFxList(body)
        }

    suspend fun getBridgeTimelineData(profile: ConnectionProfile): Result<TimelineData?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/timeline_data").map { body ->
            ReaperResponseParser.parseTimelineData(body)
        }

    suspend fun getBridgeTimelinePeaks(profile: ConnectionProfile): Result<TimelinePeaksSnapshot?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/timeline_peaks").map { body ->
            ReaperResponseParser.parseTimelinePeaks(body)
        }

    suspend fun getBridgeFxInfo(profile: ConnectionProfile): Result<FxPluginInfo?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/fx_info").map { body ->
            ReaperResponseParser.parseFxPluginInfo(body)
        }

    suspend fun getBridgeFxParamAck(profile: ConnectionProfile): Result<FxParamAck?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/fx_param_ack").map { body ->
            ReaperResponseParser.parseFxParamAck(body)
        }

    suspend fun getBridgeReaEqBandAck(profile: ConnectionProfile): Result<ReaEqBandAck?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/fx_param_ack").map { body ->
            ReaperResponseParser.parseReaEqBandAck(body)
        }

    suspend fun getBridgeCmdResult(profile: ConnectionProfile): Result<BridgeCmdResult?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/cmd_result").map { body ->
            ReaperResponseParser.parseBridgeCmdResult(body)
        }

    suspend fun getBridgeInputsData(profile: ConnectionProfile): Result<InputsSnapshot?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/inputs_data").map { body ->
            ReaperResponseParser.parseInputsData(body)
        }

    suspend fun getBridgeInstalledFx(profile: ConnectionProfile): Result<InstalledFxPage?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/installed_fx").map { body ->
            ReaperResponseParser.parseInstalledFxPage(body)
        }

    suspend fun getBridgeRtaData(
        profile: ConnectionProfile,
        useUsbTimeouts: Boolean = false
    ): Result<RtaData?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/rta_data", useUsbTimeouts).map { body ->
            ReaperResponseParser.parseRtaData(body)
        }

    suspend fun getBridgeMarkers(profile: ConnectionProfile): Result<MarkersRegionsSnapshot?> =
        executeCommand(profile, "GET/EXTSTATE/ReaMix/markers_data").map { body ->
            ReaperResponseParser.parseBridgeMarkers(body)
        }

    // --- Native Loop Selection Fallbacks ---

    suspend fun setLoopStartAtPlayhead(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_SET_LOOP_START)

    suspend fun setLoopEndAtPlayhead(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_SET_LOOP_END)

    suspend fun clearLoopNative(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_CLEAR_LOOP)

    // --- Markers, Regions & Secondary Status Polling ---

    suspend fun getMarkersAndRegions(profile: ConnectionProfile): Result<MarkersRegionsSnapshot> =
        executeCommand(profile, "MARKER;REGION").map { body ->
            ReaperResponseParser.parseMarkersAndRegions(body)
        }

    /**
     * Low-frequency secondary poll combining Markers, Regions, and ReaMix Bridge state
     * into a single HTTP Keep-Alive round trip.
     */
    suspend fun pollSecondaryState(
        profile: ConnectionProfile
    ): Result<Pair<MarkersRegionsSnapshot, BridgeState>> =
        executeCommand(profile, "MARKER;REGION;GET/EXTSTATE/ReaMix/state").map { body ->
            val markersRegions = ReaperResponseParser.parseMarkersAndRegions(body)
            val bridgeState = ReaperResponseParser.parseBridgeState(body)
            markersRegions to bridgeState
        }

    suspend fun setPlaybackPosition(profile: ConnectionProfile, positionSeconds: Double): Result<String> {
        val formatted = String.format(Locale.US, "%.6f", positionSeconds.coerceAtLeast(0.0))
        return executeCommand(profile, "SET/POS/$formatted")
    }

    suspend fun goToPreviousMarker(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_PREV_MARKER)

    suspend fun goToNextMarker(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_NEXT_MARKER)

    suspend fun addMarkerAtPlayhead(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_ADD_MARKER)

    // --- Tempo (BPM) Native Actions ---

    suspend fun tapTempo(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_TAP_TEMPO)

    suspend fun nudgeTempo(profile: ConnectionProfile, actionId: String): Result<String> =
        executeCommand(profile, actionId)

    // --- Track Sends Inspection & Control ---

    suspend fun getTrackSends(
        profile: ConnectionProfile,
        trackIndex: Int,
        sendCount: Int,
        trackNamesByIndex: Map<Int, String>
    ): Result<List<TrackSend>> {
        if (sendCount <= 0) return Result.success(emptyList())
        val query = (0 until sendCount).joinToString(";") { sendIndex ->
            "GET/TRACK/$trackIndex/SEND/$sendIndex"
        }
        return executeCommand(profile, query).map { body ->
            ReaperResponseParser.parseSendResponse(body, trackNamesByIndex)
        }
    }

    suspend fun setTrackSendVolume(
        profile: ConnectionProfile,
        trackIndex: Int,
        sendIndex: Int,
        linearVolume: Float
    ): Result<String> {
        val formatted = AudioMath.formatLinearForReaper(linearVolume)
        return executeCommand(profile, "SET/TRACK/$trackIndex/SEND/$sendIndex/VOL/$formatted")
    }

    suspend fun toggleTrackSendMute(
        profile: ConnectionProfile,
        trackIndex: Int,
        sendIndex: Int
    ): Result<String> =
        executeCommand(profile, "SET/TRACK/$trackIndex/SEND/$sendIndex/MUTE/-1")

    // --- Transport & Global Actions ---

    suspend fun play(profile: ConnectionProfile): Result<String> = executeCommand(profile, CMD_PLAY)
    suspend fun pause(profile: ConnectionProfile): Result<String> = executeCommand(profile, CMD_PAUSE)
    suspend fun stop(profile: ConnectionProfile): Result<String> = executeCommand(profile, CMD_STOP)
    suspend fun stopAndSaveAllRecording(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_STOP_SAVE_ALL)
    suspend fun stopAndDeleteAllRecording(profile: ConnectionProfile): Result<String> =
        executeCommand(profile, CMD_STOP_DELETE_ALL)
    suspend fun record(profile: ConnectionProfile): Result<String> = executeCommand(profile, CMD_RECORD)
    suspend fun toggleRepeat(profile: ConnectionProfile): Result<String> = executeCommand(profile, CMD_TOGGLE_REPEAT)
    suspend fun toggleMetronome(profile: ConnectionProfile): Result<String> = executeCommand(profile, CMD_TOGGLE_METRONOME)
    suspend fun goToStart(profile: ConnectionProfile): Result<String> = executeCommand(profile, CMD_GO_TO_START)
    suspend fun undo(profile: ConnectionProfile): Result<String> = executeCommand(profile, CMD_UNDO)
    suspend fun redo(profile: ConnectionProfile): Result<String> = executeCommand(profile, CMD_REDO)

    // --- Core HTTP Execution ---

    private suspend fun executeCommand(
        profile: ConnectionProfile,
        command: String,
        useUsbTimeouts: Boolean = false
    ): Result<String> =
        withContext(Dispatchers.IO) {
            if (profile.cleanHost.isBlank()) {
                return@withContext Result.failure(IllegalStateException("No host configured"))
            }
            val client = if (useUsbTimeouts) usbHttpClient else httpClient
            try {
                val request = buildRequest(profile, command)
                client.newCall(request).execute().use { response ->
                    if (response.code == 401 || response.code == 403) {
                        return@withContext Result.failure(
                            ReaperAuthException("Authentication required (HTTP ${response.code})")
                        )
                    }
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IOException("HTTP ${response.code}: ${response.message}")
                        )
                    }
                    Result.success(response.body?.string().orEmpty())
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun buildRequest(profile: ConnectionProfile, command: String): Request {
        val url = "http://${profile.cleanHost}:${profile.port}/_/$command"
        val builder = Request.Builder()
            .url(url)
            .header("Connection", "keep-alive")
            .header("Accept", "text/plain")
            .get()

        if (profile.hasCredentials) {
            builder.header(
                "Authorization",
                Credentials.basic(profile.username, profile.password)
            )
        }
        return builder.build()
    }

    class ReaperAuthException(message: String) : IOException(message)

    companion object {
        const val CMD_PLAY = "1007"
        const val CMD_PAUSE = "1008"
        const val CMD_STOP = "1016"
        const val CMD_STOP_SAVE_ALL = "40667"
        const val CMD_STOP_DELETE_ALL = "40668"
        const val CMD_RECORD = "1013"
        const val CMD_TOGGLE_REPEAT = "1068"
        const val CMD_TOGGLE_METRONOME = "40364"
        const val CMD_GO_TO_START = "40042"
        const val CMD_UNDO = "40029"
        const val CMD_REDO = "40030"
        const val CMD_ADD_TRACK_END = "40702"
        const val CMD_PREV_MARKER = "40172"
        const val CMD_NEXT_MARKER = "40173"
        const val CMD_ADD_MARKER = "40157"
        const val CMD_TAP_TEMPO = "1134"
        const val CMD_TEMPO_MINUS_10 = "41132"
        const val CMD_TEMPO_MINUS_1 = "41130"
        const val CMD_TEMPO_MINUS_0_1 = "41138"
        const val CMD_TEMPO_PLUS_0_1 = "41137"
        const val CMD_TEMPO_PLUS_1 = "41129"
        const val CMD_TEMPO_PLUS_10 = "41131"
        const val CMD_SET_LOOP_START = "40222"
        const val CMD_SET_LOOP_END = "40223"
        const val CMD_CLEAR_LOOP = "40635"

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .writeTimeout(2500, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()

        fun defaultUsbOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(1500, TimeUnit.MILLISECONDS)
            .writeTimeout(1500, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
