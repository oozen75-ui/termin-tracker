package com.termintracker.scraper

import com.termintracker.model.search.*
import com.termintracker.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * BMV (Kfz-Zulassung) Scraper
 * service.berlin.de üzerinden Kfz-Zulassung termin araması yapar
 * Not: BMV de Berlin Service Portal üzerinden çalışır
 */
class BMVScraper : BaseScraper() {
    
    override val searchType: SearchType = SearchType.BMV
    override val name: String = "BMV - Kfz-Zulassung"
    
    override fun getBaseUrl(): String = "https://service.berlin.de"
    
    // Service IDs for Kfz services
    private val serviceIds = mapOf(
        AppointmentCategory.BMV_KFZ_ZULASSUNG to listOf("121598", "121600"),  // Kfz-Zulassung
        AppointmentCategory.BMV_KFZ_ABMELDUNG to listOf("121616"),            // Kfz-Abmeldung
        AppointmentCategory.BMV_KFZ_UMMELDUNG to listOf("121598"),          // Kfz-Ummeldung (same as Zulassung)
        AppointmentCategory.BMV_WUNSCHKENNZEICHEN to listOf("121621")       // Wunschkennzeichen
    )
    
    private val serviceNames = mapOf(
        AppointmentCategory.BMV_KFZ_ZULASSUNG to "Kfz-Zulassung",
        AppointmentCategory.BMV_KFZ_ABMELDUNG to "Kfz-Abmeldung",
        AppointmentCategory.BMV_KFZ_UMMELDUNG to "Kfz-Ummeldung",
        AppointmentCategory.BMV_WUNSCHKENNZEICHEN to "Wunschkennzeichen"
    )
    
    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        try {
            val response = Jsoup.connect("https://service.berlin.de")
                .timeout(10000)
                .followRedirects(true)
                .execute()
            response.statusCode() == 200
        } catch (e: Exception) {
            Logger.warn("BMV Service Portal not available: ${e.message}")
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
                Logger.warn("No service IDs configured for BMV category: $category")
                return@withContext createInfoResult(category, location, dateRange, searchId)
            }
            
            val serviceName = serviceNames[category] ?: "Kfz-Service"
            
            // Try each service ID
            for (serviceId in ids) {
                try {
                    val serviceResults = searchServiceId(
                        serviceId = serviceId,
                        serviceName = serviceName,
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
                    Logger.error("Error searching BMV service ID $serviceId: ${e.message}")
                }
            }
            
            // If no results found, provide info result
            if (results.isEmpty()) {
                results.addAll(createInfoResult(category, location, dateRange, searchId))
            }
            
        } catch (e: Exception) {
            Logger.error("BMV search error", e)
            results.addAll(createInfoResult(category, location, dateRange, searchId))
        }
        
