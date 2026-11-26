package com.alva.companion.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Charging station data comes from ALVA's cloud, not the bike: the original app
 * runs the getChargingStations GraphQL query against the Apollo gateway at
 * https://app-api.alvaauto.com/cb with the user's bearer session token.
 */
@Serializable
data class ChargingStation(
    val id: String,
    val locationName: String,
    val address: String,
    val lat: Double?,
    val lon: Double?,
    val distance: Double?,
    val isPaid: Boolean,
    val status: String?,
    val providerName: String?,
    val totalConnector: Int,
    val totalAvailableConnector: Int,
)

@Serializable
data class StationsResult(val success: Boolean, val message: String, val stations: List<ChargingStation>)

object ChargingStationsRepository {

    private const val GATEWAY = "https://app-api.alvaauto.com/cb"

    private val QUERY = """
        query getChargingStations(${'$'}params: GetChargingStationsParam!) {
          rideexperience {
            getChargingStations(params: ${'$'}params) {
              success
              message
              total
              locations {
                id
                locationName
                address
                coordinate { lat lon }
                distance
                isPaid
                status
                totalConnector
                providerName
                totalAvailableConnector
              }
            }
          }
        }
    """.trimIndent()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetch(token: String, lat: Double, lon: Double, limit: Int = 50): StationsResult =
        withContext(Dispatchers.IO) {
            val body = buildJsonObject {
                put("query", kotlinx.serialization.json.JsonPrimitive(QUERY))
                put(
                    "variables",
                    buildJsonObject {
                        put(
                            "params",
                            buildJsonObject {
                                put("lat", kotlinx.serialization.json.JsonPrimitive(lat))
                                put("lon", kotlinx.serialization.json.JsonPrimitive(lon))
                                put("limit", kotlinx.serialization.json.JsonPrimitive(limit))
                                put("cursor", kotlinx.serialization.json.JsonNull)
                            },
                        )
                    },
                )
            }.toString()
            val request = Request.Builder()
                .url(GATEWAY)
                .header("Authorization", "Bearer $token")
                .header("Content-Type", "application/json")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string() ?: return@use StationsResult(false, "Empty response", emptyList())
                val root = json.parseToJsonElement(raw).jsonObject
                val ride = root["data"]?.jsonObject?.get("rideexperience")?.jsonObject
                val getStations = ride?.get("getChargingStations")?.jsonObject
                    ?: return@use StationsResult(false, root["errors"]?.jsonArray?.toString() ?: "No data", emptyList())
                val success = getStations["success"]?.jsonPrimitive?.content?.toBoolean() ?: false
                val message = getStations["message"]?.jsonPrimitive?.content ?: ""
                val stations = getStations["locations"]?.jsonArray?.mapNotNull { el ->
                    val o = el.jsonObject
                    val coordinate = o["coordinate"]?.jsonObject
                    ChargingStation(
                        id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                        locationName = o["locationName"]?.jsonPrimitive?.content.orEmpty(),
                        address = o["address"]?.jsonPrimitive?.content.orEmpty(),
                        lat = coordinate?.get("lat")?.jsonPrimitive?.content?.toDoubleOrNull(),
                        lon = coordinate?.get("lon")?.jsonPrimitive?.content?.toDoubleOrNull(),
                        distance = o["distance"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                        isPaid = o["isPaid"]?.jsonPrimitive?.content?.toBoolean() ?: false,
                        status = o["status"]?.jsonPrimitive?.content,
                        providerName = o["providerName"]?.jsonPrimitive?.content,
                        totalConnector = o["totalConnector"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
                        totalAvailableConnector = o["totalAvailableConnector"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
                    )
                }.orEmpty()
                StationsResult(success, message, stations)
            }
        }
}
