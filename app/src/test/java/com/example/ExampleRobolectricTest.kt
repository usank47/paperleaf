package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Paperleaf and manifest has no internet permission`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Paperleaf", appName)

        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS
        )
        val permissions = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse(
            "Offline Paperleaf must not request INTERNET permission",
            permissions.contains(android.Manifest.permission.INTERNET)
        )
        assertFalse(
            "Offline Paperleaf must not request ACCESS_NETWORK_STATE permission",
            permissions.contains(android.Manifest.permission.ACCESS_NETWORK_STATE)
        )
    }
}
