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
    val expectedDefault = "https://raw.githubusercontent.com/cancia44/yerlibak-db/main/markalar.json"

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
}
