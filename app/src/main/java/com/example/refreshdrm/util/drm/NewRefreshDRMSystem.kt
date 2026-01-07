package com.example.refreshdrm.util.drm

import android.media.MediaDrm
import android.media.NotProvisionedException
import android.media.UnsupportedSchemeException
import android.util.Log
import java.util.UUID

object NewRefreshDRMSystem {
    const val TAG = "NewRefreshDRMSystem"
    private val WIDEVINE_UUID = UUID(-1301668207276963122L, -6645017420763422227L)

    fun refresh() {
        var testDrm: MediaDrm? = null
        try {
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
                } else {
                    Log.e(TAG, "✗ DRM verification failed - cannot open session")
                }
            } catch (e: NotProvisionedException) {
                Log.w(TAG, "Device not provisioned, attempting to provision...")
                e.printStackTrace()

            }

        } catch (e: NotProvisionedException) {
            Log.e(TAG, "✗ DRM verification failed - device not provisioned", e)
            // Try to provision if we still have the MediaDrm instance

        } catch (e: Exception) {
            Log.e(TAG, "✗ DRM verification failed", e)
        } finally {
            testDrm?.runCatching {
                close()
            }?.onFailure { e ->
                Log.w(TAG, "Error releasing test DRM instance", e)
            }
        }
    }
}