package com.termintracker.scraper

import com.termintracker.model.search.*
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.Serializable

@Serializable
data class OfflineDoctor(
    val id: String,
    val name: String,
    val address: String,
    val specialty: String,
    val insurance: List<String>,
    val nextAvailable: String,
    val rating: Double,
    val reviewCount: Int
)

@Serializable
data class OfflineDatabase(
    val doctors: List<OfflineDoctor>
)

class OfflineDataScraper : BaseScraper() {
    override val searchType = SearchType.GENERIC
    override val name = "OfflineData"
    
    override fun getBaseUrl() = ""
    
    override suspend fun isAvailable() = true
    
    override suspend fun searchAppointments(
        category: AppointmentCategory,
        location: SearchLocation,
        dateRange: DateRange,
        timeRange: TimeRange?
    ): List<SearchResult> {
        val json = java.io.File("src/main/resources/berlin_mrt_doctors.json").readText()
        val db = Json.decodeFromString<OfflineDatabase>(json)
        
        return db.doctors.mapIndexed { index, doctor ->
            SearchResult(
                id = System.currentTimeMillis() + index,
                searchId = 0,
                sourceType = SearchType.GENERIC,
                sourceName = doctor.name,
                sourceUrl = "",
                appointmentDate = dateRange.startDate,
                appointmentTime = null,
                doctorName = doctor.name,
                clinicName = doctor.name,
                address = doctor.address,
                phoneNumber = null,
                bookingUrl = "",
                isAvailable = true,
                foundAt = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()),
                isNotified = false,
                notifiedAt = null
            )
        }
    }
}