package com.classicfy.app.data.remote.result

import com.classicfy.app.data.remote.ApiConfig
import com.classicfy.app.data.remote.ApiConfigurationException
import com.classicfy.app.data.remote.auth.ForeignOriginException
import com.classicfy.app.data.remote.auth.MissingAccessTokenException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import okio.buffer
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException

class ApiCallExecutorTest {
    private fun http(code: Int, body: String = "") = HttpException(
        Response.error<Any>(
            body.toResponseBody("application/json".toMediaType()),
            okhttp3.Response.Builder().code(code).message("m").protocol(okhttp3.Protocol.HTTP_1_1)
                .request(okhttp3.Request.Builder().url("http://localhost/").build()).build()
        )
    )

    private fun failure(t: Throwable): ApiError = runBlocking {
        (executeApiCall<Unit> { throw t } as ApiResult.Failure).error
    }

    @Test fun successCarriesDataIncludingEmptyCollections() = runBlocking {
        assertEquals(ApiResult.Success(emptyList<Int>()), executeApiCall { emptyList<Int>() })
    }

    @Test fun httpStatusClassificationPreservesStatus() {
        assertTrue(failure(http(401)) is ApiError.Unauthorized)
        assertTrue(failure(http(403)) is ApiError.Forbidden)
        assertTrue(failure(http(404)) is ApiError.NotFound)
        assertTrue(failure(http(409)) is ApiError.Conflict)
        assertTrue(failure(http(422)) is ApiError.Validation)
        assertTrue(failure(http(503)) is ApiError.ServiceUnavailable)
        assertEquals(ApiError.ServerError(500, null), failure(http(500)))
        assertEquals(ApiError.ServerError(502, null), failure(http(502)))
        assertEquals(ApiError.UnexpectedHttp(400, null), failure(http(400)))
        assertEquals(ApiError.UnexpectedHttp(307, null), failure(http(307)))
        listOf(401, 403, 404, 409, 422, 503, 500, 502, 400).forEach {
            assertEquals(it, failure(http(it)).httpStatus)
        }
    }

    @Test fun unparsableBodyKeepsTheStatusClassification() {
        assertEquals(ApiError.ServiceUnavailable(null), failure(http(503, "<html>down</html>")))
        assertEquals(ApiError.ServerError(500, null), failure(http(500, "")))
    }

    @Test fun detailIsParsedFromTheErrorBody() {
        assertEquals(
            ApiError.NotFound(ErrorDetail(message = "Composition not found")),
            failure(http(404, """{"detail":"Composition not found"}"""))
        )
        val v = failure(http(422, """{"detail":[{"type":"t","loc":["query","limit"],"msg":"m"}]}""")) as ApiError.Validation
        assertEquals(listOf("query", "limit"), v.detail!!.issues[0].location)
    }

    @Test fun localTokenFailureIsNotAnHttp401() {
        val e = failure(MissingAccessTokenException())
        assertSame(ApiError.AuthenticationRequired, e)
        assertEquals(null, e.httpStatus)
    }

    @Test fun foreignOriginIsASecurityFailureNotNetwork() {
        assertSame(ApiError.ForeignOrigin, failure(ForeignOriginException()))
    }

    @Test fun timeoutsAreSeparateFromOtherIoErrors() {
        assertSame(ApiError.Timeout, failure(SocketTimeoutException("Read timed out")))
        assertSame(ApiError.Timeout, failure(InterruptedIOException("timeout")))
        assertSame(ApiError.Network, failure(ConnectException("refused")))
        assertSame(ApiError.Network, failure(SSLHandshakeException("x")))
        assertSame(ApiError.Network, failure(IOException("boom")))
    }

    @Test fun serializationFailureIsAResponseContractError() {
        assertSame(ApiError.ResponseContract, failure(SerializationException("bad")))
    }

    @Test fun unexpectedExceptionsAreNotSwallowed() {
        for (t in listOf<Throwable>(IllegalStateException("x"), IllegalArgumentException("x"),
            NullPointerException(), AssertionError("x"))) {
            try { failure(t); fail("must propagate $t") } catch (e: Throwable) { assertSame(t, e) }
        }
    }

    @Test fun errorTextNeverContainsExceptionMessages() {
        val e = failure(IOException("https://secret.example/?token=abc"))
        assertTrue(!e.toString().contains("secret") && !e.toString().contains("token"))
    }

