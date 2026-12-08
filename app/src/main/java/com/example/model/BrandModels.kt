package com.example.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.text.Normalizer
import java.util.Locale

@JsonClass(generateAdapter = true)
data class BrandDatabase(
    @Json(name = "veritabani_surumu") val veritabaniSurumu: Int = 1,
    @Json(name = "surum_etiketi") val surumEtiketi: String = "v1.0",
    @Json(name = "guncelleme_tarihi") val guncellemeTarihi: String = "",
    @Json(name = "son_guncelleme") val sonGuncelleme: String = "",
    @Json(name = "markalar") val markalar: List<BrandItem> = emptyList(),
    @Json(name = "toplam_marka") val toplamMarka: Int = 0,
    @Json(name = "parca_boyutu") val parcaBoyutu: Int = 0,
    @Json(name = "parcalar") val parcalar: List<String> = emptyList(),
    @Json(name = "parca_no") val parcaNo: Int? = null,
    @Json(name = "toplam_parca") val toplamParca: Int? = null,
    @Json(name = "marka_sayisi") val markaSayisi: Int? = null
) {
    val gorunenSurumNumarasi: String
        get() {
            val cleaned = surumEtiketi.trim().removePrefix("v").removePrefix("V")
            return cleaned.ifEmpty { veritabaniSurumu.toString() }
        }

    val gorunenGuncellemeTarihi: String
        get() = sonGuncelleme.trim()
            .ifEmpty { guncellemeTarihi.trim() }
            .ifEmpty { "25.11.2026" }
}

@JsonClass(generateAdapter = true)
data class BrandItem(
    @Json(name = "id") val id: String,
    @Json(name = "marka_adi") val markaAdi: String,
    @Json(name = "kategori") val kategori: String,
    @Json(name = "durum") val durum: String, // "BOYCOTT" or "LOCAL"
    @Json(name = "cati_sirket") val catiSirket: String,
    @Json(name = "mensei") val mensei: String,
    @Json(name = "barkodlar") val barkodlar: List<String> = emptyList(),
    @Json(name = "aciklama") val aciklama: String,
    @Json(name = "populer") val populer: Boolean = false,
    @Json(name = "alternatif_idler") val alternatifIdler: List<String> = emptyList()
) {
    val isBoycott: Boolean get() = durum.equals(STATUS_BOYCOTT, ignoreCase = true)
    val isLocal: Boolean get() = !isBoycott

    companion object {
        const val STATUS_BOYCOTT = "BOYCOTT"
        const val STATUS_LOCAL = "LOCAL"
    }
}

@JsonClass(generateAdapter = true)
data class UserReport(
    @Json(name = "id") val id: String,
    @Json(name = "bildirim_turu") val bildirimTuru: String,
    @Json(name = "sekme_turu") val sekmeTuru: String = "",
    @Json(name = "marka_adi") val markaAdi: String,
    @Json(name = "barkod") val barkod: String,
    @Json(name = "barkodlar") val barkodlar: List<String> = emptyList(),
    @Json(name = "kategori") val kategori: String,
    @Json(name = "gerekce") val gerekce: String,
    @Json(name = "hata_turu") val hataTuru: String = "",
    @Json(name = "dogru_bilgi") val dogruBilgi: String = "",
    @Json(name = "hedef_marka_id") val hedefMarkaId: String = "",
    @Json(name = "istek_basligi") val istekBasligi: String = "",
    @Json(name = "tarih_etiketi") val tarihEtiketi: String,
    @Json(name = "olusturulma_ms") val olusturulmaMs: Long,
    @Json(name = "durum_etiketi") val durumEtiketi: String = ReportStatus.PENDING,
    @Json(name = "webhook_iletildi") val webhookIletildi: Boolean = false,
    @Json(name = "cihaz_modeli") val cihazModeli: String = "",
    @Json(name = "platform") val platform: String = "",
    @Json(name = "cihaz_kimligi") val cihazKimligi: String = ""
) {
    fun allBarcodes(): List<String> {
        val fromList = barkodlar.map { it.trim() }.filter { it.isNotEmpty() }
        val fromSingle = barkod.split(",", ";", "\n")
            .map { it.trim().filter { ch -> ch.isDigit() } }
            .filter { it.isNotEmpty() }
        return (fromList + fromSingle).distinct()
    }

    val isAppFeedback: Boolean
        get() = sekmeTuru == ReportTabMode.APP_FEEDBACK.label ||
            bildirimTuru.contains("Özellik İsteği", ignoreCase = true) ||
            bildirimTuru.contains("Çökme Şikayeti", ignoreCase = true) ||
            bildirimTuru.contains("Geri Bildirim", ignoreCase = true) ||
            bildirimTuru.contains("Uygulama İstek", ignoreCase = true)

    val isIncorrectInfoReport: Boolean
        get() = sekmeTuru == ReportTabMode.INCORRECT_INFO.label ||
            hataTuru.isNotBlank() ||
            bildirimTuru.startsWith("Hatalı Bildir", ignoreCase = true) ||
            bildirimTuru.contains("Hatalı Bilgi", ignoreCase = true)
}

