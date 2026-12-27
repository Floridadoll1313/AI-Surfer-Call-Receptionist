package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CallEntity
import com.example.integrations.BusinessPhonesConfig
import com.example.integrations.EscalationTriggerConfig
import com.example.integrations.GitHubWebsiteConfig
import com.example.integrations.HubSpotClient
import com.example.integrations.HubSpotConfig
import com.example.integrations.HubSpotConnectionState
import com.example.integrations.HubSpotCreateCallRequestDto
import com.example.integrations.HubSpotCrmApi
import com.example.integrations.HubSpotListResponseDto
import com.example.integrations.HubSpotObjectDto
import com.example.integrations.HubSpotPropertiesRequestDto
import com.example.integrations.HubSpotSearchRequestDto
import com.example.integrations.HubSpotSearchResponseDto
import com.example.integrations.HubSpotSyncStore
import com.example.integrations.IntegrationPrefsStore
import com.example.integrations.SupabaseConfig
import com.example.integrations.SupabaseSchemaGenerator
import com.example.integrations.SupabaseWaveAuditLeadDto
import com.example.integrations.TeamSetupCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HubSpotAndTeamDefaultsTest {

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    HubSpotSyncStore.clearAll(context)
  }

  private class FakeHubSpotCrmApi(
    var existingContactId: String? = null
  ) : HubSpotCrmApi {
    var lastSearch: HubSpotSearchRequestDto? = null
    var lastCreatedContact: HubSpotPropertiesRequestDto? = null
    var lastUpdatedContactId: String? = null
    var lastCreatedCall: HubSpotCreateCallRequestDto? = null

    override suspend fun pingContacts(bearer: String, limit: Int): Response<HubSpotListResponseDto> {
      return Response.success(HubSpotListResponseDto(results = listOf(HubSpotObjectDto(id = "1"))))
    }

    override suspend fun searchContacts(
      bearer: String,
      request: HubSpotSearchRequestDto
    ): Response<HubSpotSearchResponseDto> {
      lastSearch = request
      val hits = existingContactId?.let { listOf(HubSpotObjectDto(id = it)) }.orEmpty()
      return Response.success(HubSpotSearchResponseDto(total = hits.size, results = hits))
    }

    override suspend fun createContact(
      bearer: String,
      request: HubSpotPropertiesRequestDto
    ): Response<HubSpotObjectDto> {
      lastCreatedContact = request
      return Response.success(HubSpotObjectDto(id = "contact_new_42"))
    }

    override suspend fun updateContact(
      bearer: String,
      contactId: String,
      request: HubSpotPropertiesRequestDto
    ): Response<HubSpotObjectDto> {
      lastUpdatedContactId = contactId
      return Response.success(HubSpotObjectDto(id = contactId))
    }

    override suspend fun createCall(
      bearer: String,
      request: HubSpotCreateCallRequestDto
    ): Response<HubSpotObjectDto> {
      lastCreatedCall = request
      return Response.success(HubSpotObjectDto(id = "call_eng_9001"))
    }
  }

  @Test
  fun domainAndOtdSurfer1TeamDefaultsMatchApprovedConfiguration() {
    val website = GitHubWebsiteConfig()
    assertEquals("https://aisurferotd.pages.dev", website.websiteUrl)
    assertFalse(website.websiteUrl.contains("otdaisurfer.surf"))
    assertFalse(website.lastDeploymentStatus.contains("otdaisurfer.surf"))

    val phones = BusinessPhonesConfig()
    assertEquals("Main Business Cell", phones.phone1Label)
    assertEquals("8438704590", phones.phone1Number)
    assertEquals("Secondary / Backup Cell", phones.phone2Label)
    assertEquals("+18432177075", phones.phone2Number)

    val escalation = EscalationTriggerConfig()
    assertEquals("oceantidedropservice@gmail.com", escalation.targetEmail)

    val schemaSql = SupabaseSchemaGenerator.generateSql()
    assertTrue(schemaSql.contains("https://aisurferotd.pages.dev"))
    assertFalse(schemaSql.contains("otdaisurfer.surf"))

    val code = "OTDSURFER1:eyJ1IjoiaHR0cHM6XC9cL3BkYnBtbm5qaHpyZmV6Zm12YW1pLnN1cGFiYXNlLmNvIiwiayI6InNiX3B1Ymxpc2hhYmxlX2hoYk9JTmJZNm14NnJSYjFtX3N0eHdfd0gwZE42dkYiLCJwMWwiOiJNYWluIEJ1c2luZXNzIENlbGwiLCJwMW4iOiI4NDM4NzA0NTkwIiwicDJsIjoiU2Vjb25kYXJ5IFwvIEJhY2t1cCBDZWxsIiwicDJuIjoiKzE4NDMyMTc3MDc1IiwiZW0iOiJvY2VhbnRpZGVkcm9wc2VydmljZUBnbWFpbC5jb20iLCJ3aCI6IiJ9"
    val bundle = TeamSetupCodec.decode(code)
    assertNotNull(bundle)
    assertEquals("https://pdbpmnnjhzrfezfmvami.supabase.co", bundle?.supabaseUrl)
    assertEquals("8438704590", bundle?.phone1Number)
    assertEquals("+18432177075", bundle?.phone2Number)
    assertEquals("oceantidedropservice@gmail.com", bundle?.alertEmail)

    assertEquals("https://pdbpmnnjhzrfezfmvami.supabase.co", SupabaseConfig.DEFAULT_PROJECT_URL)
  }

  @Test
  fun hubSpotConfigAndSyncStore_handleTokenSanitizationAndPersistence() {
    assertEquals("", HubSpotConfig.sanitizeToken(HubSpotConfig.PLACEHOLDER_ACCESS_TOKEN))
    assertEquals("pat-na1-real", HubSpotConfig.sanitizeToken("  pat-na1-real  "))
    assertEquals("", HubSpotConfig.resolveEffectiveToken("pat-na1-real", isEnabled = false))
    assertEquals("pat-na1-real", HubSpotConfig.resolveEffectiveToken("pat-na1-real", isEnabled = true))

    val cfg = HubSpotConfig(accessToken = "pat-na1-saved", isEnabled = true, autoSyncCalls = true)
    IntegrationPrefsStore.saveHubSpotConfig(context, cfg)
    val loaded = IntegrationPrefsStore.loadHubSpotConfig(context)
    assertEquals(cfg, loaded)

    val syncedIds = HubSpotSyncStore.markCallSynced(context, 42L, "eng_42")
    assertTrue(syncedIds.contains(42L))
    assertTrue(HubSpotSyncStore.loadSyncedCallIds(context).contains(42L))
  }

  @Test
  fun hubSpotClient_createsContactAndCallEngagementWithAssociationType194() = runBlocking {
    val fakeApi = FakeHubSpotCrmApi(existingContactId = null)
    val config = HubSpotConfig(accessToken = "pat-na1-test-token", isEnabled = true)

    val connState = HubSpotClient.testConnection(config, apiOverride = fakeApi)
    assertTrue(connState is HubSpotConnectionState.Connected)

    val call = CallEntity(
      id = 601L,
      callerNumber = "8438704590",
      callerName = "Maya Shore",
      timestamp = 1_700_000_000_000L,
      durationSeconds = 64,
      status = "PENDING_REVIEW",
      urgency = "URGENT_VIP",
      topic = "BOOKING",
      summary = "Needs AI Receptionist setup for Wave Shop.",
      transcription = "Caller: Let's sync my calls into HubSpot.",
      customerQuestion = "Let's sync my calls into HubSpot.",
      aiResponse = "We are dispatching the setup crew right away.",
      receivingLine = "PHONE_1"
    )

    val result = HubSpotClient.sendCallToHubSpot(
      config = config,
      call = call,
      contactTags = listOf("VIP", "Hot Lead"),
      phonesConfig = BusinessPhonesConfig(),
      apiOverride = fakeApi
    )

    assertTrue(result.success)
    assertEquals("contact_new_42", result.contactId)
    assertEquals("call_eng_9001", result.callEngagementId)
    assertEquals("Maya", fakeApi.lastCreatedContact?.properties?.get("firstname"))
    assertEquals("Shore", fakeApi.lastCreatedContact?.properties?.get("lastname"))
    assertEquals("IN_PROGRESS", fakeApi.lastCreatedContact?.properties?.get("hs_lead_status"))

    val callReq = fakeApi.lastCreatedCall
    assertNotNull(callReq)
    assertEquals("64000", callReq?.properties?.get("hs_call_duration"))
    assertEquals("INBOUND", callReq?.properties?.get("hs_call_direction"))
    assertTrue(callReq?.properties?.get("hs_call_body")?.contains("Contact Tags: VIP, Hot Lead") == true)
    assertEquals("contact_new_42", callReq?.associations?.firstOrNull()?.to?.id)
    assertEquals(194, callReq?.associations?.firstOrNull()?.types?.firstOrNull()?.associationTypeId)
  }

  @Test
  fun hubSpotClient_updatesExistingContactForReturningCallerAndWaveLead() = runBlocking {
    val fakeApi = FakeHubSpotCrmApi(existingContactId = "existing_99")
    val config = HubSpotConfig(accessToken = "pat-na1-test-token", isEnabled = true)

    val call = CallEntity(
      id = 602L,
      callerNumber = "+18432177075",
      callerName = "returning",
      timestamp = 1_700_000_000_000L,
      durationSeconds = 20,
      status = "REVIEWED",
      urgency = "LOW",
      topic = "SUPPORT",
      summary = "Follow up check",
      transcription = "",
      customerQuestion = "Status?",
      aiResponse = "Ready"
    )

    val callRes = HubSpotClient.sendCallToHubSpot(config, call, apiOverride = fakeApi)
    assertTrue(callRes.success)
    assertEquals("existing_99", fakeApi.lastUpdatedContactId)
    assertEquals("existing_99", callRes.contactId)

    val leadRes = HubSpotClient.sendLeadToHubSpot(
      config = config,
      lead = SupabaseWaveAuditLeadDto(
        businessName = "Pelican Surf Co",
        contactName = "Lani Kai",
        contactEmail = "lani@pelicansurf.example",
        contactPhone = "8438704590",
        biggestBottleneck = "Missed calls",
        recommendedProduct = "AI Receptionist"
      ),
      apiOverride = fakeApi
    )
    assertTrue(leadRes.success)
    assertEquals("existing_99", leadRes.contactId)
  }
}
