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
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

// -------------------- Engine 1: Wandbox Public GCC API --------------------

@JsonClass(generateAdapter = true)
data class WandboxCompileRequest(
    @Json(name = "code") val code: String,
    @Json(name = "compiler") val compiler: String = "gcc-head-c",
    @Json(name = "options") val options: String = "",
    @Json(name = "compiler-option-raw") val compilerOptionRaw: String = "-std=gnu17\n-lm\n-fcommon",
    @Json(name = "stdin") val stdin: String = ""
)

@JsonClass(generateAdapter = true)
data class WandboxCompileResponse(
    @Json(name = "status") val status: String? = null,
    @Json(name = "signal") val signal: String? = null,
    @Json(name = "compiler_output") val compilerOutput: String? = null,
    @Json(name = "compiler_error") val compilerError: String? = null,
    @Json(name = "compiler_message") val compilerMessage: String? = null,
    @Json(name = "program_output") val programOutput: String? = null,
    @Json(name = "program_error") val programError: String? = null,
    @Json(name = "program_message") val programMessage: String? = null
)

@JsonClass(generateAdapter = true)
data class WandboxCompilerInfo(
    @Json(name = "name") val name: String,
    @Json(name = "language") val language: String = "",
    @Json(name = "version") val version: String = ""
)

interface WandboxApiService {
    @Headers("Content-Type: application/json", "Accept: application/json")
    @POST("api/compile.json")
    suspend fun compile(@Body request: WandboxCompileRequest): Response<WandboxCompileResponse>

    @GET("api/list.json")
    suspend fun listCompilers(): Response<List<WandboxCompilerInfo>>
}

// -------------------- Engine 2: Godbolt Compiler Explorer API (Failover) --------------------

@JsonClass(generateAdapter = true)
data class GodboltExecuteParameters(
    @Json(name = "args") val args: List<String> = emptyList(),
    @Json(name = "stdin") val stdin: String = ""
)

@JsonClass(generateAdapter = true)
data class GodboltFilters(
    @Json(name = "execute") val execute: Boolean = true
)

@JsonClass(generateAdapter = true)
data class GodboltOptions(
    @Json(name = "userArguments") val userArguments: String = "-std=gnu17 -lm -fcommon",
    @Json(name = "executeParameters") val executeParameters: GodboltExecuteParameters,
    @Json(name = "filters") val filters: GodboltFilters = GodboltFilters(execute = true)
)

@JsonClass(generateAdapter = true)
data class GodboltCompileRequest(
    @Json(name = "source") val source: String,
    @Json(name = "lang") val lang: String = "c",
    @Json(name = "options") val options: GodboltOptions
)

@JsonClass(generateAdapter = true)
data class GodboltTextLine(
    @Json(name = "text") val text: String = ""
)

@JsonClass(generateAdapter = true)
data class GodboltBuildResult(
    @Json(name = "code") val code: Int? = null,
    @Json(name = "stdout") val stdout: List<GodboltTextLine>? = null,
    @Json(name = "stderr") val stderr: List<GodboltTextLine>? = null
)

@JsonClass(generateAdapter = true)
data class GodboltExecResult(
    @Json(name = "code") val code: Int? = null,
    @Json(name = "didExecute") val didExecute: Boolean? = null,
    @Json(name = "buildResult") val buildResult: GodboltBuildResult? = null,
    @Json(name = "stdout") val stdout: List<GodboltTextLine>? = null,
    @Json(name = "stderr") val stderr: List<GodboltTextLine>? = null
)

@JsonClass(generateAdapter = true)
data class GodboltCompileResponse(
    @Json(name = "code") val code: Int? = null,
    @Json(name = "stdout") val stdout: List<GodboltTextLine>? = null,
    @Json(name = "stderr") val stderr: List<GodboltTextLine>? = null,
    @Json(name = "execResult") val execResult: GodboltExecResult? = null
)

interface GodboltApiService {
    @Headers("Content-Type: application/json", "Accept: application/json")
    @POST("api/compiler/{compilerId}/compile")
    suspend fun compile(
        @Path("compilerId") compilerId: String,
        @Body request: GodboltCompileRequest
    ): Response<GodboltCompileResponse>
}

object CloudCompilerClientFactory {
    private val sharedClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    private val sharedMoshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    fun createWandbox(): WandboxApiService = Retrofit.Builder()
        .baseUrl("https://wandbox.org/")
        .client(sharedClient)
        .addConverterFactory(MoshiConverterFactory.create(sharedMoshi))
        .build()
        .create(WandboxApiService::class.java)

    fun createGodbolt(): GodboltApiService = Retrofit.Builder()
        .baseUrl("https://godbolt.org/")
        .client(sharedClient)
        .addConverterFactory(MoshiConverterFactory.create(sharedMoshi))
        .build()
        .create(GodboltApiService::class.java)
}
