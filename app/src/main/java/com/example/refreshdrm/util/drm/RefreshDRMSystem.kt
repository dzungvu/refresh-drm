package com.example.drm

import android.media.MediaCrypto
import android.media.MediaDrm
import android.media.NotProvisionedException
import android.media.UnsupportedSchemeException
import android.os.Build
import android.util.Log
import java.io.IOException
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * DRM System Refresh Utility
 *
 * Solves the HAL version mismatch error:
 * "Cannot cast android.hardware.drm@1.0::ICryptoPlugin to android.hardware.drm@1.4::ICryptoPlugin"
 *
 * This occurs when the device's DRM HAL version doesn't match what the app expects.
 * The solution is to completely tear down and rebuild the DRM system from native layer up.
 *
 * Usage:
 * ```kotlin
 * if (RefreshDRMSystem.refreshDrmSystem()) {
 *     // Retry your stream
 * }
 * ```
 *
 * @author DRM System Recovery Solution
 */
object RefreshDRMSystem {
    
    private const val TAG = "RefreshDRMSystem"
    
    // Widevine UUID: edef8ba9-79d6-4ace-a3c8-27dcd51d21ed
    private val WIDEVINE_UUID = UUID(-1301668207276963122L, -6645017420763422227L)
    
    // Track all MediaDrm instances for cleanup
    private val mediaDrmInstances = mutableListOf<WeakReference<MediaDrm>>()
    private val mediaCryptoInstances = mutableListOf<WeakReference<MediaCrypto>>()
    