    @Test fun cancellationIsRethrownNotWrapped() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            executeApiCall<Unit> { started.complete(Unit); kotlinx.coroutines.awaitCancellation() }
        }
        started.await()
        job.cancel()
        try { job.await(); fail("expected cancellation") } catch (_: CancellationException) { }
    }

    @Test fun ioErrorCausedByCancellationBecomesCancellationNotFailure() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            executeApiCall<Unit> {
                started.complete(Unit)
                try { kotlinx.coroutines.awaitCancellation() }
                catch (c: CancellationException) { throw IOException("Canceled") }
            }
        }
        started.await()
        job.cancel()
        try { job.await(); fail("expected cancellation") } catch (_: CancellationException) { }
    }

    @Test fun configurationErrorHasItsOwnBoundary() {
        val r = configurationResult { ApiConfig.create("") }
        assertSame(ApiError.Configuration, (r as ApiResult.Failure).error)
        assertTrue(configurationResult { 1 } is ApiResult.Success)
        try { configurationResult { throw IllegalStateException() }; fail() } catch (_: IllegalStateException) { }
        assertTrue(ApiConfigurationException("x") is IllegalStateException)
    }

    @Test fun unreadableErrorBodyKeepsTheHttpClassification() {
        var closed = false
        val body = object : okhttp3.ResponseBody() {
            override fun contentType() = null
            override fun contentLength() = -1L
            override fun source() = object : okio.Source {
                override fun read(sink: okio.Buffer, byteCount: Long): Long = throw IOException("read failed")
                override fun timeout() = okio.Timeout.NONE
                override fun close() { closed = true }
            }.buffer()
        }
        val raw = okhttp3.Response.Builder().code(503).message("m").protocol(okhttp3.Protocol.HTTP_1_1)
            .request(okhttp3.Request.Builder().url("http://localhost/").build()).build()
        assertEquals(ApiError.ServiceUnavailable(null), failure(HttpException(Response.error<Any>(body, raw))))
        assertTrue(closed)
    }

    @Test fun activeCoroutineInterruptIsClassifiedAsTimeout() {
        // Known limit: a plain InterruptedIOException (not a cancellation) cannot be told apart
        // from OkHttp's call timeout without matching message text, so it maps to Timeout.
        assertSame(ApiError.Timeout, failure(InterruptedIOException("interrupted")))
    }

    /**
     * Cancels the running coroutine from inside the call and then throws [t]. If executeApiCall
     * returned a Failure, [returned] would be set; a correct executor throws instead.
     */
    private fun runCancelledWith(t: Throwable): Pair<Any?, Boolean> = runBlocking {
        val returned = AtomicReference<ApiResult<Unit>?>(null)
        val job = launch {
            val r = executeApiCall<Unit> {
                currentCoroutineContext().job.cancel()
                throw t
            }
            returned.set(r) // only reachable if the cancellation was swallowed
        }
        job.join()
        returned.get() to job.isCancelled
    }

    @Test fun cancellationWinsOverEveryKnownFailure() {
        val failures = listOf<Throwable>(
            IOException("x"), MissingAccessTokenException(), ForeignOriginException(),
            SerializationException("x"), http(503, """{"detail":"x"}"""), http(401),
            SocketTimeoutException("x"), InterruptedIOException("x")
        )
        for (t in failures) {
            val (returned, cancelled) = runCancelledWith(t)
            assertEquals("Failure must not be returned for ${t.javaClass.simpleName}", null, returned)
            assertTrue("coroutine must end cancelled for ${t.javaClass.simpleName}", cancelled)
        }
    }

    @Test fun errorBodyIsClosedEvenWhenTheCallerWasCancelled() {
        var closed = false
        val body = object : okhttp3.ResponseBody() {
            override fun contentType() = null
            override fun contentLength() = -1L
            override fun source() = okio.Buffer().writeUtf8("""{"detail":"x"}""").also { }.let {
                object : okio.ForwardingSource(it) {
                    override fun close() { closed = true; super.close() }
                }.buffer()
            }
        }
        val raw = okhttp3.Response.Builder().code(500).message("m").protocol(okhttp3.Protocol.HTTP_1_1)
            .request(okhttp3.Request.Builder().url("http://localhost/").build()).build()
        val (returned, cancelled) = runCancelledWith(HttpException(Response.error<Any>(body, raw)))
        assertEquals(null, returned)
        assertTrue(cancelled)
        assertTrue("error body must still be closed", closed)
    }

    @Test fun sameFailuresInAnActiveCoroutineStillReturnFailure() {
        assertSame(ApiError.Network, failure(IOException("x")))
        assertSame(ApiError.AuthenticationRequired, failure(MissingAccessTokenException()))
        assertSame(ApiError.ForeignOrigin, failure(ForeignOriginException()))
        assertSame(ApiError.ResponseContract, failure(SerializationException("x")))
        assertEquals(503, failure(http(503)).httpStatus)
    }
}
