package com.example.integrations

import com.example.data.ReturningCallerMatcher
import com.example.data.local.CallEntity
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface HubSpotConnectionState {
  data object Idle : HubSpotConnectionState
  data object Testing : HubSpotConnectionState
  data class Connected(val latencyMs: Long, val message: String) : HubSpotConnectionState
  data class Error(val message: String) : HubSpotConnectionState
}

data class HubSpotSyncResult(
  val success: Boolean,
  val contactId: String? = null,
  val callEngagementId: String? = null,
  val message: String
)

@JsonClass(generateAdapter = true)
data class HubSpotFilterDto(
  val propertyName: String,
  val operator: String = "EQ",
  val value: String
)

@JsonClass(generateAdapter = true)
data class HubSpotFilterGroupDto(
  val filters: List<HubSpotFilterDto>
)

@JsonClass(generateAdapter = true)
data class HubSpotSearchRequestDto(
  val filterGroups: List<HubSpotFilterGroupDto>,
  val properties: List<String> = listOf("firstname", "lastname", "phone", "email"),
  val limit: Int = 1
)

@JsonClass(generateAdapter = true)
data class HubSpotObjectDto(
  val id: String = "",
  val properties: Map<String, String?>? = null
)

@JsonClass(generateAdapter = true)
data class HubSpotSearchResponseDto(
  val total: Int = 0,
  val results: List<HubSpotObjectDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class HubSpotListResponseDto(
  val results: List<HubSpotObjectDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class HubSpotPropertiesRequestDto(
  val properties: Map<String, String>
)

@JsonClass(generateAdapter = true)
data class HubSpotAssociationTypeDto(
  val associationCategory: String = "HUBSPOT_DEFINED",
  val associationTypeId: Int = 194
)

@JsonClass(generateAdapter = true)
data class HubSpotAssociationTargetDto(
  val id: String
)

@JsonClass(generateAdapter = true)
data class HubSpotAssociationDto(
  val to: HubSpotAssociationTargetDto,
  val types: List<HubSpotAssociationTypeDto> = listOf(HubSpotAssociationTypeDto())
)

@JsonClass(generateAdapter = true)
data class HubSpotCreateCallRequestDto(
  val properties: Map<String, String>,
  val associations: List<HubSpotAssociationDto> = emptyList()
)

interface HubSpotCrmApi {
  @GET("crm/v3/objects/contacts")
  suspend fun pingContacts(
    @Header("Authorization") bearer: String,
    @Query("limit") limit: Int = 1
  ): Response<HubSpotListResponseDto>

  @POST("crm/v3/objects/contacts/search")
  suspend fun searchContacts(
    @Header("Authorization") bearer: String,
    @Body request: HubSpotSearchRequestDto
  ): Response<HubSpotSearchResponseDto>

  @POST("crm/v3/objects/contacts")
  suspend fun createContact(
    @Header("Authorization") bearer: String,
    @Body request: HubSpotPropertiesRequestDto
  ): Response<HubSpotObjectDto>

  @PATCH("crm/v3/objects/contacts/{contactId}")
  suspend fun updateContact(
    @Header("Authorization") bearer: String,
    @Path("contactId") contactId: String,
    @Body request: HubSpotPropertiesRequestDto
  ): Response<HubSpotObjectDto>

  @POST("crm/v3/objects/calls")
  suspend fun createCall(
    @Header("Authorization") bearer: String,
    @Body request: HubSpotCreateCallRequestDto
  ): Response<HubSpotObjectDto>
}

object HubSpotClient {
  private const val DEFAULT_BASE_URL = "https://api.hubapi.com/"
  const val ASSOCIATION_CALL_TO_CONTACT = 194

  private val okHttpClient: OkHttpClient by lazy {
    val logging = HttpLoggingInterceptor().apply {
      level = HttpLoggingInterceptor.Level.BASIC
      redactHeader("Authorization")
    }
    OkHttpClient.Builder()
      .addInterceptor(logging)
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .build()
  }

  fun buildApi(baseUrl: String = DEFAULT_BASE_URL): HubSpotCrmApi {
    val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    return Retrofit.Builder()
      .baseUrl(normalized)
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create())
      .build()
      .create(HubSpotCrmApi::class.java)
  }

  internal fun splitName(fullName: String): Pair<String, String> {
    val cleaned = fullName.trim().replace(Regex("\\s+"), " ")
    if (cleaned.isBlank()) return "Ocean" to "Caller"
    val parts = cleaned.split(" ", limit = 2)
    return if (parts.size == 1) parts[0] to "" else parts[0] to parts[1]
  }

  internal fun buildCallBody(
    call: CallEntity,
    contactTags: List<String>,
    phonesConfig: BusinessPhonesConfig,
    scheduledAtMillis: Long? = null
  ): String {
    val tagLine = if (contactTags.isNotEmpty()) {
      "Contact Tags: ${contactTags.joinToString(", ")}"
    } else {
      "Contact Tags: None"
    }
    val scheduleLine = scheduledAtMillis?.let { ts ->
      val fmt = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US).format(Date(ts))
      "\nScheduled Callback: $fmt"
    }.orEmpty()
    return """
Ocean Tide Drop AI Surfer Call Log
Line: ${phonesConfig.displayLabelFor(call.receivingLine)}
Urgency / Priority: ${call.urgency}
Status: ${call.status}
$tagLine$scheduleLine

Caller Question:
${call.customerQuestion.ifBlank { "N/A" }}

AI Call Summary:
${call.summary.ifBlank { "N/A" }}

AI Surfer Reply:
${call.aiResponse.ifBlank { "N/A" }}

Transcript:
${call.transcription.ifBlank { "No transcript captured" }}
""".trim()
  }

  suspend fun testConnection(
    config: HubSpotConfig,
    apiOverride: HubSpotCrmApi? = null
  ): HubSpotConnectionState {
    val token = HubSpotConfig.resolveEffectiveToken(config.accessToken, config.isEnabled)
    if (token.isBlank()) {
      return HubSpotConnectionState.Error(
        "HubSpot Private App Token missing. Add HUBSPOT_ACCESS_TOKEN in AI Studio Secrets or paste it below."
      )
    }
    val start = System.currentTimeMillis()
    return try {
      val api = apiOverride ?: buildApi()
      val response = api.pingContacts(bearer = "Bearer $token")
      val elapsed = System.currentTimeMillis() - start
      if (response.isSuccessful) {
        HubSpotConnectionState.Connected(
          latencyMs = elapsed,
          message = "HubSpot CRM v3 connected (HTTP ${response.code()})"
        )
      } else {
        HubSpotConnectionState.Error(
          "HubSpot responded HTTP ${response.code()} (${response.message()}). Verify crm.objects.contacts & crm.objects.calls scopes."
        )
      }
    } catch (e: Exception) {
      HubSpotConnectionState.Error("HubSpot network error: ${e.localizedMessage ?: "Unreachable"}")
    }
  }

  suspend fun sendCallToHubSpot(
    config: HubSpotConfig,
    call: CallEntity,
    contactTags: List<String> = emptyList(),
    phonesConfig: BusinessPhonesConfig = BusinessPhonesConfig(),
    scheduledAtMillis: Long? = null,
    apiOverride: HubSpotCrmApi? = null
  ): HubSpotSyncResult {
    val token = HubSpotConfig.resolveEffectiveToken(config.accessToken, config.isEnabled)
    if (token.isBlank()) {
      return HubSpotSyncResult(
        success = false,
        message = "HubSpot token not configured. Set HUBSPOT_ACCESS_TOKEN in AI Studio Secrets or Settings."
      )
    }
    val bearer = "Bearer $token"
    val api = apiOverride ?: buildApi()

    return try {
      val (firstName, lastName) = splitName(call.callerName)
      val cleanPhone = call.callerNumber.trim()
      val normalizedDigits = ReturningCallerMatcher.normalizePhone(cleanPhone)

      var contactId: String? = null
      if (normalizedDigits.length >= 7) {
        val searchReq = HubSpotSearchRequestDto(
          filterGroups = listOf(
            HubSpotFilterGroupDto(
              filters = listOf(
                HubSpotFilterDto(propertyName = "phone", operator = "EQ", value = cleanPhone)
              )
            )
          )
        )
        val searchResp = api.searchContacts(bearer = bearer, request = searchReq)
        if (searchResp.isSuccessful) {
          contactId = searchResp.body()?.results?.firstOrNull()?.id?.takeIf { it.isNotBlank() }
        }
      }

      val contactProps = linkedMapOf(
        "firstname" to firstName,
        "hs_lead_status" to when (call.urgency.uppercase(Locale.US)) {
          "URGENT_VIP", "HIGH" -> "IN_PROGRESS"
          else -> "OPEN"
        }
      )
      if (lastName.isNotBlank()) contactProps["lastname"] = lastName
      if (cleanPhone.isNotBlank()) contactProps["phone"] = cleanPhone

      if (contactId != null) {
        api.updateContact(
          bearer = bearer,
          contactId = contactId,
          request = HubSpotPropertiesRequestDto(properties = contactProps)
        )
      } else {
        val createContactResp = api.createContact(
          bearer = bearer,
          request = HubSpotPropertiesRequestDto(properties = contactProps)
        )
        if (!createContactResp.isSuccessful) {
          return HubSpotSyncResult(
            success = false,
            message = "HubSpot Contact create failed (HTTP ${createContactResp.code()}): ${createContactResp.message()}"
          )
        }
        contactId = createContactResp.body()?.id?.takeIf { it.isNotBlank() }
      }

      val callProps = linkedMapOf(
        "hs_timestamp" to call.timestamp.toString(),
        "hs_call_title" to "Ocean Tide Drop AI Call: ${call.callerName}",
        "hs_call_body" to buildCallBody(call, contactTags, phonesConfig, scheduledAtMillis),
        "hs_call_duration" to (call.durationSeconds.coerceAtLeast(1) * 1000L).toString(),
        "hs_call_direction" to "INBOUND",
        "hs_call_status" to "COMPLETED",
        "hs_call_from_number" to cleanPhone
      )

      val associations = if (!contactId.isNullOrBlank()) {
        listOf(
          HubSpotAssociationDto(
            to = HubSpotAssociationTargetDto(id = contactId),
            types = listOf(HubSpotAssociationTypeDto(associationTypeId = ASSOCIATION_CALL_TO_CONTACT))
          )
        )
      } else {
        emptyList()
      }

      val callResp = api.createCall(
        bearer = bearer,
        request = HubSpotCreateCallRequestDto(
          properties = callProps,
          associations = associations
        )
      )
      if (!callResp.isSuccessful) {
        return HubSpotSyncResult(
          success = false,
          contactId = contactId,
          message = "HubSpot Call log failed (HTTP ${callResp.code()}): ${callResp.message()}"
        )
      }
      val callEngagementId = callResp.body()?.id ?: "logged"
      HubSpotSyncResult(
        success = true,
        contactId = contactId,
        callEngagementId = callEngagementId,
        message = "Sent ${call.callerName} call & contact to HubSpot!"
      )
    } catch (e: Exception) {
      HubSpotSyncResult(
        success = false,
        message = "HubSpot sync error: ${e.localizedMessage ?: "Request failed"}"
      )
    }
  }

  suspend fun sendLeadToHubSpot(
    config: HubSpotConfig,
    lead: SupabaseWaveAuditLeadDto,
    apiOverride: HubSpotCrmApi? = null
  ): HubSpotSyncResult {
    val token = HubSpotConfig.resolveEffectiveToken(config.accessToken, config.isEnabled)
    if (token.isBlank()) {
      return HubSpotSyncResult(
        success = false,
        message = "HubSpot token not configured."
      )
    }
    val bearer = "Bearer $token"
    val api = apiOverride ?: buildApi()
    return try {
      val (firstName, lastName) = splitName(lead.contactName)
      val cleanEmail = lead.contactEmail.trim()
      var existingId: String? = null
      if (cleanEmail.isNotBlank()) {
        val searchResp = api.searchContacts(
          bearer = bearer,
          request = HubSpotSearchRequestDto(
            filterGroups = listOf(
              HubSpotFilterGroupDto(
                filters = listOf(HubSpotFilterDto(propertyName = "email", operator = "EQ", value = cleanEmail))
              )
            )
          )
        )
        if (searchResp.isSuccessful) {
          existingId = searchResp.body()?.results?.firstOrNull()?.id?.takeIf { it.isNotBlank() }
        }
      }
      val props = linkedMapOf(
        "email" to cleanEmail,
        "firstname" to firstName,
        "company" to lead.businessName,
        "phone" to lead.contactPhone,
        "hs_lead_status" to "NEW"
      )
      if (lastName.isNotBlank()) props["lastname"] = lastName
      val resp = if (existingId != null) {
        api.updateContact(bearer, existingId, HubSpotPropertiesRequestDto(props))
      } else {
        api.createContact(bearer, HubSpotPropertiesRequestDto(props))
      }
      if (resp.isSuccessful) {
        HubSpotSyncResult(
          success = true,
          contactId = resp.body()?.id ?: existingId,
          message = "Wave Check lead synced to HubSpot CRM!"
        )
      } else {
        HubSpotSyncResult(
          success = false,
          message = "HubSpot lead sync HTTP ${resp.code()}: ${resp.message()}"
        )
      }
    } catch (e: Exception) {
      HubSpotSyncResult(
        success = false,
        message = "HubSpot lead error: ${e.localizedMessage ?: "Request failed"}"
      )
    }
  }
}
