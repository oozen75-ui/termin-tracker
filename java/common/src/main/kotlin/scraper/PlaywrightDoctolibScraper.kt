package com.termintracker.scraper

import com.termintracker.model.search.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.*
import com.microsoft.playwright.*
import com.microsoft.playwright.options.*

class PlaywrightDoctolibScraper : BaseScraper() {
    
    override val searchType: SearchType = SearchType.DOCTOLIB
    override val name: String = "Doctolib-Playwright"
    
    private val baseUrl = "https://www.doctolib.de"
    
    override fun getBaseUrl(): String = baseUrl
    
    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        try {
            Playwright.create().use { playwright ->
                val browser = playwright.chromium().launch(
                    BrowserType.LaunchOptions()
                        .setHeadless(true)
                        .setArgs(listOf("--no-sandbox", "--disable-setuid-sandbox"))
                )
                val page = browser.newPage()
                page.navigate(baseUrl)
                val title = page.title()
                browser.close()
                title.contains("Doctolib")
            }
        } catch (e: Exception) {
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
        
        try {
            println("🎭 Playwright başlatılıyor...")
            
            Playwright.create().use { playwright ->
                val browser = playwright.chromium().launch(
                    BrowserType.LaunchOptions()
                        .setHeadless(true)
                        .setSlowMo(100.0)
                        .setArgs(listOf(
                            "--no-sandbox",
                            "--disable-setuid-sandbox",
                            "--disable-dev-shm-usage",
                            "--disable-accelerated-2d-canvas",
                            "--disable-gpu",
                            "--window-size=1920,1080"
                        ))
                )
                
                val context = browser.newContext(
                    Browser.NewContextOptions()
                        .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                        .setViewportSize(1920, 1080)
                        .setLocale("de-DE")
                        .setTimezoneId("Europe/Berlin")
                )
                
                val page = context.newPage()
                
                page.onConsoleMessage { msg ->
                    if (msg.type() == "error") {
                        println("🌐 JS Error: ${msg.text()}")
                    }
                }
                
                println("🌐 Ana sayfa yükleniyor...")
                page.navigate(baseUrl, Page.NavigateOptions().setTimeout(30000.0))
                page.waitForLoadState(LoadState.NETWORKIDLE)
                
                try {
                    val acceptButton = page.locator("[data-test-id='cookie-banner-accept'], button:has-text('Akzeptieren')").first()
                    if (acceptButton.isVisible()) {
                        acceptButton.click()
                        page.waitForTimeout(1000.0)
                        println("✅ Cookie kabul edildi")
                    }
                } catch (e: Exception) {
                }
                
                println("🔍 Arama kutusu aranıyor...")
                val searchInput = page.locator("input[type='search'], input[placeholder*='Suche'], input[name*='search']").first()
                
                if (searchInput.isVisible()) {
                    searchInput.fill("MRT ${location.city}")
                    page.waitForTimeout(1000.0)
                    
                    searchInput.press("Enter")
                    println("🚀 Arama gönderildi...")
                    
                    page.waitForLoadState(LoadState.NETWORKIDLE, Page.WaitForLoadStateOptions().setTimeout(30000.0))
                    
                    val selectors = listOf(
                        ".dl-search-result",
                        "[data-test-id='search-result']",
                        ".search-result-card",
                        "article[data-testid='result']"
                    )
                    
                    var foundSelector = ""
                    for (selector in selectors) {
                        try {
                            page.waitForSelector(selector, Page.WaitForSelectorOptions().setTimeout(10000.0))
                            foundSelector = selector
                            println("✅ Selector bulundu: $selector")
                            break
                        } catch (e: Exception) {
                            println("❌ Selector bulunamadı: $selector")
                        }
                    }
                    
                    if (foundSelector.isNotEmpty()) {
                        val elements = page.locator(foundSelector).all()
                        println("📊 Bulunan sonuç sayısı: ${elements.size}")
                        
                        elements.take(5).forEachIndexed { index, element ->
                            try {
                                val name = element.locator("h3, .name, [data-test-id='doctor-name']").first().textContent() ?: "Unbekannt"
                                val address = try {
                                    element.locator(".address, .location, [data-test-id='address']").first().textContent() ?: ""
                                } catch (e: Exception) { "" }
                                
                                results.add(SearchResult(
                                    id = System.currentTimeMillis() + index,
                                    searchId = 0L,
                                    sourceType = SearchType.DOCTOLIB,
                                    sourceName = name,
                                    sourceUrl = page.url(),
                                    appointmentDate = dateRange.startDate,
                                    appointmentTime = null,
                                    doctorName = name,
                                    clinicName = name,
                                    address = address,
                                    phoneNumber = null,
                                    bookingUrl = page.url(),
                                    isAvailable = true,
                                    foundAt = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()),
                                    isNotified = false,
                                    notifiedAt = null
                                ))
                                
                                println("✅ ${index + 1}. $name")
                                
                            } catch (e: Exception) {
                                println("⚠️ Element parse hatası: ${e.message}")
                            }
                        }
                    } else {
                        println("❌ Hiçbir selector bulunamadı")
                        val html = page.content()
                        java.io.File("/tmp/doctolib_playwright.html").writeText(html)
                        println("💾 Sayfa kaynağı kaydedildi: /tmp/doctolib_playwright.html")
                    }
                } else {
                    println("❌ Arama kutusu bulunamadı")
                }
                
                browser.close()
            }
            
        } catch (e: Exception) {
            println("❌ Playwright hatası: ${e.message}")
            e.printStackTrace()
        }
        
        results
    }
}