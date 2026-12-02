package com.classicfy.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Backend `EraGroup`. [wire] is also the query value, so toString() returns it for Retrofit.
 * An unknown value in a response fails decoding on purpose: it is never mapped to a known era.
 */
@Serializable
enum class EraGroupDto(val wire: String) {
    @SerialName("baroque") BAROQUE("baroque"),
    @SerialName("classical_transition") CLASSICAL_TRANSITION("classical_transition"),
    @SerialName("romantic_impressionist") ROMANTIC_IMPRESSIONIST("romantic_impressionist");

    override fun toString(): String = wire
}

/**
 * Backend `Composition`. Every field is required in the JSON; title, composerName and eraGroup
 * may be an explicit null. No defaults, so a missing key is an error rather than a silent null.
 */
@Serializable
data class CompositionDto(
    val compositionID: String,
    val title: String?,
    val composerID: String,
    val composerName: String?,
    val eraGroup: EraGroupDto?,
    val performanceCount: Int
)

/**
 * Backend `CompositionPage`. [total] counts all matches before paging, so it can exceed
 * `items.size`; items keep the server's order.
 */
@Serializable
data class CompositionPageDto(
    val items: List<CompositionDto>,
    val total: Int,
    val limit: Int,
    val offset: Int
)
