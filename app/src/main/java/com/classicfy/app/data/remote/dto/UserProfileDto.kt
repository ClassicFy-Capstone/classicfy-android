package com.classicfy.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Backend `UserProfile`, kept as received. Every key is required; [nickname] and [eraKeyword] may
 * be an explicit null (a null nickname is the normal state of a new profile, not a gap to fill).
 *
 * [isEraColdStart] has one 0/1 flag per era in the order baroque, classical_transition,
 * romantic_impressionist. [eraKeyword] is passed through unchanged, inner nulls included.
 * Decoding checks only the JSON types; [com.classicfy.app.data.repository.UserRepository] checks
 * the rest (UUID, owner, three flags) before the profile is used.
 *
 * toString() is redacted: the profile is personal data.
 */
@Serializable
data class UserProfileDto(
    val userID: String,
    val nickname: String?,
    val isEraColdStart: List<Int>,
    val eraKeyword: List<List<String?>>?
) {
    override fun toString(): String = "UserProfileDto(redacted)"
}

/** Body of `PATCH /api/v1/users/me`. The Backend accepts this one field only. */
@Serializable
data class NicknameUpdateDto(val nickname: String) {
    override fun toString(): String = "NicknameUpdateDto(redacted)"
}
