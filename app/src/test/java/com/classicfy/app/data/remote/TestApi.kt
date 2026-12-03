package com.classicfy.app.data.remote

import com.classicfy.app.data.remote.auth.RequiresAuth
import com.classicfy.app.data.remote.auth.SessionBinding
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

/** Test-only contract; the real ClassicFy endpoints arrive in step 3. */
@Serializable
data class TestItem(val id: String, val name: String?, val count: Int, val ratio: Double? = null)

@Serializable
data class TestRequest(val label: String)

interface TestApi {
    @GET("public/ping")
    suspend fun ping(): TestItem

    @RequiresAuth
    @GET("private/items/{id}")
    suspend fun item(@Path("id") id: String, @Query("q") query: String? = null): TestItem

    /** Same endpoint, bound to one session (required with the session coordinator as provider). */
    @RequiresAuth
    @GET("private/items/{id}")
    suspend fun boundItem(@Path("id") id: String, @Tag binding: SessionBinding?): TestItem

    @RequiresAuth
    @POST("private/items")
    suspend fun create(@Body body: TestRequest): TestItem
}
