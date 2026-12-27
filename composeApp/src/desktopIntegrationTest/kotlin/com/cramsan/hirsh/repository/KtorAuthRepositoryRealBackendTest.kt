package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.AccountDocumentType
import com.cramsan.hirsh.model.AccountProfile
import com.cramsan.hirsh.model.NewAccount
import com.cramsan.hirsh.network.ApiConfig
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.network.XsrfHeaderPlugin
import com.cramsan.hirsh.network.installApiErrorValidator
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.url
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URI
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [KtorAuthRepository.changePassword] against a real, separately-running backend (Tier 1 of
 * `.claude/skills/_shared/real-backend-check.md`), on an account created for this test. Skips like
 * [KtorEpisodeRepositoryRealBackendTest] when there's no backend or no credentials.
 */
class KtorAuthRepositoryRealBackendTest {

    private val username: String? = System.getenv("HIRSH_ADMIN_USERNAME")
    private val password: String? = System.getenv("HIRSH_ADMIN_PASSWORD")

    @Before
    fun checkBackendReachable() {
        val reachable = try {
            (URI("${ApiConfig.BASE_URL}/actuator/health").toURL().openConnection() as HttpURLConnection)
                .apply {
                    connectTimeout = 2000
                    readTimeout = 2000
                }
                .responseCode
            true
        } catch (e: Exception) {
            false
        }
        assumeTrue("No backend reachable at ${ApiConfig.BASE_URL}", reachable)
        assumeTrue("HIRSH_ADMIN_USERNAME/HIRSH_ADMIN_PASSWORD are not set", username != null && password != null)
    }

    /** The exact plugin stack from `di/AppModule.kt`. */
    private fun realHttpClient() = HttpClient(CIO) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; isLenient = true }) }
        install(Logging) { level = LogLevel.INFO }
        install(HttpCookies)
        install(XsrfHeaderPlugin)
        installApiErrorValidator(onUnauthorized = {})
        defaultRequest { url(ApiConfig.BASE_URL) }
    }

    @Test
    fun changesTheSignedInUsersOwnPassword() = runTest {
        val admin = realHttpClient()
        KtorAuthRepository(admin).login(username!!, password!!).getOrThrow()
        val suffix = Random.nextInt(100_000, 999_999).toString()
        val user = "pwd$suffix"
        KtorAccountRepository(admin).addAccount(
            NewAccount(
                firstName = "Cuenta",
                lastName = "Clave",
                secondLastName = "",
                username = user,
                documentType = AccountDocumentType.FOREIGN_ID,
                documentNumber = "7$suffix",
                roleCode = "NURSING",
                profile = AccountProfile(),
            ),
            temporaryPassword = "Temp0ral-$suffix",
        )
        val repository = KtorAuthRepository(realHttpClient())
        repository.login(user, "Temp0ral-$suffix").getOrThrow()

        val refused = assertFailsWith<ApiException> { repository.changePassword("not-it", "Nueva-$suffix") }
        assertEquals(ApiError.Forbidden, refused.error)

        repository.changePassword("Temp0ral-$suffix", "Nueva-$suffix")

        assertEquals(user, repository.restoreSession()?.username, "the session must survive the change")
        val fresh = KtorAuthRepository(realHttpClient())
        assertTrue(fresh.login(user, "Temp0ral-$suffix").isFailure, "the old password must stop working")
        assertEquals(user, fresh.login(user, "Nueva-$suffix").getOrThrow().username)
    }
}
