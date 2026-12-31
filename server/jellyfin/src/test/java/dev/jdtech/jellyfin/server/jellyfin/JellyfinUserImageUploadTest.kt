package dev.jdtech.jellyfin.server.jellyfin

import android.app.Application
import android.provider.Settings
import com.sun.net.httpserver.HttpServer
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.domain.common.model.toUserId
import dev.jdtech.jellyfin.domain.server.model.ServerException
import java.net.InetSocketAddress
import java.util.Base64
import java.util.Collections
import java.util.concurrent.Executors
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension

@ExtendWith(RobolectricExtension::class)
@Config(sdk = [34], application = Application::class)
class JellyfinUserImageUploadTest {
    private val context = RuntimeEnvironment.getApplication()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val executor = Executors.newCachedThreadPool()

    private val requestPaths: MutableList<String> = Collections.synchronizedList(mutableListOf())
    @Volatile private var receivedContentType: String? = null
    @Volatile private var receivedAuth: String? = null
    @Volatile private var receivedBody: ByteArray = ByteArray(0)
    @Volatile private var userImageStatus = 204
    @Volatile private var legacyImageStatus = 204
    @Volatile private var returnedTag = "new-tag-123"

    private val address
        get() = "http://127.0.0.1:${server.address.port}"

    private val userId = "00000000-0000-0000-0000-000000000042"
    private lateinit var api: JellyfinApi
    private lateinit var connector: JellyfinServerConnector

    @BeforeEach
    fun setUp() {
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ANDROID_ID, "test")
        server.createContext("/") { exchange ->
            val pathWithQuery =
                exchange.requestURI.rawPath +
                    (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
            requestPaths += "${exchange.requestMethod} $pathWithQuery"
            when {
                exchange.requestMethod == "POST" && exchange.requestURI.path == "/UserImage" -> {
                    receivedContentType = exchange.requestHeaders.getFirst("Content-Type")
                    receivedAuth = exchange.requestHeaders.getFirst("Authorization")
                    receivedBody = exchange.requestBody.readBytes()
                    exchange.sendResponseHeaders(userImageStatus, -1)
                    exchange.close()
                }
                exchange.requestMethod == "POST" &&
                    exchange.requestURI.path == "/Users/$userId/Images/Primary" -> {
                    receivedContentType = exchange.requestHeaders.getFirst("Content-Type")
                    receivedAuth = exchange.requestHeaders.getFirst("Authorization")
                    receivedBody = exchange.requestBody.readBytes()
                    exchange.sendResponseHeaders(legacyImageStatus, -1)
                    exchange.close()
                }
                exchange.requestMethod == "GET" && exchange.requestURI.path == "/Users/Me" -> {
                    val body =
                        """{"Id":"$userId","Name":"Miles","PrimaryImageTag":"$returnedTag",""" +
                            """"HasPassword":true,"HasConfiguredPassword":true,""" +
                            """"HasConfiguredEasyPassword":false,"EnableAutoLogin":false}"""
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, body.toByteArray().size.toLong())
                    exchange.responseBody.use { it.write(body.toByteArray()) }
                }
                else -> {
                    exchange.sendResponseHeaders(404, -1)
                    exchange.close()
                }
            }
        }
        server.executor = executor
        server.start()
        api = JellyfinApi(context)
        connector = JellyfinServerConnector(api)
    }

    @AfterEach
    fun tearDown() {
        server.stop(0)
        executor.shutdownNow()
    }

    @Test
    fun `uploads base64 jpeg with exact content type and returns fresh tag`() = runBlocking {
        val rawBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0x03, 0xFF.toByte())

        val tag =
            connector.uploadUserImage(
                address = address,
                accessToken = "secret-token",
                userId = userId.toUserId(),
                imageBytes = rawBytes,
                contentType = "image/jpeg",
            )

        assertEquals("new-tag-123", tag)
        assertEquals("image/jpeg", receivedContentType)
        assertTrue(receivedAuth.orEmpty().contains("Token=\"secret-token\""))
        assertContentEquals(rawBytes, Base64.getDecoder().decode(receivedBody))
        assertTrue("POST /UserImage?userId=$userId" in requestPaths)
    }

    @Test
    fun `falls back to legacy user images endpoint on 404`() = runBlocking {
        userImageStatus = 404
        val rawBytes = byteArrayOf(1, 2, 3, 4)

        val tag =
            connector.uploadUserImage(
                address = address,
                accessToken = "secret-token",
                userId = userId.toUserId(),
                imageBytes = rawBytes,
                contentType = "image/jpeg",
            )

        assertEquals("new-tag-123", tag)
        assertTrue("POST /UserImage?userId=$userId" in requestPaths)
        assertTrue("POST /Users/$userId/Images/Primary" in requestPaths)
    }

    @Test
    fun `server error throws HttpStatus`() = runBlocking {
        userImageStatus = 403

        val error =
            assertFailsWith<ServerException.HttpStatus> {
                connector.uploadUserImage(
                    address = address,
                    accessToken = "secret-token",
                    userId = userId.toUserId(),
                    imageBytes = byteArrayOf(1, 2, 3),
                    contentType = "image/jpeg",
                )
            }
        assertEquals(403, error.status)
    }
}
