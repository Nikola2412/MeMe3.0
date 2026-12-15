package com.example.meme30.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.example.meme30.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.net.URLEncoder

data class Meme(
    val id: String,
    val channelId: String,
    val creator: String
)

data class Video(
    val id: String,
    val title: String,
    val channelId: String,
    val creator: String
)

object BackendApi {
    private val baseUrl = BuildConfig.BACKEND_BASE_URL.trim().trimEnd('/')
    private val imageRequests = Semaphore(permits = 2)
    private val imageCache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 16 / 1024).toInt()
    ) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int =
            bitmap.byteCount / 1024
    }
    private val videoListLock = kotlinx.coroutines.sync.Mutex()
    @Volatile
    private var cachedVideos: List<Video>? = null

    const val MEME_PAGE_SIZE = 20

    fun getMemeUrl(memeId: String): String =
        "$baseUrl/id_memea=${Uri.encode(memeId)}"

    suspend fun authenticate(username: String, password: String): String? =
        withContext(Dispatchers.IO) {
            val response = postForm(
                url = "$baseUrl/android_auth",
                fields = mapOf(
                    "username" to username,
                    "password" to password
                )
            )
            val id = JSONObject(response).optString("id", "-1")
            id.takeUnless { it == "-1" }
        }

    suspend fun createAccount(username: String, password: String): Boolean =
        withContext(Dispatchers.IO) {
            postForm(
                url = "$baseUrl/create",
                fields = mapOf(
                    "username" to username,
                    "password" to password
                ),
                expectJson = false
            )
            true
        }

    suspend fun getMemes(offset: Int): List<Meme> = withContext(Dispatchers.IO) {
        require(offset >= 0) { "Meme offset cannot be negative." }
        val response = get("$baseUrl/more_memes?n=$offset")
        val items = JSONArray(response)
        List(items.length()) { index ->
            val item = items.getJSONObject(index)
            Meme(
                id = item.getString("id"),
                channelId = item.getString("id_kanala"),
                creator = item.getString("name")
            )
        }
    }

    suspend fun getVideos(): List<Video> = withContext(Dispatchers.IO) {
        cachedVideos?.let { return@withContext it }
        videoListLock.withLock {
            cachedVideos?.let { return@withLock it }
            val response = get("$baseUrl/videos?n=0")
            val items = JSONArray(response)
            List(items.length()) { index ->
                val item = items.getJSONObject(index)
                Video(
                    id = item.getString("id"),
                    title = item.getString("ime"),
                    channelId = item.getString("id_kanala"),
                    creator = item.getString("name")
                )
            }.also { cachedVideos = it }
        }
    }

    suspend fun getMemeImage(memeId: String, maxDimensionPx: Int = 480): Bitmap =
        getCachedImage(
            cacheKey = "$memeId:$maxDimensionPx",
            imageUrl = getMemeUrl(memeId),
            maxDimensionPx = maxDimensionPx,
            errorMessage = "The backend returned an invalid meme image."
        )

    fun getCachedMemeImage(
        memeId: String,
        maxDimensionPx: Int = 480
    ): Bitmap? = imageCache.get("$memeId:$maxDimensionPx")

    suspend fun getVideoThumbnail(videoId: String, maxDimensionPx: Int = 640): Bitmap =
        getCachedImage(
            cacheKey = "video-thumbnail:$videoId:$maxDimensionPx",
            imageUrl = "$baseUrl/thubnails/${Uri.encode(videoId)}.jpg",
            maxDimensionPx = maxDimensionPx,
            errorMessage = "The backend returned an invalid video thumbnail."
        )

    fun getCachedVideoThumbnail(
        videoId: String,
        maxDimensionPx: Int = 640
    ): Bitmap? = imageCache.get("video-thumbnail:$videoId:$maxDimensionPx")

    fun videoStreamUrl(videoId: String): String {
        val encodedId = Uri.encode(videoId)
        return "$baseUrl/android_id_videa=$encodedId"
    }

    private fun get(path: String): String =
        String(getBytes(path), StandardCharsets.UTF_8)

    private suspend fun getCachedImage(
        cacheKey: String,
        imageUrl: String,
        maxDimensionPx: Int,
        errorMessage: String
    ): Bitmap = withContext(Dispatchers.IO) {
        imageCache.get(cacheKey)?.let { return@withContext it }

        imageRequests.withPermit {
            imageCache.get(cacheKey)?.let { return@withPermit it }
            val bytes = getBytes(imageUrl)
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(
                    width = bounds.outWidth,
                    height = bounds.outHeight,
                    maxDimensionPx = maxDimensionPx
                )
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                ?: throw IOException(errorMessage)
            imageCache.put(cacheKey, bitmap)
            bitmap
        }
    }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
        maxDimensionPx: Int
    ): Int {
        var sampleSize = 1
        while (
            width / sampleSize > maxDimensionPx ||
            height / sampleSize > maxDimensionPx
        ) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun getBytes(path: String): ByteArray {
        val connection = URL(path).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        try {
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw IOException("Backend request failed with HTTP $statusCode.")
            }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun postForm(
        url: String,
        fields: Map<String, String>,
        expectJson: Boolean = true
    ): String {
        val body = fields.entries.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
        }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }

        try {
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw IOException("Backend request failed with HTTP $statusCode.")
            }
            val response = connection.inputStream.use { it.readBytes() }
            if (expectJson) {
                return String(response, StandardCharsets.UTF_8)
            }
            return ""
        } finally {
            connection.disconnect()
        }
    }
}
