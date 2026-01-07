//package com.example.player
//
//import android.media.MediaCrypto
//import android.media.MediaDrm
//import android.os.Handler
//import android.os.Looper
//import android.util.Log
//import com.example.drm.RefreshDRMSystem
//import com.example.drm.refreshDrmSystem
//import com.example.drm.refreshOnError
//import com.google.android.exoplayer2.ExoPlayer
//import com.google.android.exoplayer2.MediaItem
//import com.google.android.exoplayer2.PlaybackException
//import com.google.android.exoplayer2.Player
//import java.util.UUID
//
///**
// * Kotlin Usage Examples for RefreshDRMSystem
// *
// * Shows idiomatic Kotlin ways to use the DRM refresh utility
// */
//object RefreshDRMSystemUsageKotlin {
//
//    private const val TAG = "PlayerDRMRecovery"
//    private val WIDEVINE_UUID = UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed")
//
//    /**
//     * EXAMPLE 1: Basic Usage - Kotlin Style
//     */
//    fun example1_BasicRefresh() {
//        // When you get DRM_SYSTEM_ERROR, call this:
//        val success = RefreshDRMSystem.refreshDrmSystem()
//
//        when {
//            success -> {
//                Log.i(TAG, "DRM system refreshed successfully!")
//                retryPlayback()
//            }
//            else -> {
//                Log.e(TAG, "DRM refresh failed, device may need reboot")
//                showUserError("Unable to play protected content")
//            }
//        }
//    }
//
//    /**
//     * EXAMPLE 2: With DSL Configuration
//     */
//    fun example2_WithDSL() {
//        refreshDrmSystem {
//            maxRetries = 3
//            retryDelayMs = 1000
//
//            onSuccess = {
//                Log.i(TAG, "DRM refresh succeeded!")
//                retryPlayback()
//            }
//
//            onFailure = { exception ->
//                Log.e(TAG, "DRM refresh failed: ${exception.message}")
//                showUserError("Cannot play protected content")
//            }
//        }
//    }
//
//    /**
//     * EXAMPLE 3: Extension Function Usage
//     */
//    fun example3_ExtensionFunction(error: Exception) {
//        val mediaDrm = MediaDrm(WIDEVINE_UUID)
//
//        // Use extension function to auto-detect and refresh
//        if (mediaDrm.refreshOnError(error)) {
//            Log.i(TAG, "DRM refreshed, retrying...")
//            retryPlayback()
//        }
//
//        mediaDrm.release()
//    }
//
//    /**
//     * EXAMPLE 4: ExoPlayer Integration - Kotlin Style
//     */
//    class ExoPlayerWithDrmRecovery {
//
//        private var player: ExoPlayer? = null
//        private var currentVideoUrl: String? = null
//        private var hasTriedDrmRefresh = false
//
//        private val playerListener = object : Player.Listener {
//            override fun onPlayerError(error: PlaybackException) {
//                handlePlayerError(error)
//            }
//        }
//
//        fun setupPlayer() {
//            player = ExoPlayer.Builder(context).build().apply {
//                addListener(playerListener)
//            }
//        }
//
//        private fun handlePlayerError(error: PlaybackException) {
//            // Check if it's a DRM error
//            if (error.isDrmSystemError()) {
//                Log.w(TAG, "DRM System Error detected!")
//
//                // Try refresh once per playback session
//                if (!hasTriedDrmRefresh) {
//                    hasTriedDrmRefresh = true
//
//                    Log.i(TAG, "Attempting DRM system refresh...")
//
//                    // Stop current playback
//                    player?.apply {
//                        stop()
//                        clearMediaItems()
//                    }
//
//                    // Refresh DRM system with DSL
//                    refreshDrmSystem {
//                        maxRetries = 2
//                        retryDelayMs = 500
//
//                        onSuccess = {
//                            Log.i(TAG, "DRM refresh succeeded, retrying playback...")
//                            Handler(Looper.getMainLooper()).postDelayed({
//                                currentVideoUrl?.let { playVideo(it) }
//                            }, 500)
//                        }
//
//                        onFailure = {
//                            Log.e(TAG, "DRM refresh failed")
//                            showError("Cannot play protected content. Please restart your device.")
//                        }
//                    }
//                } else {
//                    Log.e(TAG, "Already tried DRM refresh, giving up")
//                    showError("DRM error persists. Please restart your device.")
//                }
//            }
//        }
//
//        private fun PlaybackException.isDrmSystemError(): Boolean {
//            return errorCode == PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR ||
//                   (message?.contains("Cannot cast") == true &&
//                    message?.contains("ICryptoPlugin") == true)
//        }
//
//        fun playVideo(url: String) {
//            currentVideoUrl = url
//            hasTriedDrmRefresh = false // Reset for new video
//
//            val mediaItem = MediaItem.fromUri(url)
//            player?.apply {
//                setMediaItem(mediaItem)
//                prepare()
//                play()
//            }
//        }
//    }
//
//    /**
//     * EXAMPLE 5: Coroutine-Based DRM Management
//     */
//    class CoroutineDrmManager {
//
//        private var mediaDrm: MediaDrm? = null
//        private var mediaCrypto: MediaCrypto? = null
//
//        suspend fun initializeDrm() {
//            runCatching {
//                // Create MediaDrm
//                mediaDrm = MediaDrm(WIDEVINE_UUID).also {
//                    RefreshDRMSystem.trackMediaDrm(it)
//                }
//
//                // Open session
//                val sessionId = mediaDrm?.openSession()
//
//                // Create MediaCrypto
//                mediaCrypto = sessionId?.let {
//                    MediaCrypto(WIDEVINE_UUID, it).also { crypto ->
//                        RefreshDRMSystem.trackMediaCrypto(crypto)
//                    }
//                }
//            }.onFailure { error ->
//                Log.e(TAG, "Failed to initialize DRM", error)
//                handleDrmError()
//            }
//        }
//
//        private fun handleDrmError() {
//            // Refresh will automatically clean up tracked instances
//            RefreshDRMSystem.refreshDrmSystem()
//
//            // Then re-initialize
//            runCatching {
//                kotlinx.coroutines.runBlocking {
//                    initializeDrm()
//                }
//            }.onFailure { e ->
//                Log.e(TAG, "Failed to re-initialize DRM", e)
//            }
//        }
//    }
//
//    /**
//     * EXAMPLE 6: Scoped DRM Management
//     */
//    inline fun <T> withDrmRefresh(block: () -> T): T? {
//        return runCatching {
//            block()
//        }.recoverCatching { error ->
//            if (error.message?.contains("DRM") == true) {
//                Log.w(TAG, "DRM error detected, refreshing...")
//                if (RefreshDRMSystem.refreshDrmSystem()) {
//                    block() // Retry
//                } else {
//                    throw error
//                }
//            } else {
//                throw error
//            }
//        }.getOrNull()
//    }
//
//    /**
//     * EXAMPLE 7: Flow-Based DRM State
//     */
//    class DrmStateManager {
//
//        sealed class DrmState {
//            object Uninitialized : DrmState()
//            object Initializing : DrmState()
//            object Ready : DrmState()
//            data class Error(val exception: Exception) : DrmState()
//            object Refreshing : DrmState()
//        }
//
//        private val _drmState = kotlinx.coroutines.flow.MutableStateFlow<DrmState>(DrmState.Uninitialized)
//        val drmState: kotlinx.coroutines.flow.StateFlow<DrmState> = _drmState
//
//        suspend fun initializeDrm() {
//            _drmState.value = DrmState.Initializing
//
//            runCatching {
//                val drm = MediaDrm(WIDEVINE_UUID)
//                RefreshDRMSystem.trackMediaDrm(drm)
//                _drmState.value = DrmState.Ready
//            }.onFailure { error ->
//                _drmState.value = DrmState.Error(error as Exception)
//                refreshIfNeeded()
//            }
//        }
//
//        private suspend fun refreshIfNeeded() {
//            _drmState.value = DrmState.Refreshing
//
//            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
//                val success = RefreshDRMSystem.refreshDrmSystem()
//
//                if (success) {
//                    initializeDrm()
//                } else {
//                    _drmState.value = DrmState.Error(Exception("DRM refresh failed"))
//                }
//            }
//        }
//    }
//
//    /**
//     * EXAMPLE 8: Proactive DRM Check
//     */
//    fun example8_ProactiveCheck() {
//        // Check DRM system health
//        RefreshDRMSystem.diagnose()
//
//        // Get HAL version info
//        val halInfo = RefreshDRMSystem.getDrmHalVersion()
//        Log.i(TAG, halInfo)
//
//        // If you detect potential issues, refresh preemptively
//        when {
//            halInfo.contains("1.0") || halInfo.contains("unavailable") -> {
//                Log.w(TAG, "Detected potential HAL compatibility issue")
//                Log.i(TAG, "Performing proactive DRM refresh...")
//                RefreshDRMSystem.refreshDrmSystem()
//            }
//        }
//    }
//
//    /**
//     * EXAMPLE 9: Chain of Responsibility Pattern
//     */
//    class DrmErrorHandler {
//
//        private val handlers = listOf<(Exception) -> Boolean>(
//            ::handleMediaDrmResetException,
//            ::handleHalVersionMismatch,
//            ::handleGenericDrmError
//        )
//
//        fun handleError(error: Exception): Boolean {
//            return handlers.any { it(error) }
//        }
//
//        private fun handleMediaDrmResetException(error: Exception): Boolean {
//            if (error.message?.contains("MediaDrmResetException") == true) {
//                Log.w(TAG, "MediaDrmResetException detected")
//                return RefreshDRMSystem.refreshDrmSystem()
//            }
//            return false
//        }
//
//        private fun handleHalVersionMismatch(error: Exception): Boolean {
//            if (error.message?.contains("Cannot cast") == true &&
//                error.message?.contains("ICryptoPlugin") == true) {
//                Log.w(TAG, "HAL version mismatch detected")
//                return RefreshDRMSystem.refreshDrmSystem()
//            }
//            return false
//        }
//
//        private fun handleGenericDrmError(error: Exception): Boolean {
//            if (error.message?.contains("DRM") == true) {
//                Log.w(TAG, "Generic DRM error detected")
//                return RefreshDRMSystem.refreshDrmSystem()
//            }
//            return false
//        }
//    }
//
//    /**
//     * EXAMPLE 10: Application Startup Check - Kotlin
//     */
//    object AppStartupDrmCheck {
//
//        fun performStartupDrmCheck() {
//            Log.i(TAG, "Performing startup DRM health check...")
//
//            // Get HAL version info
//            val halInfo = RefreshDRMSystem.getDrmHalVersion()
//            Log.i(TAG, halInfo)
//
//            // Check if DRM is working
//            val drmHealthy = checkDrmHealth()
//
//            when {
//                drmHealthy -> {
//                    Log.i(TAG, "✓ DRM system is healthy")
//                }
//                else -> {
//                    Log.w(TAG, "DRM system unhealthy, performing refresh...")
//                    val fixed = RefreshDRMSystem.refreshDrmSystem()
//
//                    when {
//                        fixed -> Log.i(TAG, "✓ DRM system fixed and ready")
//                        else -> {
//                            Log.e(TAG, "✗ DRM system could not be fixed")
//                            // Maybe show a warning to user that DRM content won't work
//                        }
//                    }
//                }
//            }
//        }
//
//        private fun checkDrmHealth(): Boolean {
//            var testDrm: MediaDrm? = null
//            return runCatching {
//                testDrm = MediaDrm(WIDEVINE_UUID)
//                val sessionId = testDrm?.openSession()
//
//                sessionId?.let {
//                    testDrm?.closeSession(it)
//                    true
//                } ?: false
//            }.getOrElse { e ->
//                Log.w(TAG, "DRM health check failed: ${e.message}")
//                false
//            }.also {
//                testDrm?.runCatching { release() }
//            }
//        }
//    }
//
//    // Helper methods
//    private fun retryPlayback() {
//        // Your retry logic
//    }
//
//    private fun showUserError(message: String) {
//        // Show error to user
//    }
//
//    private fun showError(message: String) {
//        // Show error dialog
//    }
//}
//
///**
// * BONUS: Compose Integration Example
// */
//@androidx.compose.runtime.Composable
//fun DrmStatusIndicator(drmStateManager: RefreshDRMSystemUsageKotlin.DrmStateManager) {
//    val drmState by drmStateManager.drmState.collectAsState()
//
//    when (val state = drmState) {
//        is RefreshDRMSystemUsageKotlin.DrmStateManager.DrmState.Uninitialized -> {
//            // Show uninitialized UI
//        }
//        is RefreshDRMSystemUsageKotlin.DrmStateManager.DrmState.Initializing -> {
//            // Show loading
//            CircularProgressIndicator()
//        }
//        is RefreshDRMSystemUsageKotlin.DrmStateManager.DrmState.Ready -> {
//            // Show ready status
//            Text("DRM Ready ✓", color = Color.Green)
//        }
//        is RefreshDRMSystemUsageKotlin.DrmStateManager.DrmState.Error -> {
//            // Show error with retry
//            Column {
//                Text("DRM Error: ${state.exception.message}", color = Color.Red)
//                Button(onClick = {
//                    kotlinx.coroutines.GlobalScope.launch {
//                        drmStateManager.initializeDrm()
//                    }
//                }) {
//                    Text("Retry")
//                }
//            }
//        }
//        is RefreshDRMSystemUsageKotlin.DrmStateManager.DrmState.Refreshing -> {
//            // Show refreshing
//            CircularProgressIndicator()
//            Text("Refreshing DRM System...")
//        }
//    }
//}
//
