package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.RemoteUpdateResult
import com.example.data.YerliBakRepository
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import okio.ByteString.Companion.encodeUtf8
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("YerliBak", appName)
  }

  @Test
  fun `repository uses permanent default remote json url on first launch and when blank`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)
    val expectedDefault = "https://raw.githubusercontent.com/cancia44/yerlibak-app/main/markalar.json"

    assertEquals(expectedDefault, repo.getRemoteJsonUrl())

    repo.setRemoteJsonUrl("https://example.com/custom.json")
    assertEquals("https://example.com/custom.json", repo.getRemoteJsonUrl())

    repo.setRemoteJsonUrl("   ")
    assertEquals(expectedDefault, repo.getRemoteJsonUrl())
  }

  @Test
  fun `resetLocalCacheAndFetchRemote clears custom url and forces remote load`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)
    repo.setRemoteJsonUrl("https://example.com/old-custom.json")

    val remotePayload = """
      {
        "veritabani_surumu": 1,
        "surum_etiketi": "v1.1",
        "son_guncelleme": "27.11.2026",
        "markalar": [
          {
            "id": "altus",
            "marka_adi": "Altus",
            "kategori": "Diğer",
            "durum": "LOCAL",
            "cati_sirket": "Arçelik A.Ş.",
            "mensei": "Türkiye",
            "barkodlar": ["8690842"],
            "aciklama": "Altus yerli beyaz eşya markasıdır."
          }
        ]
      }
    """.trimIndent()

    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/markalar.json") { exchange ->
      val bytes = remotePayload.toByteArray(Charsets.UTF_8)
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(200, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    }
    server.start()
    try {
      val localUrl = "http://127.0.0.1:${server.address.port}/markalar.json"
      val (result, db) = repo.resetLocalCacheAndFetchRemote(remoteUrl = localUrl)
      assertTrue(result is RemoteUpdateResult.Updated)
      assertEquals(YerliBakRepository.DEFAULT_REMOTE_JSON_URL, repo.getRemoteJsonUrl())
      assertEquals(1, db.markalar.size)
      assertEquals("altus", db.markalar.first().id)
      assertEquals("27.11.2026", db.gorunenGuncellemeTarihi)
    } finally {
      server.stop(0)
    }
  }

  @Test
  fun `loadInitialDatabase merges all embedded sharded files`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)
    val db = repo.loadInitialDatabase()

    assertEquals(84, db.veritabaniSurumu)
    assertEquals("v10.0", db.surumEtiketi)
    assertEquals("7.12.2026", db.gorunenGuncellemeTarihi)
    assertEquals(75389, db.markalar.size)
    assertTrue(db.parcalar.isEmpty())
  }

  @Test
  fun `checkRemoteUpdate reads lightweight index and merges remote shard files`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)

    val indexPayload = """
      {
        "veritabani_surumu": 85,
        "surum_etiketi": "v10.1",
        "son_guncelleme": "8.12.2026",
        "toplam_marka": 2,
        "parca_boyutu": 1,
        "parcalar": ["markalar_1.json", "markalar_2.json"],
        "markalar": []
      }
    """.trimIndent()

    val shard1Payload = """
      {
        "veritabani_surumu": 85,
        "surum_etiketi": "v10.1",
        "markalar": [
          {
            "id": "shard_brand_1",
            "marka_adi": "Shard Bir",
            "kategori": "Gıda",
            "durum": "LOCAL",
            "cati_sirket": "Shard A.Ş.",
            "mensei": "Türkiye",
            "barkodlar": ["8691234567890"],
            "aciklama": "İlk parça markası."
          }
        ]
      }
    """.trimIndent()

    val shard2Payload = """
      {
        "veritabani_surumu": 85,
        "surum_etiketi": "v10.1",
        "markalar": [
          {
            "id": "shard_brand_2",
            "marka_adi": "Shard İki",
            "kategori": "İçecek",
            "durum": "LOCAL",
            "cati_sirket": "Shard İçecek A.Ş.",
            "mensei": "Türkiye",
            "barkodlar": ["8691234567883"],
            "aciklama": "İkinci parça markası."
          }
        ]
      }
    """.trimIndent()

    var shardRequestsCount = 0
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/markalar.json") { exchange ->
      val bytes = indexPayload.toByteArray(Charsets.UTF_8)
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(200, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    }
    server.createContext("/markalar_1.json") { exchange ->
      shardRequestsCount++
      val bytes = shard1Payload.toByteArray(Charsets.UTF_8)
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(200, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    }
    server.createContext("/markalar_2.json") { exchange ->
      shardRequestsCount++
      val bytes = shard2Payload.toByteArray(Charsets.UTF_8)
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(200, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    }
    server.start()
    try {
      val localUrl = "http://127.0.0.1:${server.address.port}/markalar.json"
      val olderDb = com.example.model.BrandDatabase(veritabaniSurumu = 84, surumEtiketi = "v10.0")
      val (result, updatedDb) = repo.checkRemoteUpdate(
        currentDb = olderDb,
        forceUpdate = false,
        overrideUrl = localUrl
      )
      assertTrue(result is RemoteUpdateResult.Updated)
      assertEquals(2, (result as RemoteUpdateResult.Updated).brandCount)
      assertEquals("v10.1", result.versionLabel)
      assertEquals(listOf("shard_brand_1", "shard_brand_2"), updatedDb?.markalar?.map { it.id })
      assertEquals(2, shardRequestsCount)

      // When already up-to-date, shard files must not be re-downloaded
      val (upToDateResult, _) = repo.checkRemoteUpdate(
        currentDb = updatedDb!!,
        forceUpdate = false,
        overrideUrl = localUrl
      )
      assertTrue(upToDateResult is RemoteUpdateResult.UpToDate)
      assertEquals(2, shardRequestsCount)
    } finally {
      server.stop(0)
    }
  }

  @Test
  fun `legacy repo url migrates to yerlibak-app and dynamic markalar_1_to_7 shards merge cleanly`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("yerlibak_prefs", Context.MODE_PRIVATE)
    prefs.edit().putString(
      "remote_json_url",
      "https://raw.githubusercontent.com/cancia44/" + "yerlibak-db/main/markalar.json"
    ).apply()

    val repo = YerliBakRepository(context)
    assertEquals(
      "https://raw.githubusercontent.com/cancia44/yerlibak-app/main/markalar.json",
      repo.getRemoteJsonUrl()
    )

    val shardNames = (1..7).map { "markalar_$it.json" }
    val indexPayload = """
      {
        "veritabani_surumu": 86,
        "surum_etiketi": "v10.2",
        "son_guncelleme": "8.12.2026",
        "toplam_marka": 7,
        "parca_boyutu": 1,
        "parcalar": [${shardNames.joinToString(",") { "\"$it\"" }}],
        "markalar": []
      }
    """.trimIndent()

    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/cancia44/yerlibak-app/main/markalar.json") { exchange ->
      val bytes = indexPayload.toByteArray(Charsets.UTF_8)
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(200, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    }
    for (i in 1..7) {
      val shardPayload = """
        {
          "veritabani_surumu": 86,
          "surum_etiketi": "v10.2",
          "markalar": [
            {
              "id": "remote_shard_$i",
              "marka_adi": "Uzak Marka $i",
              "kategori": "Gıda",
              "durum": "LOCAL",
              "cati_sirket": "Yerli Gıda $i A.Ş.",
              "mensei": "Türkiye",
              "barkodlar": ["86910000000${i}0"],
              "aciklama": "Parça $i açıklaması."
            }
          ]
        }
      """.trimIndent()
      server.createContext("/cancia44/yerlibak-app/main/markalar_$i.json") { exchange ->
        val bytes = shardPayload.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
      }
    }
    server.start()
    try {
      val localUrl = "http://127.0.0.1:${server.address.port}/cancia44/yerlibak-app/main/markalar.json"
      val olderDb = com.example.model.BrandDatabase(veritabaniSurumu = 84, surumEtiketi = "v10.0")
      val (result, updatedDb) = repo.checkRemoteUpdate(
        currentDb = olderDb,
        forceUpdate = false,
        overrideUrl = localUrl
      )
      assertTrue(result is RemoteUpdateResult.Updated)
      assertEquals(7, (result as RemoteUpdateResult.Updated).brandCount)
      assertEquals((1..7).map { "remote_shard_$it" }, updatedDb?.markalar?.map { it.id })
    } finally {
      server.stop(0)
    }
  }

  @Test
  fun `github token saves locally and publishChangesToGithub updates affected shard and index version`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)

    repo.saveGithubToken("ghp_test_local_token_123")
    assertEquals("ghp_test_local_token_123", repo.getGithubToken())

    val brand1 = com.example.model.BrandItem(
      id = "brand_a",
      markaAdi = "Marka A",
      kategori = "Gıda",
      durum = "LOCAL",
      catiSirket = "A Şirketi",
      mensei = "Türkiye",
      barkodlar = listOf("8691000000018"),
      aciklama = "Açıklama A"
    )
    val brand2 = com.example.model.BrandItem(
      id = "brand_b",
      markaAdi = "Marka B",
      kategori = "İçecek",
      durum = "LOCAL",
      catiSirket = "B Şirketi",
      mensei = "Türkiye",
      barkodlar = listOf("8691000000025"),
      aciklama = "Açıklama B"
    )
    val brand3 = com.example.model.BrandItem(
      id = "brand_c",
      markaAdi = "Marka C",
      kategori = "Gıda",
      durum = "BOYCOTT",
      catiSirket = "C Corp",
      mensei = "ABD",
      barkodlar = listOf("5010000000019"),
      aciklama = "Açıklama C"
    )

    val initialDb = com.example.model.BrandDatabase(
      veritabaniSurumu = 84,
      surumEtiketi = "v10.0",
      guncellemeTarihi = "7.12.2026",
      sonGuncelleme = "7.12.2026",
      markalar = listOf(brand1, brand2),
      toplamMarka = 2,
      parcaBoyutu = 2
    )

    // Add a 3rd brand (appended -> belongs to markalar_2.json with parca_boyutu = 2)
    val dbAfterAdd = repo.addBrand(initialDb, brand3)
    assertEquals(setOf("brand_c"), repo.getPendingPublishBrandIds())

    val remoteIndexJson = """
      {
        "veritabani_surumu": 84,
        "surum_etiketi": "v10.0",
        "guncelleme_tarihi": "7.12.2026",
        "son_guncelleme": "7.12.2026",
        "toplam_marka": 2,
        "parca_boyutu": 2,
        "parcalar": ["markalar_1.json"],
        "markalar": []
      }
    """.trimIndent()
    val remoteIndexBase64 = remoteIndexJson.encodeUtf8().base64()

    val putMethodsAndBodies = mutableMapOf<String, String>()
    var capturedAuthHeader: String? = null

    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/repos/cancia44/yerlibak-app/contents/") { exchange ->
      capturedAuthHeader = exchange.requestHeaders.getFirst("Authorization")
      val path = exchange.requestURI.path
      when {
        exchange.requestMethod == "GET" && path.endsWith("/contents/") -> {
          val dirJson = """[{"name":"markalar.json","path":"markalar.json","sha":"sha_index_old"},{"name":"markalar_1.json","path":"markalar_1.json","sha":"sha_shard_1"}]"""
          val bytes = dirJson.toByteArray(Charsets.UTF_8)
          exchange.sendResponseHeaders(200, bytes.size.toLong())
          exchange.responseBody.use { it.write(bytes) }
        }
        exchange.requestMethod == "GET" && path.endsWith("/markalar.json") -> {
          val fileJson = """{"name":"markalar.json","path":"markalar.json","sha":"sha_index_old","content":"$remoteIndexBase64","encoding":"base64"}"""
          val bytes = fileJson.toByteArray(Charsets.UTF_8)
          exchange.sendResponseHeaders(200, bytes.size.toLong())
          exchange.responseBody.use { it.write(bytes) }
        }
        exchange.requestMethod == "GET" && path.endsWith("/markalar_2.json") -> {
          exchange.sendResponseHeaders(404, -1)
        }
        exchange.requestMethod == "PUT" -> {
          val reqBody = exchange.requestBody.bufferedReader(Charsets.UTF_8).readText()
          putMethodsAndBodies[path.substringAfterLast('/')] = reqBody
          val respJson = """{"content":{"name":"${path.substringAfterLast('/')}","sha":"sha_new"}}"""
          val bytes = respJson.toByteArray(Charsets.UTF_8)
          exchange.sendResponseHeaders(200, bytes.size.toLong())
          exchange.responseBody.use { it.write(bytes) }
        }
        else -> {
          exchange.sendResponseHeaders(404, -1)
        }
      }
    }
    server.start()
    try {
      val apiBase = "http://127.0.0.1:${server.address.port}/repos/cancia44/yerlibak-app/contents/"
      val (result, updatedDb) = repo.publishChangesToGithub(
        currentDb = dbAfterAdd,
        tokenInput = "",
        overrideApiBaseUrl = apiBase
      )

      assertTrue("Expected Success, got $result", result is com.example.data.GitHubPublishResult.Success)
      val success = result as com.example.data.GitHubPublishResult.Success
      assertEquals("v10.1", success.newVersionLabel)
      assertEquals(listOf("markalar_2.json", "markalar.json"), success.updatedFiles)
      assertEquals("Bearer ghp_test_local_token_123", capturedAuthHeader)
      assertTrue(putMethodsAndBodies.containsKey("markalar_2.json"))
      assertTrue(putMethodsAndBodies.containsKey("markalar.json"))
      assertTrue(!putMethodsAndBodies.containsKey("markalar_1.json"))
      assertEquals(85, updatedDb?.veritabaniSurumu)
      assertEquals("v10.1", updatedDb?.surumEtiketi)
      assertTrue(repo.getPendingPublishBrandIds().isEmpty())
    } finally {
      server.stop(0)
    }

    // Clear token locally
    repo.saveGithubToken("")
    assertEquals("", repo.getGithubToken())
  }

  @Test
  fun `submitReport attaches sender device info and central sync separates user vs incoming reports`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)

    assertEquals(false, repo.isDeveloperModeUnlocked())

    val ownReport = com.example.model.UserReport(
      id = "my_rep_1",
      bildirimTuru = "Yeni Ürün",
      markaAdi = "Anadolu Çay",
      kategori = "İçecek",
      barkod = "8690999111222",
      gerekce = "Ticaret sicil ve ambalaj bilgisi yerli üreticidir.",
      tarihEtiketi = "08.12.2026",
      olusturulmaMs = 1_700_000_000_000L
    )

    val submitted = repo.submitReport(ownReport)
    assertEquals(1, submitted.size)
    val saved = submitted.first()
    assertEquals(com.example.model.ReportStatus.PENDING, saved.durumEtiketi)
    assertTrue(saved.cihazModeli.isNotBlank())
    assertTrue(saved.platform.contains("Android"))
    assertTrue(saved.cihazKimligi.startsWith("YB-"))

    val centralPoolJson = """
      {
        "bildirimler": [
          {
            "id": "my_rep_1",
            "bildirim_turu": "Yeni Ürün",
            "marka_adi": "Anadolu Çay",
            "kategori": "İçecek",
            "barkod": "8690999111222",
            "gerekce": "Ticaret sicil ve ambalaj bilgisi yerli üreticidir.",
            "tarih_etiketi": "08.12.2026",
            "olusturulma_ms": 1700000000000,
            "durum_etiketi": "İnceleniyor",
            "cihaz_modeli": "${saved.cihazModeli}",
            "platform": "${saved.platform}",
            "cihaz_kimligi": "${saved.cihazKimligi}"
          },
          {
            "id": "other_user_rep_2",
            "bildirim_turu": "Düzeltme Talebi",
            "marka_adi": "Başka Marka",
            "kategori": "Gıda",
            "barkod": "8690888777666",
            "gerekce": "Başka cihazdan gönderilen düzeltme bildirimi.",
            "tarih_etiketi": "08.12.2026",
            "olusturulma_ms": 1700000005000,
            "durum_etiketi": "İnceleme Bekliyor",
            "cihaz_modeli": "Samsung SM-S928B",
            "platform": "Android 15 (SDK 35)",
            "cihaz_kimligi": "YB-OTHERDEV99"
          }
        ]
      }
    """.trimIndent()

    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/pending_reports.json") { exchange ->
      val bytes = centralPoolJson.toByteArray(Charsets.UTF_8)
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(200, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    }
    server.start()
    try {
      val reportsUrl = "http://127.0.0.1:${server.address.port}/pending_reports.json"
      val (myReports, incomingReports) = repo.syncReportsFromCentralPool(
        overrideRemoteReportsUrl = reportsUrl
      )

      // Normal user list contains only their own report, with updated status from central pool
      assertEquals(listOf("my_rep_1"), myReports.map { it.id })
      assertEquals(com.example.model.ReportStatus.IN_REVIEW, myReports.first().durumEtiketi)

      // Developer incoming pool contains reports from all users with sender metadata intact
      assertEquals(listOf("other_user_rep_2", "my_rep_1"), incomingReports.map { it.id })
      val other = incomingReports.first { it.id == "other_user_rep_2" }
      assertEquals("Samsung SM-S928B", other.cihazModeli)
      assertEquals("YB-OTHERDEV99", other.cihazKimligi)
    } finally {
      server.stop(0)
    }
  }

  @Test
  fun `admin report approval updates status to Onaylandi and publishes brand plus pending_reports to github`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)
    repo.saveGithubToken("ghp_admin_token_xyz")

    val report = com.example.model.UserReport(
      id = "admin_rep_1",
      bildirimTuru = "Yeni Ürün",
      markaAdi = "Yeni Anadolu",
      kategori = "Gıda",
      barkod = "8690555444333, 8690555444340",
      barkodlar = listOf("8690555444333", "8690555444340"),
      gerekce = "Yerli gıda üreticisi kaydı.",
      tarihEtiketi = "08.12.2026",
      olusturulmaMs = 1_700_000_010_000L
    )
    repo.submitReport(report)

    val initialDb = com.example.model.BrandDatabase(
      veritabaniSurumu = 84,
      surumEtiketi = "v10.0",
      guncellemeTarihi = "7.12.2026",
      sonGuncelleme = "7.12.2026",
      markalar = listOf(
        com.example.model.BrandItem(
          id = "mevcut_1",
          markaAdi = "Mevcut",
          kategori = "Gıda",
          durum = "LOCAL",
          catiSirket = "Mevcut A.Ş.",
          mensei = "Türkiye",
          barkodlar = listOf("8691000000018"),
          aciklama = "Mevcut marka."
        )
      ),
      toplamMarka = 1,
      parcaBoyutu = 15000
    )

    val remoteIndexJson = """
      {
        "veritabani_surumu": 84,
        "surum_etiketi": "v10.0",
        "guncelleme_tarihi": "7.12.2026",
        "son_guncelleme": "7.12.2026",
        "toplam_marka": 1,
        "parca_boyutu": 15000,
        "parcalar": ["markalar_1.json"],
        "markalar": []
      }
    """.trimIndent().encodeUtf8().base64()

    val uploadedFiles = mutableListOf<String>()
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/repos/cancia44/yerlibak-app/contents/") { exchange ->
      val path = exchange.requestURI.path
      when {
        exchange.requestMethod == "GET" && path.endsWith("/contents/") -> {
          val dirJson = """[{"name":"markalar.json","path":"markalar.json","sha":"sha_idx"},{"name":"markalar_1.json","path":"markalar_1.json","sha":"sha_s1"}]"""
          val bytes = dirJson.toByteArray(Charsets.UTF_8)
          exchange.sendResponseHeaders(200, bytes.size.toLong())
          exchange.responseBody.use { it.write(bytes) }
        }
        exchange.requestMethod == "GET" && path.endsWith("/markalar.json") -> {
          val fileJson = """{"name":"markalar.json","path":"markalar.json","sha":"sha_idx","content":"$remoteIndexJson","encoding":"base64"}"""
          val bytes = fileJson.toByteArray(Charsets.UTF_8)
          exchange.sendResponseHeaders(200, bytes.size.toLong())
          exchange.responseBody.use { it.write(bytes) }
        }
        exchange.requestMethod == "GET" && path.endsWith("/pending_reports.json") -> {
          exchange.sendResponseHeaders(404, -1)
        }
        exchange.requestMethod == "PUT" -> {
          val fileName = path.substringAfterLast('/')
          uploadedFiles.add(fileName)
          exchange.requestBody.bufferedReader(Charsets.UTF_8).readText()
          val resp = """{"content":{"name":"$fileName","sha":"sha_updated"}}"""
          val bytes = resp.toByteArray(Charsets.UTF_8)
          exchange.sendResponseHeaders(200, bytes.size.toLong())
          exchange.responseBody.use { it.write(bytes) }
        }
        else -> exchange.sendResponseHeaders(404, -1)
      }
    }
    server.start()
    try {
      val apiBase = "http://127.0.0.1:${server.address.port}/repos/cancia44/yerlibak-app/contents/"

      val (reviewMine, _, reviewSynced) = repo.updateReportStatus(
        reportId = "admin_rep_1",
        newStatus = com.example.model.ReportStatus.IN_REVIEW,
        overrideApiBaseUrl = apiBase
      )
      assertTrue(reviewSynced)
      assertEquals(com.example.model.ReportStatus.IN_REVIEW, reviewMine.first().durumEtiketi)

      val dbAfterApprove = repo.addBrand(
        initialDb,
        com.example.model.BrandItem(
          id = "yeni_anadolu",
          markaAdi = "Yeni Anadolu",
          kategori = "Gıda",
          durum = "LOCAL",
          catiSirket = "Anadolu A.Ş.",
          mensei = "Türkiye",
          barkodlar = report.allBarcodes(),
          aciklama = "Yerli gıda üreticisi."
        )
      )
      val (approvedMine, _, approvedSynced) = repo.updateReportStatus(
        reportId = "admin_rep_1",
        newStatus = com.example.model.ReportStatus.APPROVED,
        overrideApiBaseUrl = apiBase
      )
      assertTrue(approvedSynced)
      assertEquals(com.example.model.ReportStatus.APPROVED, approvedMine.first().durumEtiketi)

      val (pubRes, updatedDb) = repo.publishChangesToGithub(
        currentDb = dbAfterApprove,
        tokenInput = "",
        overrideApiBaseUrl = apiBase
      )
      assertTrue("Expected Success, got $pubRes", pubRes is com.example.data.GitHubPublishResult.Success)
      assertEquals(2, updatedDb?.markalar?.size)
      assertTrue(uploadedFiles.contains("markalar_1.json"))
      assertTrue(uploadedFiles.contains("markalar.json"))
      assertTrue(uploadedFiles.contains("pending_reports.json"))
    } finally {
      server.stop(0)
    }
  }

  @Test
  fun `rejectOrDeleteReport removes report from local and remote pending_reports pool`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)
    repo.saveGithubToken("ghp_admin_delete_token")

    val reportKeep = com.example.model.UserReport(
      id = "keep_1",
      bildirimTuru = "Yeni Ürün",
      markaAdi = "Kalacak Marka",
      barkod = "8697414055027",
      barkodlar = listOf("8697414055027"),
      kategori = "Gıda",
      gerekce = "Kabul edilmeyi bekleyen marka bildirimi.",
      tarihEtiketi = "08.12.2026",
      olusturulmaMs = 1_700_000_020_000L
    )
    val reportDelete = com.example.model.UserReport(
      id = "del_2",
      bildirimTuru = "Yeni Ürün",
      markaAdi = "Silinecek Marka",
      barkod = "8697414055034",
      barkodlar = listOf("8697414055034"),
      kategori = "Gıda",
      gerekce = "Hatalı veya mükerrer bildirim kaydı.",
      tarihEtiketi = "08.12.2026",
      olusturulmaMs = 1_700_000_030_000L
    )
    repo.submitReport(reportKeep)
    repo.submitReport(reportDelete)

    val remotePoolBeforeDelete = """
      {
        "bildirimler": [
          {"id":"keep_1","bildirim_turu":"Yeni Ürün","marka_adi":"Kalacak Marka","barkod":"8697414055027","barkodlar":["8697414055027"],"kategori":"Gıda","gerekce":"Kabul edilmeyi bekleyen marka bildirimi.","tarih_etiketi":"08.12.2026","olusturulma_ms":1700000020000},
          {"id":"del_2","bildirim_turu":"Yeni Ürün","marka_adi":"Silinecek Marka","barkod":"8697414055034","barkodlar":["8697414055034"],"kategori":"Gıda","gerekce":"Hatalı veya mükerrer bildirim kaydı.","tarih_etiketi":"08.12.2026","olusturulma_ms":1700000030000}
        ]
      }
    """.trimIndent().encodeUtf8().base64()

    var putPayloadDecoded = ""
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/repos/cancia44/yerlibak-app/contents/") { exchange ->
      val path = exchange.requestURI.path
      when {
        exchange.requestMethod == "GET" && path.endsWith("/pending_reports.json") -> {
          val fileJson = """{"name":"pending_reports.json","path":"pending_reports.json","sha":"sha_rep_1","content":"$remotePoolBeforeDelete","encoding":"base64"}"""
          val bytes = fileJson.toByteArray(Charsets.UTF_8)
          exchange.sendResponseHeaders(200, bytes.size.toLong())
          exchange.responseBody.use { it.write(bytes) }
        }
        exchange.requestMethod == "PUT" && path.endsWith("/pending_reports.json") -> {
          putPayloadDecoded = exchange.requestBody.bufferedReader(Charsets.UTF_8).readText()
          val resp = """{"content":{"name":"pending_reports.json","sha":"sha_rep_2"}}"""
          val bytes = resp.toByteArray(Charsets.UTF_8)
          exchange.sendResponseHeaders(200, bytes.size.toLong())
          exchange.responseBody.use { it.write(bytes) }
        }
        else -> exchange.sendResponseHeaders(404, -1)
      }
    }
    server.start()
    try {
      val apiBase = "http://127.0.0.1:${server.address.port}/repos/cancia44/yerlibak-app/contents/"
      val (mine, incoming, synced) = repo.rejectOrDeleteReport("del_2", overrideApiBaseUrl = apiBase)
      assertTrue(synced)
      assertEquals(listOf("keep_1"), mine.map { it.id })
      assertEquals(listOf("keep_1"), incoming.map { it.id })
      assertTrue(putPayloadDecoded.isNotEmpty())
      val contentB64 = Regex("\"content\"\\s*:\\s*\"([^\"]+)\"").find(putPayloadDecoded)?.groupValues?.get(1).orEmpty()
      val uploadedJson = contentB64.decodeBase64OrEmpty()
      assertTrue(uploadedJson.contains("keep_1"))
      assertTrue(!uploadedJson.contains("del_2"))
    } finally {
      server.stop(0)
    }
  }

  @Test
  fun `viewModel multiBarcode input validates duplicates and builds multi-barcode mailto body`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)
    val vm = com.example.ui.YerliBakViewModel(repo)

    // Invalid barcode produces format error
    vm.updateReportBarcode("12345")
    vm.addReportBarcodesFromInput()
    assertTrue(vm.uiState.value.reportBarcodes.isEmpty())
    assertTrue(vm.uiState.value.reportBarcodeError?.contains("Geçersiz") == true)

    // Comma and newline separated barcodes add cleanly without duplicates
    vm.updateReportBarcode("8697414055027, 8697414055034\n8697414055027")
    vm.addReportBarcodesFromInput()
    assertEquals(listOf("8697414055027", "8697414055034"), vm.uiState.value.reportBarcodes)
    assertEquals("", vm.uiState.value.reportBarcode)

    // Trying to add an already added barcode is blocked
    vm.updateReportBarcode("8697414055027")
    vm.addReportBarcodesFromInput()
    assertEquals(listOf("8697414055027", "8697414055034"), vm.uiState.value.reportBarcodes)
    assertTrue(vm.uiState.value.reportBarcodeError?.contains("zaten") == true)

    // Removing one tag keeps the remaining one
    vm.removeReportBarcode("8697414055027")
    assertEquals(listOf("8697414055034"), vm.uiState.value.reportBarcodes)

    // Mailto body includes all barcodes
    val mailBody = com.example.ui.screens.buildReportMailBody(
      com.example.model.UserReport(
        id = "mail_1",
        bildirimTuru = "Yeni Ürün",
        markaAdi = "Test Marka",
        barkod = "8697414055027, 8697414055034",
        barkodlar = listOf("8697414055027", "8697414055034"),
        kategori = "Gıda",
        gerekce = "Detaylı test gerekçesi yazısı en az 20 karakter.",
        tarihEtiketi = "08.12.2026",
        olusturulmaMs = 1000L
      )
    )
    assertTrue(mailBody.contains("8697414055027"))
    assertTrue(mailBody.contains("8697414055034"))
  }

  @Test
  fun `viewModel incorrect info report searches brands submits metadata and formats mailto body`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)
    val vm = com.example.ui.YerliBakViewModel(repo)

    // Wait for initial DB load
    var attempts = 0
    while (vm.uiState.value.isLoading && attempts < 100) {
      kotlinx.coroutines.delay(50)
      attempts++
    }
    assertTrue(vm.uiState.value.database.markalar.isNotEmpty())

    vm.selectReportTabMode(com.example.model.ReportTabMode.INCORRECT_INFO)
    vm.updateIncorrectSearchQuery("Adel")
    val suggestions = vm.filteredIncorrectBrandSuggestions()
    val adel = suggestions.firstOrNull { it.id == "adel" }
    assertTrue("Expected Adel brand suggestion", adel != null)

    vm.selectIncorrectBrand(adel!!)
    vm.updateIncorrectErrorType("Kategori Hatalı")
    vm.updateIncorrectCorrectInfo("Kırtasiye ve Okul Gereçleri")
    vm.updateIncorrectNotes("Adel ürünleri kırtasiye bölümünde daha net yer almalıdır.")
    vm.submitUserReport()

    var waitSubmit = 0
    while (vm.uiState.value.submittedReports.isEmpty() && waitSubmit < 60) {
      kotlinx.coroutines.delay(50)
      waitSubmit++
    }
    val submitted = vm.uiState.value.submittedReports.firstOrNull()
    assertTrue(submitted != null)
    assertEquals(com.example.model.ReportTabMode.INCORRECT_INFO.label, submitted!!.sekmeTuru)
    assertEquals("Kategori Hatalı", submitted.hataTuru)
    assertEquals("Kırtasiye ve Okul Gereçleri", submitted.dogruBilgi)
    assertEquals("adel", submitted.hedefMarkaId)
    assertTrue(submitted.cihazModeli.isNotBlank())
    assertTrue(submitted.cihazKimligi.startsWith("YB-"))

    val mailBody = com.example.ui.screens.buildReportMailBody(submitted)
    assertTrue(mailBody.contains("Hata Türü: Kategori Hatalı"))
    assertTrue(mailBody.contains("Doğru Olması Gereken Bilgi: Kırtasiye ve Okul Gereçleri"))
    assertTrue(mailBody.contains(submitted.cihazKimligi))
  }

  @Test
  fun `viewModel app feedback submits cleanly and admin approval never modifies brand database`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = YerliBakRepository(context)
    val vm = com.example.ui.YerliBakViewModel(repo)

    var attempts = 0
    while (vm.uiState.value.isLoading && attempts < 100) {
      kotlinx.coroutines.delay(50)
      attempts++
    }
    val initialBrandCount = vm.uiState.value.database.markalar.size
    assertTrue(initialBrandCount > 0)

    vm.selectReportTabMode(com.example.model.ReportTabMode.APP_FEEDBACK)
    vm.updateFeedbackType("Özellik İsteği")
    vm.updateFeedbackTitle("Favori Markalar Sekmesi")
    vm.updateFeedbackDetails("Sık kontrol ettiğim yerli markaları favorilere ekleyebilmek istiyorum.")
    vm.submitUserReport()

    var waitSubmit = 0
    while (vm.uiState.value.submittedReports.isEmpty() && waitSubmit < 60) {
      kotlinx.coroutines.delay(50)
      waitSubmit++
    }
    val feedbackReport = vm.uiState.value.submittedReports.firstOrNull()
    assertTrue(feedbackReport != null)
    assertTrue(feedbackReport!!.isAppFeedback)
    assertEquals("Özellik İsteği", feedbackReport.bildirimTuru)
    assertEquals("Favori Markalar Sekmesi", feedbackReport.istekBasligi)

    vm.unlockDeveloperMode()
    vm.requestApproveReportAndAddBrand(feedbackReport, isBoycott = false, parentCompanyAndOrigin = "Test")
    kotlinx.coroutines.delay(250)

    assertEquals(initialBrandCount, vm.uiState.value.database.markalar.size)
    assertEquals(0, vm.uiState.value.pendingPublishCount)
    val updatedStatus = vm.uiState.value.submittedReports.first { it.id == feedbackReport.id }.durumEtiketi
    assertEquals(com.example.model.ReportStatus.APPROVED, updatedStatus)
  }

  private fun String.decodeBase64OrEmpty(): String {
    return okio.ByteString.run {
      this@decodeBase64OrEmpty.decodeBase64()?.utf8().orEmpty()
    }
  }
}

