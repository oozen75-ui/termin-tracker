package com.termintracker

import com.microsoft.playwright.*
import org.junit.Test
import java.io.File

class AnalyzeDoctolibSelectors {
    @Test
    fun analyzePage() {
        println("🔍 Doctolib Sayfa Analizi Başlıyor...")
        println("================================")
        
        Playwright.create().use { playwright ->
            val browser = playwright.chromium().launch(
                BrowserType.LaunchOptions()
                    .setHeadless(true)
                    .setSlowMo(500.0)
            )
            
            val context = browser.newContext()
            val page = context.newPage()
            
            // Ana sayfaya git
            println("🌐 Ana sayfa yükleniyor...")
            page.navigate("https://www.doctolib.de")
            page.waitForLoadState(com.microsoft.playwright.Page.LoadState.NETWORKIDLE)
            
            // Ekran görüntüsü al
            println("📸 Ekran görüntüsü alınıyor...")
            page.screenshot(Page.ScreenshotOptions().setPath(java.nio.file.Paths.get("/tmp/doctolib_main.png")))
            
            // Tüm input elementlerini listele
            println("\n📝 Input Elementleri:")
            val inputs = page.locator("input").all()
            inputs.take(10).forEachIndexed { index, input ->
                try {
                    val type = input.getAttribute("type") ?: "text"
                    val placeholder = input.getAttribute("placeholder") ?: ""
                    val name = input.getAttribute("name") ?: ""
                    val className = input.getAttribute("class") ?: ""
                    println("  ${index + 1}. type=$type, placeholder=$placeholder, name=$name, class=$className")
                } catch (e: Exception) {}
            }
            
            // Arama butonlarını bul
            println("\n🔘 Button Elementleri:")
            val buttons = page.locator("button").all()
            buttons.take(10).forEachIndexed { index, btn ->
                try {
                    val text = btn.textContent() ?: ""
                    val className = btn.getAttribute("class") ?: ""
                    if (text.contains("Suche") || text.contains("Search") || className.contains("search")) {
                        println("  ${index + 1}. text=$text, class=$className")
                    }
                } catch (e: Exception) {}
            }
            
            // Sayfa kaynağını kaydet
            val html = page.content()
            File("/tmp/doctolib_analyze.html").writeText(html)
            println("\n💾 HTML kaydedildi: /tmp/doctolib_analyze.html")
            println("📸 Görüntü kaydedildi: /tmp/doctolib_main.png")
            
            browser.close()
        }
        
        println("\n✅ Analiz tamamlandı!")
    }
}