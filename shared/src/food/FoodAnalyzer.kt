package com.eb1xnr007.calme.food

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

enum class FoodProvider(val id: String, val label: String) {
    OpenAI("openai", "OpenAI"),
    Claude("claude", "Claude")
}

sealed interface AnalysisResult {
    data class Estimate(val calories: Int, val protein: Int, val portion: String) : AnalysisResult

    enum class Failure : AnalysisResult {
        UnknownFood,
        NotConfigured,
        RateLimited,
        Unavailable
    }
}

fun interface FoodAnalyzer {
    suspend fun analyze(provider: FoodProvider, meal: String): AnalysisResult
}

class CalMeFoodAnalyzer(private val endpoint: String = "http://localhost:8787/analyze") :
    FoodAnalyzer {
    private val client = HttpClient {
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 5_000
            requestTimeoutMillis = 35_000
        }
    }

    override suspend fun analyze(provider: FoodProvider, meal: String): AnalysisResult {
        val response = client.post(endpoint) {
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("provider", provider.id)
                    put("meal", meal)
                }.toString()
            )
        }
        return when (response.status.value) {
            200 -> parseEstimate(response.bodyAsText())
            422 -> AnalysisResult.Failure.UnknownFood
            429 -> AnalysisResult.Failure.RateLimited
            503 -> AnalysisResult.Failure.NotConfigured
            else -> AnalysisResult.Failure.Unavailable
        }
    }
}

internal fun parseEstimate(body: String): AnalysisResult.Estimate {
    val json = Json.parseToJsonElement(body).jsonObject
    val calories = json.getValue("calories").jsonPrimitive
    val protein = json.getValue("protein").jsonPrimitive
    val portion = json.getValue("portion").jsonPrimitive
    require(!calories.isString && calories.int in 0..10000)
    require(!protein.isString && protein.int in 0..1000)
    require(portion.isString && portion.content.isNotBlank() && portion.content.length <= 200)
    return AnalysisResult.Estimate(calories.int, protein.int, portion.content)
}