@JsonClass(generateAdapter = true)
data class UserReportsWrapper(
    @Json(name = "bildirimler") val bildirimler: List<UserReport> = emptyList()
)

object ReportStatus {
    const val PENDING = "İnceleme Bekliyor"
    const val IN_REVIEW = "İnceleniyor"
    const val APPROVED = "Onaylandı"

    fun rank(status: String): Int = when (status.trim()) {
        APPROVED -> 3
        IN_REVIEW -> 2
        else -> 1
    }
}

enum class StatusFilter(val label: String) {
    ALL("Tümü"),
    BOYCOTT("Boykot Listesinde"),
    LOCAL("Yerli & Bağımsız")
}

object BrandCategories {
    const val ALL = "Tümü"
    const val FOOD = "Gıda"
    const val BEVERAGE = "İçecek"
    const val BISCUIT = "Bisküvi"
    const val CHOCOLATE = "Çikolata"
    const val DAIRY = "Süt Ürünleri"
    const val CLEANING = "Temizlik"
    const val COSMETICS = "Kozmetik"
    const val PERSONAL_CARE = "Kişisel Bakım"
    const val BABY = "Bebek Ürünleri"
    const val TECH = "Teknoloji"
    const val APPLIANCES = "Beyaz Eşya"
    const val CLOTHING = "Giyim"
    const val HOME_LIVING = "Ev & Yaşam"
    const val HEALTH = "Sağlık"
    const val STATIONERY = "Kırtasiye"
    const val FUEL_ENERGY = "Akaryakıt & Enerji"
    const val AUTOMOTIVE = "Otomotiv & Lastik"
    const val HARDWARE = "Yapı & Hırdavat"
    const val PET = "Evcil Hayvan"
    const val TOYS_HOBBY = "Oyuncak & Hobi"
    const val SPORTS_OUTDOOR = "Spor & Outdoor"
    const val FURNITURE = "Mobilya"
    const val SHOES_BAGS = "Ayakkabı & Çanta"
    const val WATCHES_ACCESSORIES = "Saat & Aksesuar"
    const val BOOKS_MAGAZINES = "Kitap & Dergi"
    const val MUSICAL_INSTRUMENTS = "Müzik Aletleri"
    const val GARDEN_PLANTS = "Bahçe & Bitki"
    const val PHOTO_CAMERA = "Fotoğraf & Kamera"
    const val OFFICE_PACKAGING = "Ofis & Ambalaj"
    const val SECURITY_ALARM = "Güvenlik & Alarm"
    const val ELECTRICAL_LIGHTING = "Elektrik & Aydınlatma"
    const val KNITTING_SEWING = "Örgü & Dikiş"
    const val MARINE_FISHING = "Denizcilik & Balıkçılık"
    const val CARPET_RUGS = "Halı & Kilim"
    const val AGRICULTURE_IRRIGATION = "Tarım & Sulama"
    const val WORK_SAFETY = "İş Güvenliği"
    const val OTHER = "Diğer"

    fun allFilterCategories(brands: List<BrandItem>): List<String> {
        val seen = LinkedHashSet<String>(40)
        seen.add(ALL)
        for (brand in brands) {
            val cat = brand.kategori.trim()
            if (cat.isNotEmpty() && cat != ALL) {
                seen.add(cat)
            }
        }
        return seen.toList()
    }

    fun allFormCategories(brands: List<BrandItem>): List<String> {
        val seen = LinkedHashSet<String>(40)
        for (brand in brands) {
            val cat = brand.kategori.trim()
            if (cat.isNotEmpty() && cat != ALL) {
                seen.add(cat)
            }
        }
        seen.add(OTHER)
        return seen.toList()
    }
}

enum class ReportTabMode(val label: String) {
    NEW_PRODUCT("Ürün Bildir"),
    INCORRECT_INFO("Hatalı Bildir"),
    APP_FEEDBACK("Uygulama İstek / Şikayet")
}

object ReportTypes {
    val productProposalTypes = listOf(
        "Yeni Yerli/Bağımsız Ürün Öner",
        "Yeni Boykot Ürünü Öner"
    )
    val all = listOf(
        "Yeni Boykot Ürünü Öner",
        "Yeni Yerli/Bağımsız Ürün Öner",
        "Hatalı Bilgi / Liste Düzeltme",
        "Uygulama İstek & Şikayet"
    )
}

