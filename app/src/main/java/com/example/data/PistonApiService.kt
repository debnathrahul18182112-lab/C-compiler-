package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class PistonFile(
    @Json(name = "name") val name: String,
    @Json(name = "content") val content: String
)

@JsonClass(generateAdapter = true)
data class PistonExecuteRequest(
    @Json(name = "language") val language: String = "c",
    @Json(name = "version") val version: String = "10.2.0",
    @Json(name = "files") val files: List<PistonFile>,
    @Json(name = "stdin") val stdin: String = "",
    @Json(name = "compile_timeout") val compileTimeout: Int = 10000,
    @Json(name = "run_timeout") val runTimeout: Int = 5000
)

@JsonClass(generateAdapter = true)
data class PistonStageResult(
    @Json(name = "stdout") val stdout: String? = null,
    @Json(name = "stderr") val stderr: String? = null,
    @Json(name = "code") val code: Int? = null,
    @Json(name = "signal") val signal: String? = null,
    @Json(name = "output") val output: String? = null
)

@JsonClass(generateAdapter = true)
data class PistonExecuteResponse(
    @Json(name = "language") val language: String? = null,
    @Json(name = "version") val version: String? = null,
    @Json(name = "compile") val compile: PistonStageResult? = null,
    @Json(name = "run") val run: PistonStageResult? = null,
    @Json(name = "message") val message: String? = null
)

@JsonClass(generateAdapter = true)
data class PistonRuntime(
    @Json(name = "language") val language: String,
    @Json(name = "version") val version: String
)

interface PistonApiService {
    @POST("execute")
    suspend fun executeCode(@Body request: PistonExecuteRequest): Response<PistonExecuteResponse>

    @GET("runtimes")
    suspend fun getRuntimes(): Response<List<PistonRuntime>>

    companion object {
        private const val BASE_URL = "https://emkc.org/api/v2/piston/"

        fun create(): PistonApiService {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }

            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(PistonApiService::class.java)
        }
    }
}
