package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackendTier
import com.example.data.LsrChecklist
import com.example.data.OnboardingUserDraft
import com.example.data.ProjectSetupConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("HSSE Tech", appName)
  }

  @Test
  fun `verify checklist items are loaded`() {
    val items = LsrChecklist.items
    assertTrue(items.isNotEmpty())
    assertEquals(42, items.size)
  }

  @Test
  fun `project setup config serializes and deserializes round trip`() {
    val original = ProjectSetupConfig(
      projectName = "Offshore Rig Bravo",
      projectCode = "ORB-2026",
      backendTier = BackendTier.GROWTH_CLOUDFLARE,
      gatewayUrl = "https://app.hsse.tech",
      clientId = "rig-bravo",
      locations = listOf("Platform 04", "Main Jetty"),
      companies = listOf("HSSE Tech Offshore", "PT Zakum"),
      users = listOf(
        OnboardingUserDraft("Rully", "rully@hsse.tech", "Lead HSE Inspector", "HSSE Tech Offshore")
      ),
      updatedAt = 1_750_000_000_000L
    )
    val restored = ProjectSetupConfig.fromJsonString(original.toJsonString())
    assertNotNull(restored)
    assertEquals("Offshore Rig Bravo", restored?.projectName)
    assertEquals("ORB-2026", restored?.projectCode)
    assertEquals(BackendTier.GROWTH_CLOUDFLARE, restored?.backendTier)
    assertEquals("https://app.hsse.tech", restored?.gatewayUrl)
    assertEquals("rig-bravo", restored?.clientId)
    assertEquals(listOf("Platform 04", "Main Jetty"), restored?.locations)
    assertEquals(listOf("HSSE Tech Offshore", "PT Zakum"), restored?.companies)
    assertEquals(1, restored?.users?.size)
    assertEquals("Rully", restored?.users?.first()?.name)
  }
}

