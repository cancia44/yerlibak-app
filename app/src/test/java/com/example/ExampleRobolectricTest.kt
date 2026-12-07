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
}
