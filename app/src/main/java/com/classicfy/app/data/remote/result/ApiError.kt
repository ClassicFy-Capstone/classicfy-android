package com.classicfy.app.data.remote.result

/**
 * Structured failure of a Backend call. It does not keep the request headers, the request URL,
 * the raw response body or the original exception, and it has no user-facing wording.
 *
 * The bounded server `detail` it may carry is untrusted text and can itself contain sensitive
 * values. Never log a whole [ApiError] or [ErrorDetail], and never show `detail` in the UI
 * automatically: the UI layer maps the error type to its own safe message.
 */
sealed interface ApiError {
    /** HTTP status when the failure came from a response, otherwise null. */
    val httpStatus: Int? get() = null

    /** No usable local token; the request was never sent. Distinct from [Unauthorized]. */
    data object AuthenticationRequired : ApiError

    /** HTTP 401: the Backend rejected the token. */
    data class Unauthorized(val detail: ErrorDetail?) : ApiError {
        override val httpStatus get() = 401
    }

    data class Forbidden(val detail: ErrorDetail?) : ApiError {
        override val httpStatus get() = 403
    }

    data class NotFound(val detail: ErrorDetail?) : ApiError {
        override val httpStatus get() = 404
    }

    data class Conflict(val detail: ErrorDetail?) : ApiError {
        override val httpStatus get() = 409
    }

    /** HTTP 422; [ErrorDetail.issues] lists the rejected fields when the Backend sent them. */
    data class Validation(val detail: ErrorDetail?) : ApiError {
        override val httpStatus get() = 422
    }

    /** HTTP 500 and the other 5xx statuses except 503. */
    data class ServerError(override val httpStatus: Int, val detail: ErrorDetail?) : ApiError

    /** HTTP 503. The cause (catalog database, auth service, ...) is not inferred. */
    data class ServiceUnavailable(val detail: ErrorDetail?) : ApiError {
        override val httpStatus get() = 503
    }

    /** Any other non-2xx status (including 3xx, since redirects are not followed). */
    data class UnexpectedHttp(override val httpStatus: Int, val detail: ErrorDetail?) : ApiError

    /** Connect/read/write/call timeout. */
    data object Timeout : ApiError

    /** Connection-level failure (DNS, refused, reset, TLS, ...). */
    data object Network : ApiError

    /** A 2xx response whose body does not match the DTO contract. */
    data object ResponseContract : ApiError

    /** The request would have left the configured Backend origin; it was not sent. */
    data object ForeignOrigin : ApiError

    /** The client could not be configured (missing or invalid base URL). */
    data object Configuration : ApiError
}

/**
 * Length-bounded server text with control characters removed. This is not a secret filter: the
 * server may put sensitive values in it. Do not log it (including via toString) or display it
 * automatically.
 */
data class ErrorDetail(
    val message: String? = null,
    val issues: List<ValidationIssue> = emptyList()
)

data class ValidationIssue(
    val type: String?,
    val location: List<String>,
    val message: String?
)
