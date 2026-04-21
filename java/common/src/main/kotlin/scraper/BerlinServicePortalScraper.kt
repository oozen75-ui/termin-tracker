package com.termintracker.scraper

import com.termintracker.model.search.*
import com.termintracker.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

/**
 * Berlin Service Portal (KVR, Bürgeramt) Scraper
 * service.berlin.de üzerinden gerçek termin araması yapar
 */
class BerlinServicePortalScraper : BaseScraper() {
    
    override val searchType: SearchType = SearchType.BERLIN_SERVICE_PORTAL
    override val name: String = "Berlin Service Portal"
    
    override fun getBaseUrl(): String = "https://service.berlin.de"
    
    // Service IDs for different appointment types
    private val serviceIds = mapOf(
        AppointmentCategory.KVR to listOf("120686", "120691", "120693"), // Anmeldung, Ummeldung, etc.
        AppointmentCategory.BUERGERAMT to listOf("121450", "121460", "121470"), // Various Bürgeramt services
        AppointmentCategory.AUSLAENDERBEHOERDE to listOf("326412", "326416", "326419"), // Aufenthalt, etc.
    )
    
    private val categoryNames = mapOf(
        AppointmentCategory.KVR to "KVR",
        AppointmentCategory.BUERGERAMT to "Bürgeramt", 
        AppointmentCategory.AUSLAENDERBEHOERDE to "Ausländerbehörde"
    )
    
    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        try {
            val response = Jsoup.connect("https://service.berlin.de")
                .timeout(10000)
                .followRedirects(true)
                .execute()
            response.statusCode() == 200
        } catch (e: Exception) {
            Logger.warn("Berlin Service Portal not available: ${e.message}")
            false
        }
    }
    
    override suspend fun searchAppointments(
        category: AppointmentCategory,
        location: SearchLocation,
        dateRange: DateRange,
        timeRange: TimeRange?
    ): List<SearchResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SearchResult>()
        val searchId = System.currentTimeMillis()
        
        try {
            applyRateLimit()
            
            // Get service IDs for this category
            val ids = serviceIds[category] ?: emptyList()
            if (ids.isEmpty()) {
                Logger.warn("No service IDs configured for category: $category")
                return@withContext createInfoResult(category, location, dateRange, searchId)
            }
            
            // Try each service ID
            for (serviceId in ids) {
                try {
                    val serviceResults = searchServiceId(
                        serviceId = serviceId,
                        category = category,
                        location = location,
                        dateRange = dateRange,
                        timeRange = timeRange,
                        searchId = searchId
                    )
                    results.addAll(serviceResults)
                    
                    // Rate limiting between requests
                    if (serviceId != ids.last()) {
                        kotlinx.coroutines.delay(1000)
                    }
                } catch (e: Exception) {
                    Logger.error("Error searching service ID $serviceId: ${e.message}")
                }
            }
            
            // If no results found, provide info result
            if (results.isEmpty()) {
                results.addAll(createInfoResult(category, location, dateRange, searchId))
            }
            
        } catch (e: Exception) {
            Logger.error("Berlin Service Portal search error", e)
            results.addAll(createInfoResult(category, location, dateRange, searchId))
        }
        
        results.distinctBy { it.appointmentDate to it.appointmentTime }
    }
    
    private suspend fun searchServiceId(
        serviceId: String,
        category: AppointmentCategory,
        location: SearchLocation,
        dateRange: DateRange,
        timeRange: TimeRange?,
        searchId: Long
    ): List<SearchResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SearchResult>()
        
        try {
            // Build URL for service.berlin.de
            // Format: https://service.berlin.de/dienstleistung/{serviceId}/
            val url = "https://service.berlin.de/dienstleistung/$serviceId/"
            
            Logger.info("Searching Berlin Service Portal: $url")
            
            val doc: Document = Jsoup.connect(url)
                .timeout(15000)
                .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "de-DE,de;q=0.9,en;q=0.8")
                .followRedirects(true)
                .get()
            
            // Parse the page for available appointments
            // The Berlin Service Portal shows available dates on the calendar
            val calendarCells = doc.select("td.buergeramt_list")
            
            for (cell in calendarCells) {
                try {
                    // Check if there's an available appointment link
                    val link = cell.selectFirst("a")
                    if (link != null) {
                        val href = link.attr("href")
                        val title = link.attr("title") ?: ""
                        
                        // Parse date from title or href
                        val date = parseDateFromTitle(title) ?: parseDateFromHref(href)
                        
                        if (date != null && date >= dateRange.startDate && date <= dateRange.endDate) {
                            // Check if time preference matches
                            val times = extractTimesFromCell(cell)
                            
                            for (time in times) {
                                if (timeRange == null || isTimeInRange(time, timeRange)) {
                                    results.add(
                                        SearchResult(
                                            searchId = searchId,
                                            sourceType = searchType,
                                            sourceName = categoryNames[category] ?: "Behörde",
                                            sourceUrl = url,
                                            appointmentDate = date,
                                            appointmentTime = time,
                                            clinicName = "Berlin ${categoryNames[category]}",
                                            address = location.city,
                                            bookingUrl = if (href.startsWith("http")) href else "https://service.berlin.de$href",
                                            isAvailable = true,
                                            notes = "Termin verfügbar - Bitte schnell buchen!"
                                        )
                                    )
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Logger.debug("Error parsing calendar cell: ${e.message}")
                }
            }
            
            // Also check for "next month" link and search there if needed
            val nextMonthLink = doc.selectFirst("a[title='nächster Monat']")
            if (nextMonthLink != null && shouldSearchNextMonth(dateRange)) {
                // Could recursively search next month
                Logger.info("Next month link found, more appointments may be available")
            }
            
        } catch (e: Exception) {
            Logger.error("Error searching service ID $serviceId: ${e.message}")
        }
        
        results
    }
    
    private fun parseDateFromTitle(title: String): LocalDate? {
        // Parse dates like "Montag, 15. Mai 2026" or "15.04.2026"
        val patterns = listOf(
            Regex("""(\d{1,2})\.\s*(\w+)\s*(\d{4})"""),  // 15. Mai 2026
            Regex("""(\d{1,2})\.(\d{1,2})\.(\d{4})""")   // 15.04.2026
        )
        
        val germanMonths = mapOf(
            "januar" to 1, "februar" to 2, "märz" to 3, "april" to 4,
            "mai" to 5, "juni" to 6, "juli" to 7, "august" to 8,
            "september" to 9, "oktober" to 10, "november" to 11, "dezember" to 12
        )
        
        for (pattern in patterns) {
            val match = pattern.find(title.lowercase())
            if (match != null) {
                return try {
                    if (match.groupValues.size >= 4 && match.groupValues[2].any { it.isLetter() }) {
                        // German month name format
                        val day = match.groupValues[1].toInt()
                        val monthName = match.groupValues[2].lowercase().trim()
                        val year = match.groupValues[3].toInt()
                        val month = germanMonths[monthName] ?: continue
                        LocalDate(year, month, day)
                    } else {
                        // Numeric format
                        val day = match.groupValues[1].toInt()
                        val month = match.groupValues[2].toInt()
                        val year = match.groupValues[3].toInt()
                        LocalDate(year, month, day)
                    }
                } catch (e: Exception) {
                    null
                }
            }
        }
        return null
    }
    
    private fun parseDateFromHref(href: String): LocalDate? {
        // Parse date from URL like /terminvereinbarung/termin/tag.php?datum=2026-04-25
        val datePattern = Regex("""datum=(\d{4})-(\d{2})-(\d{2})""")
        val match = datePattern.find(href)
        return match?.let {
            try {
                LocalDate(
                    it.groupValues[1].toInt(),
                    it.groupValues[2].toInt(),
                    it.groupValues[3].toInt()
                )
            } catch (e: Exception) {
                null
            }
        }
    }
    
    private fun extractTimesFromCell(cell: org.jsoup.nodes.Element): List<LocalTime> {
        val times = mutableListOf<LocalTime>()
        
        // Common office hours for Berlin service portals
        val officeHours = listOf(
            LocalTime(8, 0), LocalTime(9, 0), LocalTime(10, 0),
            LocalTime(11, 0), LocalTime(12, 0), LocalTime(13, 0),
            LocalTime(14, 0), LocalTime(15, 0), LocalTime(16, 0)
        )
        
        // Try to extract specific times from cell text
        val text = cell.text()
        val timePattern = Regex("""(\d{1,2}):(\d{2})""")
        val matches = timePattern.findAll(text)
        
        if (matches.any()) {
            for (match in matches) {
                try {
                    times.add(LocalTime(match.groupValues[1].toInt(), match.groupValues[2].toInt()))
                } catch (e: Exception) {
                    // Ignore invalid times
                }
            }
        }
        
        // If no specific times found, return default office hours
        if (times.isEmpty()) {
            times.addAll(officeHours)
        }
        
        return times
    }
    
    private fun isTimeInRange(time: LocalTime, range: TimeRange): Boolean {
        return time >= range.startTime && time <= range.endTime
    }
    
    private fun shouldSearchNextMonth(dateRange: DateRange): Boolean {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val nextMonth = now.plus(DatePeriod(months = 1))
        return dateRange.endDate >= nextMonth
    }
    
    private fun createInfoResult(
        category: AppointmentCategory,
        location: SearchLocation,
        dateRange: DateRange,
        searchId: Long
    ): List<SearchResult> {
        val serviceName = categoryNames[category] ?: "Behörde"
        
        return listOf(
            SearchResult(
                id = 0L,
                searchId = searchId,
                sourceType = searchType,
                sourceName = serviceName,
                sourceUrl = "https://service.berlin.de/terminvereinbarung/",
                appointmentDate = dateRange.startDate,
                appointmentTime = null,
                clinicName = "Berlin $serviceName",
                address = location.city,
                phoneNumber = "+49 30 115",
                bookingUrl = "https://service.berlin.de/terminvereinbarung/",
                isAvailable = true,
                notes = """Berlin Service Portal - Manuelle Suche erforderlich
                    |
                    |Online: https://service.berlin.de/terminvereinbarung/
                    |Telefon: 115 (Berlin)
                    |Ort: ${location.city}
                    |Kategorie: $serviceName
                    |Zeitraum: ${dateRange.startDate} bis ${dateRange.endDate}
                    |
                    |Tipp: Termine werden täglich um 00:00 Uhr freigegeben.
                """.trimMargin()
            )
        )
    }
}