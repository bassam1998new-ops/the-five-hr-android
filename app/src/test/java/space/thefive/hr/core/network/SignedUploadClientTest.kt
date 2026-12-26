package space.thefive.hr.core.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class SignedUploadClientTest {

    @Test
    fun signsAndUploadsBytesDirectlyToHttpsStorageWithoutLeakingAuthHeaders() = runTest {
        var capturedSignRequest: HttpRequestData? = null
        var capturedStorageRequest: HttpRequestData? = null

        val apiEngine = MockEngine { request ->
            capturedSignRequest = request
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "uploadUrl": "https://storage.example.test/bucket/uploads/doc.pdf?token=sig123",
                        "storagePath": "org-1/uploads/doc.pdf",
                        "headers": {
                          "x-upsert": "true",
                          "Authorization": "Bearer leaked-should-be-stripped",
                          "X-Workplace-Id": "wp-should-be-stripped"
                        },
                        "expiresAt": "2026-12-26T12:00:00Z"
                      },
                      "meta": { "requestId": "req-sign-1" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }

        val storageEngine = MockEngine { request ->
            capturedStorageRequest = request
            respond(
                content = "",
                status = HttpStatusCode.OK,
            )
        }

        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-session", "ref-session", persistRefresh = false)
            setWorkplaceId("wp-99")
        }
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = apiEngine,
        )
        val uploader = SignedUploadClient(
            apiClient = apiClient,
            engine = storageEngine,
        )

        val payload = "pdf-binary-bytes".toByteArray()
        val result = uploader.upload(
            purpose = "employee_document",
            fileName = "contract.pdf",
            contentType = "application/pdf",
            bytes = payload,
            idempotencyKey = "idem-upload-1",
        )
        uploader.close()
        apiClient.close()

        assertTrue(result is ApiResult.Success)
        val completed = (result as ApiResult.Success).data
        assertEquals("org-1/uploads/doc.pdf", completed.storagePath)
        assertEquals("req-sign-1", completed.requestId)

        val signReq = checkNotNull(capturedSignRequest)
        assertEquals(HttpMethod.Post, signReq.method)
        assertEquals("https://api.staging.thefive.space/v1/uploads/sign", signReq.url.toString())
        assertEquals("Bearer acc-session", signReq.headers[HttpHeaders.Authorization])
        assertEquals("wp-99", signReq.headers[ApiV1Client.HEADER_WORKPLACE_ID])
        assertEquals("idem-upload-1", signReq.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY])

        val putReq = checkNotNull(capturedStorageRequest)
        assertEquals(HttpMethod.Put, putReq.method)
        assertEquals("https://storage.example.test/bucket/uploads/doc.pdf?token=sig123", putReq.url.toString())
        assertNull(putReq.headers[HttpHeaders.Authorization])
        assertNull(putReq.headers[ApiV1Client.HEADER_WORKPLACE_ID])
        assertEquals("true", putReq.headers["x-upsert"])
        assertEquals("application/pdf", putReq.body.contentType?.toString())
        val bodyBytes = (putReq.body as OutgoingContent.ByteArrayContent).bytes()
        assertArrayEquals(payload, bodyBytes)
    }

    @Test
    fun rejectsNonHttpsUploadUrlBeforeContactingStorage() = runTest {
        val storageCalls = AtomicInteger(0)
        val apiEngine = MockEngine {
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "uploadUrl": "http://insecure.example.test/upload",
                        "storagePath": "org-1/uploads/doc.pdf"
                      },
                      "meta": { "requestId": "req-sign-unsafe" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val storageEngine = MockEngine {
            storageCalls.incrementAndGet()
            respond("", HttpStatusCode.OK)
        }

        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = apiEngine,
        )
        val uploader = SignedUploadClient(
            apiClient = apiClient,
            engine = storageEngine,
        )

        val result = uploader.upload(
            purpose = "employee_document",
            fileName = "contract.pdf",
            contentType = "application/pdf",
            bytes = byteArrayOf(1, 2, 3),
        )
        uploader.close()
        apiClient.close()

        assertTrue(result is ApiResult.Failure)
        val failure = result as ApiResult.Failure
        assertEquals(SignedUploadClient.CODE_UNSAFE_UPLOAD_URL, failure.code)
        assertEquals("req-sign-unsafe", failure.requestId)
        assertEquals(0, storageCalls.get())
    }

    @Test
    fun returnsFailureAndNetworkErrorWhenStoragePutFails() = runTest {
        var throwIo = false
        val apiEngine = MockEngine {
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "uploadUrl": "https://storage.example.test/bucket/uploads/doc.pdf",
                        "storagePath": "org-1/uploads/doc.pdf"
                      },
                      "meta": { "requestId": "req-sign-err" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val storageEngine = MockEngine {
            if (throwIo) {
                throw IOException("socket closed")
            }
            respond("Forbidden", HttpStatusCode.Forbidden)
        }

        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = apiEngine,
        )
        val uploader = SignedUploadClient(
            apiClient = apiClient,
            engine = storageEngine,
        )

        val httpFailure = uploader.upload(
            purpose = "employee_document",
            fileName = "contract.pdf",
            contentType = "application/pdf",
            bytes = byteArrayOf(1, 2, 3),
        )
        assertTrue(httpFailure is ApiResult.Failure)
        val failure = httpFailure as ApiResult.Failure
        assertEquals(SignedUploadClient.CODE_STORAGE_UPLOAD_FAILED, failure.code)
        assertEquals(403, failure.statusCode)
        assertEquals("req-sign-err", failure.requestId)

        throwIo = true
        val netFailure = uploader.upload(
            purpose = "employee_document",
            fileName = "contract.pdf",
            contentType = "application/pdf",
            bytes = byteArrayOf(1, 2, 3),
        )
        assertTrue(netFailure is ApiResult.NetworkError)
        assertEquals("req-sign-err", (netFailure as ApiResult.NetworkError).requestId)

        uploader.close()
        apiClient.close()
    }

    @Test
    fun rejectsMalformedHttpsUrlWithoutHostBeforeContactingStorage() = runTest {
        val storageCalls = AtomicInteger(0)
        val apiEngine = MockEngine {
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "uploadUrl": "https:///bucket/uploads/doc.pdf",
                        "storagePath": "org-1/uploads/doc.pdf"
                      },
                      "meta": { "requestId": "req-sign-nohost" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val storageEngine = MockEngine {
            storageCalls.incrementAndGet()
            respond("", HttpStatusCode.OK)
        }

        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = apiEngine,
        )
        val uploader = SignedUploadClient(apiClient = apiClient, engine = storageEngine)

        val result = uploader.upload(
            purpose = "employee_document",
            fileName = "contract.pdf",
            contentType = "application/pdf",
            bytes = byteArrayOf(1, 2, 3),
        )
        uploader.close()
        apiClient.close()

        assertTrue(result is ApiResult.Failure)
        val failure = result as ApiResult.Failure
        assertEquals(SignedUploadClient.CODE_UNSAFE_UPLOAD_URL, failure.code)
        assertEquals("req-sign-nohost", failure.requestId)
        assertEquals(0, storageCalls.get())
    }

    @Test
    fun rejectsBlankStoragePathBeforeContactingStorage() = runTest {
        val storageCalls = AtomicInteger(0)
        val apiEngine = MockEngine {
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "uploadUrl": "https://storage.example.test/bucket/uploads/doc.pdf",
                        "storagePath": "   "
                      },
                      "meta": { "requestId": "req-sign-blankpath" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val storageEngine = MockEngine {
            storageCalls.incrementAndGet()
            respond("", HttpStatusCode.OK)
        }

        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = apiEngine,
        )
        val uploader = SignedUploadClient(apiClient = apiClient, engine = storageEngine)

        val result = uploader.upload(
            purpose = "employee_document",
            fileName = "contract.pdf",
            contentType = "application/pdf",
            bytes = byteArrayOf(1, 2, 3),
        )
        uploader.close()
        apiClient.close()

        assertTrue(result is ApiResult.Failure)
        val failure = result as ApiResult.Failure
        assertEquals(SignedUploadClient.CODE_INVALID_UPLOAD_RESPONSE, failure.code)
        assertEquals("req-sign-blankpath", failure.requestId)
        assertEquals(0, storageCalls.get())
    }

    @Test
    fun doesNotFollowRedirectsDuringStoragePut() = runTest {
        val storageCalls = AtomicInteger(0)
        val apiEngine = MockEngine {
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "uploadUrl": "https://storage.example.test/bucket/uploads/doc.pdf",
                        "storagePath": "org-1/uploads/doc.pdf"
                      },
                      "meta": { "requestId": "req-sign-redir" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val storageEngine = MockEngine {
            storageCalls.incrementAndGet()
            respond(
                content = "",
                status = HttpStatusCode.Found,
                headers = headersOf(HttpHeaders.Location, "http://insecure.example.test/steal"),
            )
        }

        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = apiEngine,
        )
        val uploader = SignedUploadClient(apiClient = apiClient, engine = storageEngine)

        val result = uploader.upload(
            purpose = "employee_document",
            fileName = "contract.pdf",
            contentType = "application/pdf",
            bytes = byteArrayOf(1, 2, 3),
        )
        uploader.close()
        apiClient.close()

        assertEquals(1, storageCalls.get())
        assertTrue(result is ApiResult.Failure)
        val failure = result as ApiResult.Failure
        assertEquals(SignedUploadClient.CODE_STORAGE_UPLOAD_FAILED, failure.code)
        assertEquals(302, failure.statusCode)
    }
}
