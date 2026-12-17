package com.omni.app.data.lyrics

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.*
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

class LyricsRepository(private val context: Context) {
    data class Lyrics(val id: String,val title: String,val artist: String,val synced: String,val plain: String,val instrumental: Boolean,val source: String) {
        val lines: List<LrcParser.Line> by lazy { LrcParser.parse(synced) }
    }
    companion object {
        private val requests=kotlinx.coroutines.sync.Mutex()
        @Volatile private var retryAfter=0L
        private var lastRequest=0L
    }
    private val prefs=context.getSharedPreferences("lyrics_options",0)
    fun key(uri: String)=MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun file(key: String)=File(File(context.filesDir,"lyrics").apply{mkdirs()},"$key.json")
    fun offset(key: String)=prefs.getInt(key,0)
    fun offset(key: String,value: Int) { prefs.edit().putInt(key,value.coerceIn(-10000,10000)).apply() }
    private fun encode(doc: Lyrics)=JSONObject().put("id",doc.id).put("trackName",doc.title).put("artistName",doc.artist).put("syncedLyrics",doc.synced).put("plainLyrics",doc.plain).put("instrumental",doc.instrumental).put("source",doc.source)
    private fun decode(json: JSONObject,source: String="LRCLIB"): Lyrics {
        fun text(name: String)=json.optString(name).takeUnless{it=="null"}.orEmpty()
        return Lyrics(text("id"),text("trackName"),text("artistName"),text("syncedLyrics"),text("plainLyrics"),json.optBoolean("instrumental"),text("source").ifBlank{source})
    }
    suspend fun cached(key: String): Lyrics?=withContext(Dispatchers.IO) { runCatching { val f=file(key);if(!f.isFile || f.length()>2000000) null else decode(JSONObject(f.readText())) }.getOrNull() }
    suspend fun save(key: String,doc: Lyrics)=withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val target=file(key);val temp=File(target.parentFile,".${java.util.UUID.randomUUID()}.tmp")
        try { temp.writeText(encode(doc).toString());currentCoroutineContext().ensureActive();android.system.Os.rename(temp.absolutePath,target.absolutePath) } finally {temp.delete()}
    }
    private suspend fun request(path: String,query: Map<String,String>): String?=withContext(Dispatchers.IO) {
        requests.lock()
        try {
            val now=SystemClock.elapsedRealtime()
            if(now<retryAfter) error("Lyrics service busy. Try again in ${(retryAfter-now)/1000+1} seconds, or import LRC.")
            val spacing=400-(now-lastRequest)
            if(spacing>0) delay(spacing)
            currentCoroutineContext().ensureActive();lastRequest=SystemClock.elapsedRealtime()
            val params=query.entries.joinToString("&") { URLEncoder.encode(it.key,"UTF-8")+"="+URLEncoder.encode(it.value,"UTF-8") }
            val connection=URL("https://lrclib.net$path?$params").openConnection() as HttpURLConnection
            connection.connectTimeout=8000;connection.readTimeout=12000
            connection.setRequestProperty("User-Agent","Omni/1.5.0 (https://github.com/ferrdishx/Omni)")
            try {
                when(val status=connection.responseCode) {
                    404 -> return@withContext null
                    429,503 -> {
                        val seconds=connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceAtLeast(1) ?: if(status==429) 60L else 5L
                        retryAfter=SystemClock.elapsedRealtime()+seconds.coerceAtMost(31536000)*1000
                        error("Lyrics service busy. Try again in $seconds seconds, or import LRC.")
                    }
                    200 -> {}
                    else -> error("Lyrics lookup failed (HTTP $status). You can import an LRC file.")
                }
                connection.inputStream.use { input ->
                    val bytes=java.io.ByteArrayOutputStream()
                    val buffer=ByteArray(8192)
                    while(true) {currentCoroutineContext().ensureActive();val count=input.read(buffer);if(count<0) break;check(bytes.size()+count<=2000000){"Lyrics response is too large"};bytes.write(buffer,0,count)}
                    bytes.toString("UTF-8")
                }
            } finally {connection.disconnect()}
        } finally { requests.unlock() }
    }
    suspend fun exact(title: String,artist: String,album: String,duration: Long): Lyrics? {
        if(title.isBlank() || artist.isBlank()) return null
        val query=linkedMapOf("track_name" to title,"artist_name" to artist)
        if(album.isNotBlank()) query["album_name"]=album
        if(duration in 1000..3600000) query["duration"]=(duration/1000).toString()
        return request("/api/get",query)?.let{decode(JSONObject(it))}
    }
    suspend fun search(title: String,artist: String): List<Lyrics> {
        require(title.isNotBlank()){ "Enter a song title" }
        val query=linkedMapOf("track_name" to title)
        if(artist.isNotBlank()) query["artist_name"]=artist
        val response=request("/api/search",query) ?: return emptyList()
        val entries=JSONArray(response)
        return (0 until minOf(entries.length(),20)).mapNotNull { entries.optJSONObject(it)?.let { json -> decode(json) } }
    }
    suspend fun importLrc(key: String,uri: Uri,title: String,artist: String): Lyrics=withContext(Dispatchers.IO) {
        val bytes=context.contentResolver.openInputStream(uri)?.use { input ->
            val output=java.io.ByteArrayOutputStream(); val buffer=ByteArray(8192)
            while(true) { currentCoroutineContext().ensureActive(); val count=input.read(buffer); if(count<0) break; check(output.size()+count<=1000000){"LRC file is too large"}; output.write(buffer,0,count) }; output.toByteArray()
        } ?: error("Could not open this LRC file")
        check(bytes.size<=1000000){"LRC file is too large"}
        val text=Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        check(LrcParser.parse(text).isNotEmpty()){ "No valid LRC timestamps were found" }
        Lyrics("local",title,artist,text,"",false,"Imported LRC").also {save(key,it)}
    }
}