object ErrorReportTypes {
    val all = listOf(
        "Yerli/Yabancı Etiketi Hatalı",
        "Barkod Hatalı",
        "Kategori Hatalı",
        "Şirket/Bilgi Güncel Değil"
    )
}

object AppFeedbackTypes {
    val all = listOf(
        "Özellik İsteği",
        "Hata / Çökme Şikayeti",
        "Diğer Geri Bildirim"
    )
}

object TurkishSearchNormalizer {
    private val charMap = mapOf(
        'ı' to 'i', 'İ' to 'i', 'I' to 'i',
        'ü' to 'u', 'Ü' to 'u',
        'ö' to 'o', 'Ö' to 'o',
        'ş' to 's', 'Ş' to 's',
        'ç' to 'c', 'Ç' to 'c',
        'ğ' to 'g', 'Ğ' to 'g',
        'é' to 'e', 'É' to 'e', 'è' to 'e', 'ê' to 'e', 'ë' to 'e',
        'á' to 'a', 'à' to 'a', 'â' to 'a', 'ä' to 'a',
        'û' to 'u', 'ú' to 'u', 'ù' to 'u',
        'î' to 'i', 'í' to 'i', 'ì' to 'i',
        'ó' to 'o', 'ò' to 'o', 'ô' to 'o'
    )

    private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val whitespaceRegex = Regex("\\s+")
    private val validBarcodeRegex = Regex("^(\\d{8}|\\d{13})$")

    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        val mapped = buildString(input.length) {
            for (ch in input) {
                append(charMap[ch] ?: ch)
            }
        }
        val decomposed = Normalizer.normalize(mapped, Normalizer.Form.NFD)
        val noCombining = decomposed.replace(combiningMarksRegex, "")
        return noCombining
            .lowercase(Locale.ENGLISH)
            .replace("&", " ")
            .replace(whitespaceRegex, " ")
            .trim()
    }

    fun isValidBarcode(input: String): Boolean {
        val trimmed = input.trim()
        return trimmed.matches(validBarcodeRegex)
    }

    fun looksLikeBarcodeQuery(input: String): Boolean {
        val trimmed = input.trim()
        return trimmed.length >= 4 && trimmed.all { it.isDigit() }
    }
}

data class BarcodeConflict(
    val barcode: String,
    val existingBrand: BrandItem
)

object BarcodeMatcher {

    fun parseStrictTokens(rawInput: String): List<String> {
        return rawInput
            .split(",", ";", "\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    fun parseEntries(rawInput: String): List<String> {
        return rawInput
            .split(",", ";", "\n")
            .map { it.trim().filter { ch -> ch.isDigit() } }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun areValidDeveloperEntries(rawInput: String): Boolean {
        if (rawInput.isBlank()) return true
        val tokens = rawInput.split(",", ";", "\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return false
        return tokens.all { token ->
            token.all { it.isDigit() } && (token.length in 6..9 || token.length == 12 || token.length == 13)
        }
    }

    fun findBarcodeConflicts(barcodes: List<String>, brands: List<BrandItem>): List<BarcodeConflict> {
        if (barcodes.isEmpty() || brands.isEmpty()) return emptyList()
        val conflicts = ArrayList<BarcodeConflict>()
        for (rawCode in barcodes.distinct()) {
            val clean = rawCode.trim()
            if (clean.isEmpty()) continue
            val exactBrand = brands.firstOrNull { brand ->
                brand.barkodlar.any { it.trim() == clean }
            }
            if (exactBrand != null) {
                conflicts.add(BarcodeConflict(barcode = clean, existingBrand = exactBrand))
            }
        }
        return conflicts
    }

    fun findMatch(rawBarcode: String, brands: List<BrandItem>): BrandItem? {
        val clean = rawBarcode.trim().filter { it.isDigit() }
        if (clean.isEmpty()) return null

        // 1. Önce tam barkod eşleşmesine bak
        brands.firstOrNull { brand ->
            brand.barkodlar.any { it.trim() == clean }
        }?.let { return it }

        // 2. Tam eşleşme yoksa 9, 8, 7 veya 6 haneli kayıtlı şirket ön ekleriyle (prefix) eşleştir
        for (prefixLen in listOf(9, 8, 7, 6)) {
            if (clean.length >= prefixLen) {
                val prefix = clean.substring(0, prefixLen)
                brands.firstOrNull { brand ->
                    brand.barkodlar.any { registered ->
                        val cleanRegistered = registered.trim()
                        cleanRegistered.length == prefixLen && cleanRegistered == prefix
                    }
                }?.let { return it }
            }
        }

        return null
    }
}
