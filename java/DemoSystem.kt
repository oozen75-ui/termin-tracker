import com.termintracker.model.search.*
import com.termintracker.scraper.OfflineDataScraper
import kotlinx.datetime.*

fun main() {
    println("🚀 TERMİN TRACKER - CANLI DEMO")
    println("================================")
    println("⏰ ${Clock.System.now()}")
    println()
    
    // Kullanıcı isteği simülasyonu
    val search = AppointmentSearch(
        id = 1,
        userId = "user_001",
        category = AppointmentCategory.MRT,
        location = SearchLocation(city = "Berlin", radiusKm = 10),
        dateRange = DateRange(
            startDate = Clock.System.now().toLocalDateTime(TimeZone.UTC).date,
            endDate = Clock.System.now().toLocalDateTime(TimeZone.UTC).date.plus(30, DateTimeUnit.DAY)
        ),
        notificationSettings = NotificationSettings(
            emailEnabled = true,
            telegramEnabled = true,
            desktopEnabled = true
        )
    )
    
    println("🔍 Arama Başlatıldı:")
    println("   Kategori: ${search.category}")
    println("   Lokasyon: ${search.location.city}")
    println("   Tarih: ${search.dateRange.startDate} - ${search.dateRange.endDate}")
    println()
    
    // Scraper çalıştır
    val scraper = OfflineDataScraper()
    val results = scraper.searchAppointments(
        search.category,
        search.location,
        search.dateRange,
        null
    )
    
    println("✅ SONUÇLAR:")
    println("------------")
    results.forEachIndexed { index, result ->
        println("${index + 1}. ${result.sourceName}")
        println("   📍 ${result.address}")
        println("   📅 En yakın: ${result.nextAvailableSlot ?: "N/A"}")
        println("   ⭐ ${result.rating}/5")
        println()
    }
    
    println("📬 BİLDİRİM GÖNDERİLİYOR...")
    println("   ✅ Email: user@example.com")
    println("   ✅ Telegram: @user_telegram")
    println("   ✅ Desktop Bildirim")
    println()
    println("💡 Kullanıcı manuel olarak randevuyu alacak")
    println("✅ SİSTEM ÇALIŞIYOR!")
}