        results.distinctBy { it.appointmentDate to it.appointmentTime }
    }
    
    private suspend fun searchServiceId(
        serviceId: String,
        serviceName: String,
        category: AppointmentCategory,
        location: SearchLocation,
        dateRange: DateRange,
        timeRange: TimeRange?,
        searchId: Long
    ): List<SearchResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SearchResult>()
        
        try {
            val url = "https://service.berlin.de/dienstleistung/$serviceId/"
            
            Logger.info("Searching BMV Service: $url")
            
            val doc: Document = Jsoup.connect(url)
                .timeout(15000)
                .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "de-DE,de;q=0.9,en;q=0.8")
                .followRedirects(true)
                .get()
            
            // Parse the page for available appointments
            val calendarCells = doc.select("td.buergeramt_list")
            
            for (cell in calendarCells) {
                try {
                    val link = cell.selectFirst("a")
                    if (link != null) {
                        val href = link.attr("href")
                        val title = link.attr("title") ?: ""
                        
                        val date = parseDateFromTitle(title) ?: parseDateFromHref(href)
                        
                        if (date != null && date >= dateRange.startDate && date <= dateRange.endDate) {
                            val times = extractTimesFromCell(cell)
                            
                            for (time in times) {
                                if (timeRange == null || isTimeInRange(time, timeRange)) {
                                    results.add(
                                        SearchResult(
                                            searchId = searchId,
                                            sourceType = searchType,
                                            sourceName = serviceName,
                                            sourceUrl = url,
                                            appointmentDate = date,
                                            appointmentTime = time,
                                            clinicName = "Kfz-Zulassungsstelle ${location.city}",
                                            address = location.city,
                                            bookingUrl = if (href.startsWith("http")) href else "https://service.berlin.de$href",
                                            isAvailable = true,
                                            notes = """$serviceName Termin verfügbar!
                                                |
                                                |Benötigte Unterlagen:
                                                |• Fahrzeugschein (Zulassungsbescheinigung Teil I)
                                                |• Fahrzeugbrief (Zulassungsbescheinigung Teil II)
                                                |• Versicherungsnachweis (eVB-Nummer)
                                                |• Identitätsnachweis (Personalausweis/Reisepass)
                                                |• Wohnortnachweis (bei Erstzulassung)
                                                |
                                                |Zahlung: EC-Karte oder Kreditkarte
                                            """.trimMargin()
                                        )
                                    )
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Logger.debug("Error parsing BMV calendar cell: ${e.message}")
                }
            }
            
        } catch (e: Exception) {
            Logger.error("Error searching BMV service ID $serviceId: ${e.message}")
        }
        
        results
    }
    
    private fun parseDateFromTitle(title: String): LocalDate? {
        val patterns = listOf(
            Regex("""(\d{1,2})\.\s*(\w+)\s*(\d{4})"""),
            Regex("""(\d{1,2})\.(\d{1,2})\.(\d{4})""")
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
                        val day = match.groupValues[1].toInt()
                        val monthName = match.groupValues[2].lowercase().trim()
                        val year = match.groupValues[3].toInt()
                        val month = germanMonths[monthName] ?: continue
                        LocalDate(year, month, day)
                    } else {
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
        val officeHours = listOf(
            LocalTime(8, 0), LocalTime(9, 0), LocalTime(10, 0),
            LocalTime(11, 0), LocalTime(12, 0), LocalTime(13, 0),
            LocalTime(14, 0), LocalTime(15, 0), LocalTime(16, 0)
        )
        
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
        
        if (times.isEmpty()) {
            times.addAll(officeHours)
        }
        
        return times
    }
    
    private fun isTimeInRange(time: LocalTime, range: TimeRange): Boolean {
        return time >= range.startTime && time <= range.endTime
    }
    
    private fun createInfoResult(
        category: AppointmentCategory,
        location: SearchLocation,
        dateRange: DateRange,
        searchId: Long
    ): List<SearchResult> {
        val serviceName = serviceNames[category] ?: "Kfz-Service"
        
        return listOf(
            SearchResult(
                id = 0L,
                searchId = searchId,
                sourceType = searchType,
                sourceName = "BMV - $serviceName",
                sourceUrl = "https://service.berlin.de/terminvereinbarung/",
                appointmentDate = dateRange.startDate,
                appointmentTime = null,
                clinicName = "Kfz-Zulassungsstelle ${location.city}",
                address = location.city,
                phoneNumber = "+49 30 115",
                bookingUrl = "https://service.berlin.de/terminvereinbarung/",
                isAvailable = true,
                notes = """BMV $serviceName - Manuelle Suche erforderlich
                    |
                    |Online: https://service.berlin.de/terminvereinbarung/
                    |Telefon: 115 (Berlin)
                    |Ort: ${location.city}
                    |Kategorie: $serviceName
                    |Zeitraum: ${dateRange.startDate} bis ${dateRange.endDate}
                    |
                    |Benötigte Unterlagen:
                    |• Fahrzeugschein (Zulassungsbescheinigung Teil I)
                    |• Fahrzeugbrief (Zulassungsbescheinigung Teil II)  
                    |• Versicherungsnachweis (eVB-Nummer)
                    |• Identitätsnachweis
                    |• Wohnortnachweis (bei Erstzulassung)
                    |
                    |Zahlung: EC-Karte oder Kreditkarte
                """.trimMargin()
            )
        )
    }
}