package com.example

import com.example.model.BrandDatabase
import com.example.model.TurkishSearchNormalizer
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class YerliBakLogicTest {

    @Test
    fun turkishSearchNormalizer_handlesTurkishCharactersAndAccents() {
        assertTrue(
            TurkishSearchNormalizer.normalize("Ülker").contains(
                TurkishSearchNormalizer.normalize("ulker")
            )
        )
        assertTrue(
            TurkishSearchNormalizer.normalize("Nestlé").contains(
                TurkishSearchNormalizer.normalize("nestle")
            )
        )
        assertTrue(
            TurkishSearchNormalizer.normalize("Sütaş").contains(
                TurkishSearchNormalizer.normalize("sutas")
            )
        )
        assertTrue(
            TurkishSearchNormalizer.normalize("Niğde Gazozu").contains(
                TurkishSearchNormalizer.normalize("nigde")
            )
        )
        assertTrue(
            TurkishSearchNormalizer.normalize("Çaykur").contains(
                TurkishSearchNormalizer.normalize("caykur")
            )
        )
        assertEquals("eyup sabri tuncer", TurkishSearchNormalizer.normalize("Eyüp Sabri Tuncer"))
    }

    @Test
    fun barcodeValidator_acceptsOnlyEightOrThirteenDigits() {
        assertTrue(TurkishSearchNormalizer.isValidBarcode("8690504010012"))
        assertTrue(TurkishSearchNormalizer.isValidBarcode("12345678"))
        assertFalse(TurkishSearchNormalizer.isValidBarcode("1234567"))
        assertFalse(TurkishSearchNormalizer.isValidBarcode("123456789012"))
        assertFalse(TurkishSearchNormalizer.isValidBarcode("869050401001A"))
        assertFalse(TurkishSearchNormalizer.isValidBarcode(""))
    }

    @Test
    fun embeddedDatabase_parsesAndContainsExact1000ValidBrands() {
        val assetDir = if (File("src/main/assets").exists()) File("src/main/assets") else File("app/src/main/assets")
        val rootDir = if (File("markalar.json").exists()) File(".") else File("..")

        val assetIndexFile = File(assetDir, "markalar.json")
        val rootIndexFile = File(rootDir, "markalar.json")
        assertTrue("markalar.json index should exist in assets", assetIndexFile.exists())
        assertTrue("markalar.json index should exist in project root", rootIndexFile.exists())

        val indexJson = assetIndexFile.readText(Charsets.UTF_8)
        assertEquals("Root and asset markalar.json index must match", rootIndexFile.readText(Charsets.UTF_8), indexJson)

        val moshi = Moshi.Builder().build()
        val adapter = moshi.adapter(BrandDatabase::class.java)
        val indexDb = adapter.fromJson(indexJson)

        assertNotNull(indexDb)
        assertEquals(84, indexDb!!.veritabaniSurumu)
        assertEquals("v10.0", indexDb.surumEtiketi)
        assertEquals("7.12.2026", indexDb.sonGuncelleme)
        assertEquals("7.12.2026", indexDb.guncellemeTarihi)
        assertEquals("7.12.2026", indexDb.gorunenGuncellemeTarihi)
        assertEquals(75389, indexDb.toplamMarka)
        assertEquals(15000, indexDb.parcaBoyutu)
        assertTrue("Root index markalar array should be lightweight/empty", indexDb.markalar.isEmpty())
        assertEquals(listOf("markalar_1.json", "markalar_2.json", "markalar_3.json", "markalar_4.json", "markalar_5.json", "markalar_6.json"), indexDb.parcalar)

        val mergedBrands = ArrayList<com.example.model.BrandItem>(indexDb.toplamMarka)
        for (shardName in indexDb.parcalar) {
            val assetShard = File(assetDir, shardName)
            val rootShard = File(rootDir, shardName)
            assertTrue("$shardName should exist in assets", assetShard.exists())
            assertTrue("$shardName should exist in project root", rootShard.exists())
            val shardJson = assetShard.readText(Charsets.UTF_8)
            assertEquals("Root and asset $shardName must match", rootShard.readText(Charsets.UTF_8), shardJson)
            val shardDb = adapter.fromJson(shardJson)
            assertNotNull("$shardName should parse cleanly", shardDb)
            assertTrue("$shardName must not be empty", shardDb!!.markalar.isNotEmpty())
            mergedBrands.addAll(shardDb.markalar)
        }

        val db = indexDb.copy(markalar = mergedBrands)
        assertEquals("Database must contain exact 75389 brands", 75389, db.markalar.size)
        assertTrue(db.markalar.any { it.isBoycott })
        assertTrue(db.markalar.any { it.isLocal })

        val categories = com.example.model.BrandCategories.allFilterCategories(db.markalar)
        val expectedCategories = listOf(
            "İçecek", "Bisküvi", "Çikolata", "Gıda", "Süt Ürünleri",
            "Temizlik", "Kozmetik", "Kişisel Bakım", "Bebek Ürünleri",
            "Teknoloji", "Beyaz Eşya", "Giyim", "Ev & Yaşam", "Sağlık",
            "Yapı & Hırdavat", "Kırtasiye", "Akaryakıt & Enerji", "Otomotiv & Lastik",
            "Evcil Hayvan", "Oyuncak & Hobi", "Spor & Outdoor",
            "Mobilya", "Ayakkabı & Çanta", "Saat & Aksesuar",
            "Kitap & Dergi", "Müzik Aletleri", "Bahçe & Bitki",
            "Fotoğraf & Kamera", "Ofis & Ambalaj",
            "Güvenlik & Alarm", "Elektrik & Aydınlatma",
            "Örgü & Dikiş", "Denizcilik & Balıkçılık", "Halı & Kilim",
            "Tarım & Sulama", "İş Güvenliği"
        )
        expectedCategories.forEach { cat ->
            assertTrue("Category '$cat' should be present", categories.contains(cat))
        }
        assertFalse(categories.contains("Otomotiv"))
        assertFalse(categories.contains("Lastik"))
        assertFalse(categories.contains("Araba"))
        assertFalse(categories.contains("Otomotiv ve Lastik"))
        assertEquals(37, categories.size) // Tümü + 36 categories

        val adel = db.markalar.find { it.id == "adel" }
        val bic = db.markalar.find { it.id == "bic" }
        val sharpie = db.markalar.find { it.id == "sharpie" }
        val doritos = db.markalar.find { it.id == "doritos" }
        val togg = db.markalar.find { it.id == "togg" }
        val opet = db.markalar.find { it.id == "opet" }
        val shell = db.markalar.find { it.id == "shell" }
        assertNotNull(adel)
        assertNotNull(bic)
        assertNotNull(sharpie)
        assertNotNull(doritos)
        assertNotNull(togg)
        assertNotNull(opet)
        assertNotNull(shell)
        assertEquals("Kırtasiye", adel!!.kategori)
        assertEquals("Kırtasiye", bic!!.kategori)
        assertEquals(adel, com.example.model.BarcodeMatcher.findMatch("8681124115357", db.markalar))
        assertEquals(adel, com.example.model.BarcodeMatcher.findMatch("8690624999999", db.markalar))
        assertEquals(doritos, com.example.model.BarcodeMatcher.findMatch("8690624012345", db.markalar))
        assertEquals(bic, com.example.model.BarcodeMatcher.findMatch("3086120999999", db.markalar))
        assertEquals(sharpie, com.example.model.BarcodeMatcher.findMatch("071641123456", db.markalar))

        val brandIds = db.markalar.map { it.id }
        assertEquals("All brand IDs must be unique", brandIds.size, brandIds.toSet().size)
        val brandNames = db.markalar.map { it.markaAdi.lowercase() }
        assertEquals("All brand names must be unique", brandNames.size, brandNames.toSet().size)
        val localIdSet = db.markalar.filter { it.isLocal }.map { it.id }.toSet()

        db.markalar.forEach { brand ->
            assertTrue("Invalid id format: ${brand.id}", brand.id.matches(Regex("^[a-z0-9_]+$")))
            assertTrue("Status must be LOCAL or BOYCOTT", brand.durum == "LOCAL" || brand.durum == "BOYCOTT")
            assertTrue("cati_sirket blank for ${brand.id}", brand.catiSirket.isNotBlank())
            assertTrue("mensei blank for ${brand.id}", brand.mensei.isNotBlank())
            assertTrue("aciklama blank for ${brand.id}", brand.aciklama.isNotBlank())
            assertTrue("barkodlar must not be empty for ${brand.id}", brand.barkodlar.isNotEmpty())
            brand.barkodlar.forEach { code ->
                assertTrue("Barcode '$code' on ${brand.id} must be EAN-8 or EAN-13", TurkishSearchNormalizer.isValidBarcode(code))
            }
            if (brand.isLocal) {
                assertTrue("LOCAL brand ${brand.id} must have empty alternatif_idler", brand.alternatifIdler.isEmpty())
            } else {
                assertTrue("BOYCOTT brand ${brand.id} must have alternatives", brand.alternatifIdler.isNotEmpty())
                brand.alternatifIdler.forEach { altId ->
                    assertTrue("Alternative $altId for ${brand.id} must be a valid LOCAL brand", altId in localIdSet)
                }
            }
        }
    }

    @Test
    fun brandDatabase_sonGuncellemePrecedenceWorks() {
        val withSon = BrandDatabase(sonGuncelleme = "01.12.2026", guncellemeTarihi = "25.11.2026")
        assertEquals("01.12.2026", withSon.gorunenGuncellemeTarihi)

        val legacyOnly = BrandDatabase(sonGuncelleme = "", guncellemeTarihi = "20.11.2026")
        assertEquals("20.11.2026", legacyOnly.gorunenGuncellemeTarihi)

        val emptyBoth = BrandDatabase(sonGuncelleme = "", guncellemeTarihi = "")
        assertEquals("25.11.2026", emptyBoth.gorunenGuncellemeTarihi)
    }

    @Test
    fun dynamicCategories_derivePurelyFromDatabaseBrands() {
        val sample = listOf(
            com.example.model.BrandItem(
                id = "test_tech",
                markaAdi = "TestTech",
                kategori = "Teknoloji",
                durum = "LOCAL",
                catiSirket = "Test A.Ş.",
                mensei = "Türkiye",
                aciklama = "Test"
            ),
            com.example.model.BrandItem(
                id = "test_stat",
                markaAdi = "Adel",
                kategori = "Kırtasiye",
                durum = "LOCAL",
                catiSirket = "Adel Kalemcilik",
                mensei = "Türkiye",
                aciklama = "Test"
            )
        )
        val filters = com.example.model.BrandCategories.allFilterCategories(sample)
        assertEquals(listOf("Tümü", "Teknoloji", "Kırtasiye"), filters)
    }

    @Test
    fun barcodeMatcher_prioritizesExactMatchThenLongestPrefix() {
        val brands = listOf(
            com.example.model.BrandItem(
                id = "hayat_kimya",
                markaAdi = "Hayat Kimya",
                kategori = "Temizlik",
                durum = "LOCAL",
                catiSirket = "Hayat Holding",
                mensei = "Türkiye",
                barkodlar = listOf("8690536", "8690536010011"),
                aciklama = "Test"
            ),
            com.example.model.BrandItem(
                id = "bingo",
                markaAdi = "Bingo",
                kategori = "Temizlik",
                durum = "LOCAL",
                catiSirket = "Hayat Kimya",
                mensei = "Türkiye",
                barkodlar = listOf("86905368", "8690536810017"),
                aciklama = "Test"
            ),
            com.example.model.BrandItem(
                id = "pepsi",
                markaAdi = "Pepsi",
                kategori = "İçecek",
                durum = "BOYCOTT",
                catiSirket = "PepsiCo",
                mensei = "ABD",
                barkodlar = listOf("8690624", "8690624001013"),
                aciklama = "Test"
            )
        )

        // Exact match wins
        assertEquals(
            "bingo",
            com.example.model.BarcodeMatcher.findMatch("8690536810017", brands)?.id
        )
        // 8-digit prefix beats 7-digit prefix on another Bingo product
        assertEquals(
            "bingo",
            com.example.model.BarcodeMatcher.findMatch("8690536899999", brands)?.id
        )
        // 7-digit prefix matches Pepsi on any new PepsiCo barcode
        assertEquals(
            "pepsi",
            com.example.model.BarcodeMatcher.findMatch("8690624998877", brands)?.id
        )
    }

    @Test
    fun barcodeMatcher_parsesAndValidatesCommaSeparatedEntries() {
        val raw = "071641, 8690624, 8690624000015, 86906240"
        assertTrue(com.example.model.BarcodeMatcher.areValidDeveloperEntries(raw))
        assertEquals(
            listOf("071641", "8690624", "8690624000015", "86906240"),
            com.example.model.BarcodeMatcher.parseEntries(raw)
        )
        assertFalse(com.example.model.BarcodeMatcher.areValidDeveloperEntries("12345"))
    }

    @Test
    fun repositorySanitizeBrands_deduplicatesAndDisambiguatesDuplicateIds() {
        val duplicated = listOf(
            com.example.model.BrandItem(
                id = "altus",
                markaAdi = "Altus",
                kategori = "Diğer",
                durum = "LOCAL",
                catiSirket = "Arçelik A.Ş.",
                mensei = "Türkiye",
                barkodlar = listOf("8690842"),
                aciklama = "Altus yerli beyaz eşya markasıdır."
            ),
            com.example.model.BrandItem(
                id = "altus",
                markaAdi = "Altus",
                kategori = "Diğer",
                durum = "LOCAL",
                catiSirket = "Arçelik A.Ş.",
                mensei = "Türkiye",
                barkodlar = listOf("8690842010015"),
                aciklama = "Altus yerli beyaz eşya markasıdır."
            ),
            com.example.model.BrandItem(
                id = "altus",
                markaAdi = "Altus Farklı",
                kategori = "Diğer",
                durum = "LOCAL",
                catiSirket = "Diğer A.Ş.",
                mensei = "Türkiye",
                barkodlar = emptyList(),
                aciklama = "Farklı marka"
            )
        )

        val sanitized = com.example.data.YerliBakRepository.sanitizeBrands(duplicated)
        assertEquals(2, sanitized.size)
        assertEquals(listOf("altus", "altus_2"), sanitized.map { it.id })
        assertEquals(listOf("8690842", "8690842010015"), sanitized[0].barkodlar)
    }

    @Test
    fun repositoryDefaultRemoteUrl_matchesRequiredGithubRawEndpoint() {
        assertEquals(
            "https://raw.githubusercontent.com/cancia44/yerlibak-app/main/markalar.json",
            com.example.data.YerliBakRepository.DEFAULT_REMOTE_JSON_URL
        )
        assertEquals(
            "https://api.github.com/repos/cancia44/yerlibak-app/contents/",
            com.example.data.GitHubPublisher.DEFAULT_GITHUB_CONTENTS_API_URL
        )
    }

    @Test
    fun gitHubPublisher_incrementsMinorVersionCorrectly() {
        assertEquals("v10.1", com.example.data.GitHubPublisher.incrementMinorVersion("v10.0"))
        assertEquals("v10.2", com.example.data.GitHubPublisher.incrementMinorVersion("v10.1"))
        assertEquals("v10.10", com.example.data.GitHubPublisher.incrementMinorVersion("v10.9"))
        assertEquals("10.1", com.example.data.GitHubPublisher.incrementMinorVersion("10.0"))
        assertEquals("v10.1", com.example.data.GitHubPublisher.incrementMinorVersion("v10"))
    }

    @Test
    fun reportStatus_threeStagesAndRankOrder() {
        assertEquals("İnceleme Bekliyor", com.example.model.ReportStatus.PENDING)
        assertEquals("İnceleniyor", com.example.model.ReportStatus.IN_REVIEW)
        assertEquals("Onaylandı", com.example.model.ReportStatus.APPROVED)

        assertTrue(
            com.example.model.ReportStatus.rank(com.example.model.ReportStatus.PENDING) <
                com.example.model.ReportStatus.rank(com.example.model.ReportStatus.IN_REVIEW)
        )
        assertTrue(
            com.example.model.ReportStatus.rank(com.example.model.ReportStatus.IN_REVIEW) <
                com.example.model.ReportStatus.rank(com.example.model.ReportStatus.APPROVED)
        )
    }

    @Test
    fun gitHubPublisher_mergeReports_preservesHighestStatusAndDeviceMetadata() {
        val localPending = com.example.model.UserReport(
            id = "rep_1",
            bildirimTuru = "Yeni Ürün",
            markaAdi = "Torku",
            kategori = "Gıda",
            barkod = "8690123456789",
            gerekce = "Yerli üretim eklensin lütfen.",
            tarihEtiketi = "08.12.2026",
            olusturulmaMs = 1000L,
            durumEtiketi = com.example.model.ReportStatus.PENDING,
            cihazModeli = "Pixel 9",
            platform = "Android 15 (SDK 35)",
            cihazKimligi = "YB-ABC1234567"
        )
        val remoteInReview = com.example.model.UserReport(
            id = "rep_1",
            bildirimTuru = "Yeni Ürün",
            markaAdi = "Torku",
            kategori = "Gıda",
            barkod = "8690123456789",
            gerekce = "Yerli üretim eklensin lütfen.",
            tarihEtiketi = "08.12.2026",
            olusturulmaMs = 1000L,
            durumEtiketi = com.example.model.ReportStatus.IN_REVIEW
        )
        val otherApproved = com.example.model.UserReport(
            id = "rep_2",
            bildirimTuru = "Boykot Ekle",
            markaAdi = "Ornek",
            kategori = "İçecek",
            barkod = "",
            gerekce = "Merkez kaynak doğrulandı.",
            tarihEtiketi = "08.12.2026",
            olusturulmaMs = 2000L,
            durumEtiketi = com.example.model.ReportStatus.APPROVED
        )

        val merged = com.example.data.GitHubPublisher.mergeReports(listOf(localPending), listOf(remoteInReview, otherApproved))
        assertEquals(2, merged.size)
        assertEquals("rep_2", merged[0].id)
        val rep1 = merged.first { it.id == "rep_1" }
        assertEquals(com.example.model.ReportStatus.IN_REVIEW, rep1.durumEtiketi)
        assertEquals("Pixel 9", rep1.cihazModeli)
        assertEquals("Android 15 (SDK 35)", rep1.platform)
        assertEquals("YB-ABC1234567", rep1.cihazKimligi)
    }

    @Test
    fun adminReportEmail_matchesRequestedRecipient() {
        assertEquals("cancia48@gmail.com", com.example.ui.screens.ADMIN_REPORT_EMAIL)
        assertEquals("pending_reports.json", com.example.data.GitHubPublisher.REPORTS_FILENAME)
    }

    @Test
    fun barcodeConflicts_and_userReportAllBarcodes_workAccurately() {
        val report = com.example.model.UserReport(
            id = "r_multi",
            bildirimTuru = "Yeni Ürün",
            markaAdi = "Çoklu Marka",
            barkod = "8697414055027, 8697414055034",
            barkodlar = listOf("8697414055027", "8697414055034", "8697414055027"),
            kategori = "Gıda",
            gerekce = "Birden fazla barkod test kaydı.",
            tarihEtiketi = "08.12.2026",
            olusturulmaMs = 3000L
        )
        assertEquals(listOf("8697414055027", "8697414055034"), report.allBarcodes())

        val existingBrand = com.example.model.BrandItem(
            id = "mevcut_gida",
            markaAdi = "Mevcut Gıda",
            kategori = "Gıda",
            durum = "LOCAL",
            catiSirket = "Mevcut A.Ş.",
            mensei = "Türkiye",
            barkodlar = listOf("8697414055034"),
            aciklama = "Mevcut"
        )
        val conflicts = com.example.model.BarcodeMatcher.findBarcodeConflicts(
            barcodes = report.allBarcodes(),
            brands = listOf(existingBrand)
        )
        assertEquals(1, conflicts.size)
        assertEquals("8697414055034", conflicts.first().barcode)
        assertEquals("Mevcut Gıda", conflicts.first().existingBrand.markaAdi)
    }

    @Test
    fun userReport_classifiesIncorrectInfoAndAppFeedbackAccurately() {
        val productProposal = com.example.model.UserReport(
            id = "p1",
            bildirimTuru = "Yeni Yerli Ürün Öner",
            sekmeTuru = com.example.model.ReportTabMode.NEW_PRODUCT.label,
            markaAdi = "Örnek Yerli",
            barkod = "8690504010012",
            kategori = "Gıda",
            gerekce = "Yerli üretim açıklaması yeterince uzundur.",
            tarihEtiketi = "08.12.2026",
            olusturulmaMs = 1000L
        )
        assertFalse(productProposal.isAppFeedback)
        assertFalse(productProposal.isIncorrectInfoReport)

        val incorrectInfo = com.example.model.UserReport(
            id = "i1",
            bildirimTuru = "Hatalı Bildir: Kategori Hatalı",
            sekmeTuru = com.example.model.ReportTabMode.INCORRECT_INFO.label,
            markaAdi = "Torku",
            barkod = "",
            kategori = "Gıda",
            hataTuru = "Kategori Hatalı",
            dogruBilgi = "Süt Ürünleri olmalı",
            hedefMarkaId = "torku",
            gerekce = "Süt ürünleri rafında yer alıyor.",
            tarihEtiketi = "08.12.2026",
            olusturulmaMs = 2000L
        )
        assertFalse(incorrectInfo.isAppFeedback)
        assertTrue(incorrectInfo.isIncorrectInfoReport)

        val appFeedback = com.example.model.UserReport(
            id = "f1",
            bildirimTuru = "Özellik İsteği",
            sekmeTuru = com.example.model.ReportTabMode.APP_FEEDBACK.label,
            markaAdi = "Karanlık Mod İsteği",
            barkod = "",
            istekBasligi = "Karanlık Mod İsteği",
            kategori = "Uygulama Geri Bildirimi",
            gerekce = "Geliştirilmiş kontrast ayarı eklensin.",
            tarihEtiketi = "08.12.2026",
            olusturulmaMs = 3000L
        )
        assertTrue(appFeedback.isAppFeedback)
        assertFalse(appFeedback.isIncorrectInfoReport)
        assertEquals(4, com.example.model.ErrorReportTypes.all.size)
        assertEquals(3, com.example.model.AppFeedbackTypes.all.size)
    }

    @Test
    fun mailBody_formatsIncorrectInfoAndAppFeedbackReportsWithDeviceInfo() {
        val incorrectReport = com.example.model.UserReport(
            id = "mail_err_1",
            bildirimTuru = "Hatalı Bildir: Kategori Hatalı",
            sekmeTuru = com.example.model.ReportTabMode.INCORRECT_INFO.label,
            markaAdi = "Adel",
            barkod = "8681124115357",
            barkodlar = listOf("8681124115357"),
            kategori = "Kırtasiye",
            hataTuru = "Kategori Hatalı",
            dogruBilgi = "Kırtasiye ve Okul Gereçleri",
            hedefMarkaId = "adel",
            gerekce = "Doğru Bilgi: Kırtasiye ve Okul Gereçleri\nGerekçe: Raf düzeni farklı.",
            tarihEtiketi = "08.12.2026",
            olusturulmaMs = 4000L,
            cihazModeli = "Pixel Test",
            platform = "Android 15",
            cihazKimligi = "YB-TEST0001"
        )
        val incorrectMail = com.example.ui.screens.buildReportMailBody(incorrectReport)
        assertTrue(incorrectMail.contains("Form Sekmesi: Hatalı Bildir"))
        assertTrue(incorrectMail.contains("Hata Türü: Kategori Hatalı"))
        assertTrue(incorrectMail.contains("Doğru Olması Gereken Bilgi: Kırtasiye ve Okul Gereçleri"))
        assertTrue(incorrectMail.contains("8681124115357"))
        assertTrue(incorrectMail.contains("YB-TEST0001"))

        val feedbackReport = com.example.model.UserReport(
            id = "mail_fb_1",
            bildirimTuru = "Özellik İsteği",
            sekmeTuru = com.example.model.ReportTabMode.APP_FEEDBACK.label,
            markaAdi = "Karanlık Tema",
            barkod = "",
            istekBasligi = "Karanlık Tema",
            kategori = "Uygulama Geri Bildirimi",
            gerekce = "Otomatik sistem teması desteği eklensin.",
            tarihEtiketi = "08.12.2026",
            olusturulmaMs = 5000L,
            cihazModeli = "Pixel Test",
            platform = "Android 15",
            cihazKimligi = "YB-TEST0002"
        )
        val feedbackMail = com.example.ui.screens.buildReportMailBody(feedbackReport)
        assertTrue(feedbackMail.contains("Form Sekmesi: Uygulama İstek / Şikayet"))
        assertTrue(feedbackMail.contains("Bildirim Türü: Özellik İsteği"))
        assertTrue(feedbackMail.contains("Başlık: Karanlık Tema"))
        assertTrue(feedbackMail.contains("YB-TEST0002"))
    }
}