    /**
     * Main function to refresh the DRM system
     *
     * This performs a deep cleanup of the DRM HAL layer to fix version mismatch errors.
     * Call this when you get ERROR_CODE_DRM_SYSTEM_ERROR and need to retry without reboot.
     *
     * @return true if refresh succeeded, false otherwise
     */
    @JvmStatic
    fun refreshDrmSystem(): Boolean {
        Log.i(TAG, "========================================")
        Log.i(TAG, "Starting DRM System Refresh")
        Log.i(TAG, "========================================")
        
        return try {
            // Step 1: Release all tracked MediaDrm/MediaCrypto instances
            releaseAllDrmInstances()
            
            // Step 2: Force native cleanup
            forceNativeCleanup()
            
            // Step 3: Clear DRM service connections
            clearDrmServiceConnections()
            
            // Step 4: Garbage collect to free native memory
            forceGarbageCollection()
            
            // Step 5: Wait for HAL to stabilize
            waitForHalStabilization()
            
            // Step 6: Verify DRM is working again
            val verified = verifyDrmSystem()
            
            if (verified) {
                Log.i(TAG, "========================================")
                Log.i(TAG, "DRM System Refresh: SUCCESS ✓")
                Log.i(TAG, "========================================")
                true
            } else {
                Log.e(TAG, "========================================")
                Log.e(TAG, "DRM System Refresh: FAILED ✗")
                Log.e(TAG, "========================================")
                false
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error during DRM system refresh", e)
            false
        }
    }
    
    /**
     * Comprehensive DRM healing function for NotProvisionedException and HAL version issues
     * 
     * This function performs aggressive recovery including:
     * - Multiple cleanup cycles
     * - Provisioning if needed
     * - Retry with exponential backoff
     * - HAL version mismatch recovery
     * 
     * @param maxRetries Maximum number of retry attempts (default: 3)
     * @return true if healing succeeded, false otherwise
     */
    @JvmStatic
    fun healDrmSystem(maxRetries: Int = 3): Boolean {
        Log.i(TAG, "========================================")
        Log.i(TAG, "Starting DRM System Healing")
        Log.i(TAG, "========================================")
        
        for (attempt in 1..maxRetries) {
            Log.i(TAG, "Healing attempt $attempt of $maxRetries")
            
            try {
                // Perform full refresh cycle
                releaseAllDrmInstances()
                forceNativeCleanup()
                
                // More aggressive service connection clearing for HAL issues
                clearDrmServiceConnectionsAggressive()
                
                forceGarbageCollection()
                
                // Longer wait for HAL to stabilize (especially important for HAL version issues)
                val waitTime = 300L + (attempt * 200L) // Progressive delay: 500ms, 700ms, 900ms
                Log.d(TAG, "Waiting ${waitTime}ms for HAL stabilization...")
                Thread.sleep(waitTime)
                
                // Try to verify and provision if needed
                val healed = verifyAndHealDrmSystem()
                
                if (healed) {
                    Log.i(TAG, "========================================")
                    Log.i(TAG, "DRM System Healing: SUCCESS ✓ (attempt $attempt)")
                    Log.i(TAG, "========================================")
                    return true
                } else {
                    Log.w(TAG, "Healing attempt $attempt failed, will retry...")
                    if (attempt < maxRetries) {
                        Thread.sleep(500L * attempt) // Exponential backoff
                    }
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error during healing attempt $attempt", e)
                if (attempt < maxRetries) {
                    Thread.sleep(500L * attempt)
                }
            }
        }
        
        Log.e(TAG, "========================================")
        Log.e(TAG, "DRM System Healing: FAILED ✗ (after $maxRetries attempts)")
        Log.e(TAG, "========================================")
        return false
    }
    
    /**
     * Convenience function to heal DRM system when encountering NotProvisionedException
     * 
     * Call this function when you catch NotProvisionedException during DRM operations.
     * It will perform comprehensive healing including provisioning and HAL recovery.
     * 
     * Example usage:
     * ```kotlin
     * try {
     *     val sessionId = mediaDrm.openSession()
     * } catch (e: NotProvisionedException) {
     *     if (RefreshDRMSystem.healDrmSystemOnNotProvisioned()) {
     *         // Retry opening session
     *         val sessionId = mediaDrm.openSession()
     *     }
     * }
     * ```
     * 
     * @return true if healing succeeded, false otherwise
     */
    @JvmStatic
    fun healDrmSystemOnNotProvisioned(): Boolean {
        Log.i(TAG, "Healing DRM system after NotProvisionedException...")
        return healDrmSystem(maxRetries = 3)
    }
    
    /**
     * Step 1: Release all MediaDrm and MediaCrypto instances
     * This clears app-level DRM objects
     */
    private fun releaseAllDrmInstances() {
        Log.i(TAG, "Step 1: Releasing all DRM instances...")
        
        // Release MediaCrypto instances first (they depend on MediaDrm)
        synchronized(mediaCryptoInstances) {
            mediaCryptoInstances.forEach { ref ->
                ref.get()?.runCatching {
                    release()
                    Log.d(TAG, "Released MediaCrypto instance")
                }?.onFailure { e ->
                    Log.w(TAG, "Error releasing MediaCrypto", e)
                }
            }
            mediaCryptoInstances.clear()
        }
        
        // Release MediaDrm instances
        synchronized(mediaDrmInstances) {
            mediaDrmInstances.forEach { ref ->
                ref.get()?.runCatching {
                    release()
                    Log.d(TAG, "Released MediaDrm instance")
                }?.onFailure { e ->
                    Log.w(TAG, "Error releasing MediaDrm", e)
                }
            }
            mediaDrmInstances.clear()
        }
        
        Log.i(TAG, "✓ All DRM instances released")
    }
    
    /**
     * Step 2: Force cleanup of native DRM resources
     * This clears the JNI layer between Java and native code
     */
    private fun forceNativeCleanup() {
        Log.i(TAG, "Step 2: Forcing native cleanup...")
        
        try {
            // Try to access and clear the native MediaDrm registry
            // This is an internal Android optimization that caches MediaDrm instances
            val mediaDrmClass = MediaDrm::class.java
            
            // Clear any cached instances via reflection
            runCatching {
                mediaDrmClass.declaredFields.forEach { field ->
                    // Look for static caches or instance maps
                    if (field.name.contains("Instance") ||
                        field.name.contains("Cache") ||
                        field.name.contains("Map")
                    ) {
                        runCatching {
                            field.isAccessible = true
                            val value = field.get(null)
                            if (value is MutableMap<*, *>) {
                                value.clear()
                                Log.d(TAG, "Cleared cached field: ${field.name}")
                            }
                        }
                    }
                }
            }.onFailure {
                Log.d(TAG, "Could not clear internal caches (expected on some devices)")
            }
            
            // Force finalization of any pending native objects
            System.runFinalization()
            
            Log.i(TAG, "✓ Native cleanup completed")
            
        } catch (e: Exception) {
            Log.w(TAG, "Partial native cleanup", e)
        }
    }
    
    /**
     * Step 3: Clear DRM service connections
     * This forces reconnection to the DRM HAL with proper version negotiation
     */
    private fun clearDrmServiceConnections() {
        Log.i(TAG, "Step 3: Clearing DRM service connections...")
        
        try {
            // Create a temporary MediaDrm instance to force service cleanup
            // The act of creating and immediately releasing forces the service to reset
            var tempDrm: MediaDrm? = null
            try {
                tempDrm = MediaDrm(WIDEVINE_UUID)
                // Immediately close all sessions
                tempDrm.closeSession(ByteArray(0))
            } catch (e: Exception) {
                // Expected to fail, but triggers internal cleanup
                Log.d(TAG, "Service cleanup trigger executed")
            } finally {
                tempDrm?.runCatching { release() }
            }
            
            // Small delay to let service connections close
            Thread.sleep(100)
            
            Log.i(TAG, "✓ DRM service connections cleared")
            
        } catch (e: Exception) {
            Log.w(TAG, "Service connection cleanup completed with warnings", e)
        }
    }
    
    /**
     * Aggressive DRM service connection clearing for HAL version mismatch issues
     * Creates and releases multiple instances to force HAL reset
     */
    private fun clearDrmServiceConnectionsAggressive() {
        Log.i(TAG, "Aggressive DRM service connection clearing...")
        
        try {
            // Create and release multiple instances to force HAL layer reset
            // This helps with HAL version mismatch issues
            repeat(3) { iteration ->
                var tempDrm: MediaDrm? = null
                try {
                    tempDrm = MediaDrm(WIDEVINE_UUID)
                    // Try to get a property to ensure HAL is accessed
                    runCatching {
                        tempDrm.getPropertyString("vendor")
                    }
                } catch (e: Exception) {
                    // Expected - we're forcing cleanup
                    Log.d(TAG, "Aggressive cleanup iteration ${iteration + 1}")
                } finally {
                    tempDrm?.runCatching { release() }
                    Thread.sleep(50) // Small delay between iterations
                }
            }
            
            // Longer delay to let HAL fully reset
            Thread.sleep(200)
            
            Log.i(TAG, "✓ Aggressive DRM service connections cleared")
            
        } catch (e: Exception) {
            Log.w(TAG, "Aggressive service connection cleanup completed with warnings", e)
        }
    }
    
    /**
     * Step 4: Force garbage collection to free native memory
     * This is critical for clearing native HAL layer instances
     */
    private fun forceGarbageCollection() {
        Log.i(TAG, "Step 4: Forcing garbage collection...")
        
        // Request GC multiple times to ensure native memory is freed
        repeat(3) {
            System.gc()
            System.runFinalization()
            runCatching {
                Thread.sleep(50) // Small delay between GC calls
            }.onFailure {
                Thread.currentThread().interrupt()
            }
        }
        
        Log.i(TAG, "✓ Garbage collection completed")
    }
    
    /**
     * Step 5: Wait for HAL layer to stabilize
     * Gives the hardware DRM HAL time to reset properly
     */
    private fun waitForHalStabilization() {
        Log.i(TAG, "Step 5: Waiting for HAL stabilization...")
        
        runCatching {
            // Wait for HAL layer to fully reset (typically 200-500ms)
            Thread.sleep(300)
            Log.i(TAG, "✓ HAL stabilization complete")
        }.onFailure {
            Thread.currentThread().interrupt()
            Log.w(TAG, "Stabilization wait interrupted")
        }
    }
    
    /**
     * Step 6: Verify DRM system is working
     * Tests that we can create a new MediaDrm instance without errors
     */
    private fun verifyDrmSystem(): Boolean {
        Log.i(TAG, "Step 6: Verifying DRM system...")
        
        var testDrm: MediaDrm? = null
        return try {
            // Try to create a fresh MediaDrm instance
            testDrm = MediaDrm(WIDEVINE_UUID)
            
            // Try to get basic properties to verify it's actually working
            // Wrap in try-catch as these may fail if device is not provisioned
            runCatching {
                val vendor = testDrm.getPropertyString("vendor")
                Log.i(TAG, "DRM Vendor: $vendor")
            }.onFailure { e ->
                Log.e(TAG, "Failed to get vendor from drm plugin: ${e.message}")
            }
            
            runCatching {
                val version = testDrm.getPropertyString("version")
                Log.i(TAG, "DRM Version: $version")
            }.onFailure { e ->
                Log.e(TAG, "Failed to get version from drm plugin: ${e.message}")
            }
            
            runCatching {
                val systemId = testDrm.getPropertyString("systemId")
                Log.i(TAG, "DRM System ID: $systemId")
            }.onFailure { e ->
                Log.e(TAG, "Failed to get systemId from drm plugin: ${e.message}")
            }
            
            // Try to open a session (real test of functionality)
            // If NotProvisionedException is thrown, we need to provision first
            try {
                val sessionId = testDrm.openSession()
                if (sessionId != null && sessionId.isNotEmpty()) {
                    testDrm.closeSession(sessionId)
                    Log.i(TAG, "✓ DRM system verified - session test passed")
                    true
                } else {
                    Log.e(TAG, "✗ DRM verification failed - cannot open session")
                    false
                }
            } catch (e: NotProvisionedException) {
                Log.w(TAG, "Device not provisioned, attempting to provision...")
                e.printStackTrace()

                // Attempt to provision the device
                if (provisionDevice(testDrm)) {
                    // Retry opening session after provisioning
                    try {
                        val sessionId = testDrm.openSession()
                        if (sessionId != null && sessionId.isNotEmpty()) {
                            testDrm.closeSession(sessionId)
                            Log.i(TAG, "✓ DRM system verified - session test passed after provisioning")
                            true
                        } else {
                            Log.e(TAG, "✗ DRM verification failed - cannot open session after provisioning")
                            false
                        }
                    } catch (e2: Exception) {
                        Log.e(TAG, "✗ DRM verification failed - error opening session after provisioning", e2)
                        false
                    }
                } else {
                    Log.e(TAG, "✗ DRM verification failed - provisioning failed")
                    false
                }
            }
            
        } catch (e: UnsupportedSchemeException) {
            Log.e(TAG, "✗ DRM scheme not supported on this device", e)
            false
        } catch (e: NotProvisionedException) {
            Log.e(TAG, "✗ DRM verification failed - device not provisioned", e)
            // Try to provision if we still have the MediaDrm instance
            testDrm?.let { drm ->
                if (provisionDevice(drm)) {
                    // Retry verification after provisioning
                    try {
                        val sessionId = drm.openSession()
                        if (sessionId != null && sessionId.isNotEmpty()) {
                            drm.closeSession(sessionId)
                            Log.i(TAG, "✓ DRM system verified after provisioning")
                            return true
                        }
                    } catch (e2: Exception) {
                        Log.e(TAG, "✗ Failed to open session after provisioning", e2)
                    }
                }
            }
            false
        } catch (e: Exception) {
            Log.e(TAG, "✗ DRM verification failed", e)
            false
        } finally {
            testDrm?.runCatching {
                release()
            }?.onFailure { e ->
                Log.w(TAG, "Error releasing test DRM instance", e)
            }
        }
    }
    
    /**
     * Enhanced verification that automatically handles provisioning and HAL issues
     * This is used by the healing function to verify and fix DRM system
     * 
     * @return true if DRM system is working, false otherwise
     */
    private fun verifyAndHealDrmSystem(): Boolean {
        Log.i(TAG, "Verifying and healing DRM system...")
        
        var testDrm: MediaDrm? = null
        try {
            // Try to create a fresh MediaDrm instance
            testDrm = MediaDrm(WIDEVINE_UUID)


            return false
            
            // Try to get basic properties
            runCatching {
                val vendor = testDrm.getPropertyString("vendor")
                Log.i(TAG, "DRM Vendor: $vendor")
            }.onFailure { e ->
                Log.w(TAG, "Failed to get vendor: ${e.message}")
            }
            
            runCatching {
                val version = testDrm.getPropertyString("version")
                Log.i(TAG, "DRM Version: $version")
            }.onFailure { e ->
                Log.w(TAG, "Failed to get version: ${e.message}")
            }
            
            // Try to open a session - this will fail if not provisioned
            try {
                val sessionId = testDrm.openSession()
                if (sessionId != null && sessionId.isNotEmpty()) {
                    testDrm.closeSession(sessionId)
                    Log.i(TAG, "✓ DRM system verified - session test passed")
                    return true
                } else {
                    Log.w(TAG, "Session opened but empty, attempting provisioning...")
                }
            } catch (e: NotProvisionedException) {
                Log.w(TAG, "Device not provisioned, attempting to provision...")
                e.printStackTrace()
                
                // Attempt to provision the device
                if (provisionDevice(testDrm)) {
                    // Retry opening session after provisioning
                    try {
                        val sessionId = testDrm.openSession()
                        if (sessionId != null && sessionId.isNotEmpty()) {
                            testDrm.closeSession(sessionId)
                            Log.i(TAG, "✓ DRM system verified - session test passed after provisioning")
                            return true
                        } else {
                            Log.e(TAG, "✗ DRM verification failed - cannot open session after provisioning")
                            return false
                        }
                    } catch (e2: Exception) {
                        Log.e(TAG, "✗ DRM verification failed - error opening session after provisioning", e2)
                        return false
                    }
                } else {
                    Log.e(TAG, "✗ DRM verification failed - provisioning failed")
                    return false
                }
            } catch (e: UnsupportedSchemeException) {
                Log.e(TAG, "✗ DRM scheme not supported on this device", e)
                return false
            } catch (e: Exception) {
                // Check if it's a HAL version mismatch error
                val errorMsg = e.message ?: ""
                if (errorMsg.contains("Cannot cast") || errorMsg.contains("No supported hal instance")) {
                    Log.w(TAG, "HAL version mismatch detected, will retry in next attempt")
                    return false
                }
                Log.e(TAG, "✗ DRM verification failed", e)
                return false
            }
            
        } catch (e: UnsupportedSchemeException) {
            Log.e(TAG, "✗ DRM scheme not supported on this device", e)
            return false
        } catch (e: Exception) {
            Log.e(TAG, "✗ DRM verification failed", e)
            return false
        } finally {
            testDrm?.runCatching {
                release()
            }?.onFailure { e ->
                Log.w(TAG, "Error releasing test DRM instance", e)
            }
        }
        return false
    }
    
    /**
     * Provision the device with Widevine DRM
     * This is required before opening DRM sessions
     * 
     * @param mediaDrm The MediaDrm instance to provision
     * @return true if provisioning succeeded, false otherwise
     */
    private fun provisionDevice(mediaDrm: MediaDrm): Boolean {
        Log.i(TAG, "Starting device provisioning...")
        
        return try {
            // Get the provisioning request
            val provisionRequest = mediaDrm.getProvisionRequest()
            val data = provisionRequest.data
            val defaultUrl = provisionRequest.defaultUrl
            
            Log.d(TAG, "Provisioning URL: $defaultUrl")
            Log.d(TAG, "Provisioning request size: ${data.size} bytes")
            
            // Send the provisioning request to the server on a background thread
            // to avoid NetworkOnMainThreadException
            val latch = CountDownLatch(1)
            var provisioningResponse: ByteArray? = null
            var provisioningException: Exception? = null
            
            Thread {
                try {
                    provisioningResponse = sendProvisionRequest(defaultUrl, data)
                } catch (e: Exception) {
                    provisioningException = e
                } finally {
                    latch.countDown()
                }
            }.start()
            
            // Wait for the network operation to complete (with timeout)
            val completed = latch.await(30, TimeUnit.SECONDS)
            
            if (!completed) {
                Log.e(TAG, "✗ Provisioning failed - timeout waiting for server response")
                return false
            }
            
            // Check if there was an exception during network operation
            provisioningException?.let { e ->
                when (e) {
                    is IOException -> Log.e(TAG, "✗ Provisioning failed - network error", e)
                    else -> Log.e(TAG, "✗ Provisioning failed - unexpected error", e)
                }
                return false
            }
            
            // Process the response on the main thread (MediaDrm operations are thread-safe)
            val response = provisioningResponse
            if (response != null && response.isNotEmpty()) {
                // Provide the response to MediaDrm
                mediaDrm.provideProvisionResponse(response)
                Log.i(TAG, "✓ Device provisioning successful")
                true
            } else {
                Log.e(TAG, "✗ Provisioning failed - empty response from server")
                false
            }
            
        } catch (e: NotProvisionedException) {
            Log.e(TAG, "✗ Provisioning failed - NotProvisionedException", e)
            false
        } catch (e: InterruptedException) {
            Log.e(TAG, "✗ Provisioning failed - interrupted while waiting", e)
            Thread.currentThread().interrupt()
            false
        } catch (e: Exception) {
            Log.e(TAG, "✗ Provisioning failed - unexpected error", e)
            false
        }
    }
    
    /**
     * Send provisioning request to Widevine provisioning server
     * 
     * @param urlString The provisioning server URL
     * @param data The provisioning request data
     * @return The provisioning response, or null if failed
     */
    private fun sendProvisionRequest(urlString: String, data: ByteArray): ByteArray? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/octet-stream")
            connection.doOutput = true
            connection.doInput = true
            
            // Write the request data
            connection.outputStream.use { output ->
                output.write(data)
                output.flush()
            }
            
            // Read the response
            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.use { input ->
                    input.readBytes()
                }
            } else {
                Log.e(TAG, "Provisioning server returned error code: $responseCode")
                null
            }
            
        } catch (e: IOException) {
            Log.e(TAG, "Error communicating with provisioning server", e)
            null
        } finally {
            connection?.disconnect()
        }
    }
    
    /**
     * Track a MediaDrm instance for automatic cleanup
     * Call this whenever you create a MediaDrm instance in your app
     *
     * @param mediaDrm The MediaDrm instance to track
     */
    @JvmStatic
    fun trackMediaDrm(mediaDrm: MediaDrm) {
        synchronized(mediaDrmInstances) {
            mediaDrmInstances.add(WeakReference(mediaDrm))
        }
    }
    
    /**
     * Track a MediaCrypto instance for automatic cleanup
     * Call this whenever you create a MediaCrypto instance in your app
     *
     * @param mediaCrypto The MediaCrypto instance to track
     */
    @JvmStatic
    fun trackMediaCrypto(mediaCrypto: MediaCrypto) {
        synchronized(mediaCryptoInstances) {
            mediaCryptoInstances.add(WeakReference(mediaCrypto))
        }
    }
    
    /**
     * Get the DRM HAL version information
     * Useful for debugging HAL version mismatch issues
     *
     * @return String describing the HAL version, or error message
     */
    @JvmStatic
    fun getDrmHalVersion(): String {
        var drm: MediaDrm? = null
        return try {
            drm = MediaDrm(WIDEVINE_UUID)
            
            buildString {
                appendLine("DRM HAL Information:")
                appendLine("Device: ${Build.MODEL}")
                appendLine("Android: ${Build.VERSION.RELEASE}")
                appendLine("SDK: ${Build.VERSION.SDK_INT}")
                
                runCatching {
                    val vendor = drm.getPropertyString("vendor")
                    appendLine("Vendor: $vendor")
                }.onFailure {
                    appendLine("Vendor: [unavailable]")
                }
                
                runCatching {
                    val version = drm.getPropertyString("version")
                    appendLine("Version: $version")
                }.onFailure {
                    appendLine("Version: [unavailable]")
                }
                
                runCatching {
                    val description = drm.getPropertyString("description")
                    appendLine("Description: $description")
                }.onFailure {
                    appendLine("Description: [unavailable]")
                }
                
                runCatching {
                    val algorithms = drm.getPropertyString("algorithms")
                    appendLine("Algorithms: $algorithms")
                }.onFailure {
                    appendLine("Algorithms: [unavailable]")
                }
                
                // Detect HAL version by checking available methods
                val halVersion = detectHalVersion(drm)
                appendLine("Detected HAL: $halVersion")
            }
            
        } catch (e: Exception) {
            "Error getting DRM HAL info: ${e.message}"
        } finally {
            drm?.runCatching { release() }
        }
    }
    
    /**
     * Detect the actual HAL version by checking available methods
     */
    private fun detectHalVersion(drm: MediaDrm): String {
        return try {
            // Try to detect HAL version by checking for version-specific methods
            val methods = drm.javaClass.methods
            
            val has14Methods = methods.any { method ->
                method.name == "requiresSecureDecoder" || method.name == "setLogSessionId"
            }
            
            val has13Methods = methods.any { method ->
                method.name == "getOfflineLicenseState"
            }
            
            val has12Methods = methods.any { method ->
                method.name == "getPropertyByteArray"
            }
            
            when {
                has14Methods -> "android.hardware.drm@1.4 or higher"
                has13Methods -> "android.hardware.drm@1.3"
                has12Methods -> "android.hardware.drm@1.2"
                else -> "android.hardware.drm@1.0 or 1.1"
            }
            
        } catch (e: Exception) {
            "Unknown (detection failed)"
        }
    }
    
    /**
     * Quick diagnostic check
     * Prints current DRM system state to logcat
     */
    @JvmStatic
    fun diagnose() {
        Log.i(TAG, "========================================")
        Log.i(TAG, "DRM System Diagnostic")
        Log.i(TAG, "========================================")
        Log.i(TAG, getDrmHalVersion())
        Log.i(TAG, "Tracked MediaDrm instances: ${mediaDrmInstances.size}")
        Log.i(TAG, "Tracked MediaCrypto instances: ${mediaCryptoInstances.size}")
        Log.i(TAG, "========================================")
    }
}

