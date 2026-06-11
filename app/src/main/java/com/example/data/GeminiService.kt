package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ItinerarySuggestion(
    val title: String,
    val timeText: String,
    val locationName: String,
    val category: String, // "Flight", "Lodging", "Food", "Activity", "Other"
    val notes: String
)

object GeminiService {
    private const val TAG = "GeminiService"
    private const val MODEL_NAME = "gemini-3.5-flash"
    private const val API_URL = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_NAME:generateContent"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun getItinerarySuggestions(
        destination: String,
        tripDescription: String
    ): List<ItinerarySuggestion> = withContext(Dispatchers.IO) {
        val apiKey = try {
            BuildConfig.GEMINI_API_KEY
        } catch (e: Exception) {
            ""
        }

        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            Log.w(TAG, "No valid Gemini API key found. Falling back to local offline suggestions.")
            return@withContext getOfflineSuggestions(destination)
        }

        val prompt = """
            Create 3 specific, highly interesting itinerary activities for a trip to $destination.
            Trip focus/description: $tripDescription.
            
            Return the response as a valid, raw JSON array of objects. Do not wrap it in markdown codeblocks or prepend with '```json'. 
            Each object MUST have these exact fields:
            - "title": String (name of activity, max 40 chars)
            - "timeText": String (specific logical time of day, e.g. "09:00 AM", "03:30 PM", "07:00 PM")
            - "locationName": String (specific address or location name inside $destination)
            - "category": String (MUST be strictly one of these: "Flight", "Lodging", "Food", "Activity", "Other")
            - "notes": String (friendly short travel tip, max 100 chars)
            
            Return ONLY the valid JSON array starting with [ and ending with ].
        """.trimIndent()

        val mediaType = "application/json".toMediaType()
        
        // Build raw JSON payload
        val jsonPayload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", prompt)
                        })
                    })
                })
            })
            // Set generationConfig to request json
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.7)
            })
        }

        val request = Request.Builder()
            .url("$API_URL?key=$apiKey")
            .post(jsonPayload.toString().toRequestBody(mediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e(TAG, "API call failed with code: ${response.code}. Content: ${response.body?.string()}")
                    return@withContext getOfflineSuggestions(destination)
                }

                val responseBodyStr = response.body?.string() ?: ""
                Log.d(TAG, "Raw Response: $responseBodyStr")

                val root = JSONObject(responseBodyStr)
                val candidates = root.getJSONArray("candidates")
                val firstCandidate = candidates.getJSONObject(0)
                val text = firstCandidate.getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")

                // Parse the inner JSON text array
                val suggestionsArray = JSONArray(text.trim())
                val suggestions = mutableListOf<ItinerarySuggestion>()

                for (i in 0 until suggestionsArray.length()) {
                    val obj = suggestionsArray.getJSONObject(i)
                    suggestions.add(
                        ItinerarySuggestion(
                            title = obj.optString("title", "Spontaneous Explorer"),
                            timeText = obj.optString("timeText", "12:00 PM"),
                            locationName = obj.optString("locationName", destination),
                            category = validateCategory(obj.optString("category", "Activity")),
                            notes = obj.optString("notes", "Enjoy your day!")
                        )
                    )
                }

                return@withContext suggestions
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during Gemini API call: ${e.localizedMessage}", e)
            return@withContext getOfflineSuggestions(destination)
        }
    }

    private fun validateCategory(input: String): String {
        val valid = listKeysOfCategories()
        val c = input.trim().lowercase().capitalize()
        return if (valid.contains(c)) c else "Activity"
    }

    private fun listKeysOfCategories() = setOf("Flight", "Lodging", "Food", "Activity", "Other")

    private fun String.capitalize(): String {
        if (this.isEmpty()) return ""
        return this.substring(0, 1).uppercase() + this.substring(1)
    }

    // Local curated fallback recipes for travelers
    private fun getOfflineSuggestions(destination: String): List<ItinerarySuggestion> {
        val lowerDest = destination.lowercase()
        return when {
            lowerDest.contains("tokyo") -> {
                listOf(
                    ItinerarySuggestion(
                        title = "Explore Akihabara Electric Town",
                        timeText = "02:00 PM",
                        locationName = "Akihabara, Chiyoda City",
                        category = "Activity",
                        notes = "Visit retrospective arcade parlors and explore massive multi-floor electronics shops."
                    ),
                    ItinerarySuggestion(
                        title = "Sushi lunch at Sensoji outer alleys",
                        timeText = "12:30 PM",
                        locationName = "Asakusa, Taito City",
                        category = "Food",
                        notes = "Local standing-roll bar. Try the fatty tuna ('otoro') and homemade matcha tamago."
                    ),
                    ItinerarySuggestion(
                        title = "Tokyo Skytree golden hour sunset",
                        timeText = "05:45 PM",
                        locationName = "Oshiage, Sumida City",
                        category = "Activity",
                        notes = "Breathtaking panoramic views of Fuji mountain on a clear weather evening."
                    )
                )
            }
            lowerDest.contains("paris") -> {
                listOf(
                    ItinerarySuggestion(
                        title = "Seine River sunset picnic",
                        timeText = "06:30 PM",
                        locationName = "Pont des Arts, Seine Alleys",
                        category = "Food",
                        notes = "Grab crusty baguettes, standard salted butter, and fresh grapes from any corner epicerie."
                    ),
                    ItinerarySuggestion(
                        title = "Louvre Museum artistic scan",
                        timeText = "10:00 AM",
                        locationName = "Rue de Rivoli",
                        category = "Activity",
                        notes = "Enter through the underground Carrousel shopping entrance to skip major queues."
                    ),
                    ItinerarySuggestion(
                        title = "Pastry breakfast at Carette",
                        timeText = "08:30 AM",
                        locationName = "Place du Trocadéro",
                        category = "Food",
                        notes = "Fabulous Parisian hot chocolate and crisp almond croissants looking directly at Tower Eiffel."
                    )
                )
            }
            else -> {
                // Generic beautiful travel ideas
                listOf(
                    ItinerarySuggestion(
                        title = "Scenic City walking discovery tour",
                        timeText = "09:30 AM",
                        locationName = "City Center Historic Square",
                        category = "Activity",
                        notes = "Observe historical architecture from early decades, chatting with local trade masters."
                    ),
                    ItinerarySuggestion(
                        title = "Gourmet Street Food hunt",
                        timeText = "01:00 PM",
                        locationName = "Central Gastronomy Marketplace",
                        category = "Food",
                        notes = "Sample local signature pastries, spiced roasted beans, and regional specialties."
                    ),
                    ItinerarySuggestion(
                        title = "Golden Hour Rooftop relaxation",
                        timeText = "06:00 PM",
                        locationName = "Panoramic Vista Lounge Loft",
                        category = "Activity",
                        notes = "Witness local skyline reflections, capturing beautiful wide group memoirs."
                    )
                )
            }
        }
    }
}
