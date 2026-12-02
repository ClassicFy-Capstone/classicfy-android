package com.classicfy.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Backend `HealthResponse.status: Literal["ok"]`. Any other, null or missing value fails decoding. */
@Serializable
enum class HealthStatusDto {
    @SerialName("ok") OK
}

/** The Backend answers without touching its database, so this only proves the process responded. */
@Serializable
data class HealthResponseDto(val status: HealthStatusDto)