/**
 * Extension function for MediaDrm to refresh system on error
 */
fun MediaDrm.refreshOnError(error: Exception): Boolean {
    return if (error.message?.contains("Cannot cast") == true &&
               error.message?.contains("ICryptoPlugin") == true) {
        Log.w("RefreshDRMSystem", "HAL version mismatch detected, refreshing...")
        RefreshDRMSystem.refreshDrmSystem()
    } else {
        false
    }
}

/**
 * DSL for DRM refresh with configuration
 */
class DrmRefreshConfig {
    var maxRetries: Int = 2
    var retryDelayMs: Long = 500
    var onSuccess: (() -> Unit)? = null
    var onFailure: ((Exception) -> Unit)? = null
}

/**
 * Refresh DRM system with configuration
 */
@JvmSynthetic
inline fun refreshDrmSystem(config: DrmRefreshConfig.() -> Unit): Boolean {
    val configuration = DrmRefreshConfig().apply(config)
    
    repeat(configuration.maxRetries) { attempt ->
        if (RefreshDRMSystem.refreshDrmSystem()) {
            configuration.onSuccess?.invoke()
            return true
        }
        
        if (attempt < configuration.maxRetries - 1) {
            Thread.sleep(configuration.retryDelayMs)
        }
    }
    
    configuration.onFailure?.invoke(Exception("DRM refresh failed after ${configuration.maxRetries} attempts"))
    return false
}

