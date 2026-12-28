package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.AccessLogFilter
import com.cramsan.hirsh.model.AccessLogPage
import com.cramsan.hirsh.network.dto.AccessLogEntryDto
import com.cramsan.hirsh.network.dto.PageResponse
import com.cramsan.hirsh.network.dto.toDomain
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * The access trail, of one patient (HISS-624) or of all. Read-only: the backend writes entries itself, there's no
 * endpoint to create one. Requires `AUDIT_READ` -- callers without it get an
 * [com.cramsan.hirsh.network.ApiException] carrying [com.cramsan.hirsh.network.ApiError.Forbidden].
 */
interface AccessLogRepository {
    /**
     * The [ACCESS_LOG_PAGE_SIZE] most recent entries for [patientId], newest first. Only the
     * first page: the trail grows with every record view (reading it is itself logged), so
     * fetching all of it the way the patient list does would only get slower over time.
     */
    fun getPatientAccessLog(patientId: String): Flow<AccessLogPage>

    /** The entries of all patients that [filter] lets through, newest first: the [page]th [ACCESS_LOG_PAGE_SIZE] of them, from 0. */
    fun getAccessLog(filter: AccessLogFilter, page: Int): Flow<AccessLogPage>
}

const val ACCESS_LOG_PAGE_SIZE = 50

class KtorAccessLogRepository(private val httpClient: HttpClient) : AccessLogRepository {
    override fun getPatientAccessLog(patientId: String): Flow<AccessLogPage> =
        entries("/api/v1/patients/$patientId/access-logs", page = 0)

    override fun getAccessLog(filter: AccessLogFilter, page: Int): Flow<AccessLogPage> = entries("/api/v1/access-logs", page) {
        // A null parameter is left out.
        parameter("action", filter.action?.name)
        parameter("userId", filter.userId)
        parameter("patientId", filter.patientId)
        parameter("occurredFrom", filter.from)
        parameter("occurredTo", filter.to)
    }

    private fun entries(path: String, page: Int, filters: HttpRequestBuilder.() -> Unit = {}): Flow<AccessLogPage> = flow {
        val response = httpClient.get(path) {
            parameter("page", page)
            parameter("size", ACCESS_LOG_PAGE_SIZE)
            filters()
        }.body<PageResponse<AccessLogEntryDto>>()
        emit(AccessLogPage(entries = response.content.map { it.toDomain() }, totalEntries = response.page.totalElements))
    }
}
