package com.classicfy.app.data.repository

import com.classicfy.app.data.remote.api.ClassicFyApi
import com.classicfy.app.data.remote.dto.HealthResponseDto
import com.classicfy.app.data.remote.result.ApiResult
import com.classicfy.app.data.remote.result.executeApiCall

class HealthRepository(private val api: ClassicFyApi) {
    suspend fun health(): ApiResult<HealthResponseDto> = executeApiCall { api.health() }
}
