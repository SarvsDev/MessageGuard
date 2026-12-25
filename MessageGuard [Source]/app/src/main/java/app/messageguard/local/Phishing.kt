package app.messageguard.local

import android.app.job.*
import android.content.*
import android.util.AtomicFile
import java.io.*
import java.net.*
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

object Phishing {
    private const val HOURS = 6L * 3600000
    private const val MAX = 1200000
    private val busy = AtomicBoolean()
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var index: LongArray? = null
    @Volatile var listener: (() -> Unit)? = null
    private fun file(c: Context) = AtomicFile(File(c.filesDir,"feed.bin"))
    private fun prefs(c: Context) = c.getSharedPreferences("phishing",0)
    private fun read(input: InputStream) = DataInputStream(input.buffered()).use {
        val n = it.readInt()
        require(n in 10000..MAX)
        LongArray(n) { _ -> it.readLong() }
    }
    @Synchronized fun load(c: Context) {
        if(index!=null) return
        index = runCatching { read(file(c).openRead()) }.getOrElse {
            prefs(c).edit().remove("last").apply()
            read(c.assets.open("phishing.bin"))
        }
    }
    private fun hash(md: MessageDigest, value: String): Long {
        val bytes = md.digest(value.toByteArray())
        var key=0L
        for(i in 0..7) key=(key shl 8) or (bytes[i].toLong() and 255L)
        return key
    }
    private fun domain(s: String) = IDN.toASCII(s.trimEnd('.')).lowercase()
    private fun path(url: URL) = (if(url.port>0 && url.port!=80 && url.port!=443) ":"+url.port else "") +
        url.path.ifEmpty { "/" } + (url.query?.let { "?"+it } ?: "")
    // Parse strings only. No connection is made to the SMS destination.
    // A shared redirect service hosts unrelated links. Only exact hits can identify a listed path.
    private val redirects = setOf("bit.ly","tinyurl.com","t.co","cutt.ly","goo.gl","is.gd","shorturl.at","rb.gy","forms.gle")
    fun match(raw: String): Int = runCatching {
        val keys=index ?: return 0
        if(raw.startsWith("upi:",true)) return 0
        val u=URL(if(raw.startsWith("http://",true)||raw.startsWith("https://",true)) raw else "https://$raw")
        val h=domain(u.host)
        val md=MessageDigest.getInstance("SHA-256")
        when {
            keys.binarySearch(hash(md,"u:"+h+path(u)))>=0 -> 2
            h.removePrefix("www.") in redirects -> 0
            keys.binarySearch(hash(md,"d:"+h))>=0 -> 1
            else -> 0
        }
    }.getOrDefault(0)

    fun status(c: Context): String {
        if(!enabled(c)) return "Offline checks · List downloads off"
        val last=prefs(c).getLong("last",0)
        val label=if(last==0L) "Bundled list" else "Checked "+java.text.DateFormat.getDateTimeInstance(3,3).format(java.util.Date(last))
        val prefix=if(busy.get()) "Updating · " else if(prefs(c).getBoolean("failed",false)) "Update failed · " else ""
        return prefix+label+" · "+(index?.size ?: 0)+" entries"
    }
    fun enabled(c: Context) = prefs(c).getBoolean("optIn",false)
    fun configure(c: Context, value: Boolean) {
        prefs(c).edit().putBoolean("optIn",value).apply()
        start(c)
        listener?.invoke()
    }
    fun start(c: Context) {
        val app=c.applicationContext
        val scheduler=app.getSystemService(JobScheduler::class.java)
        if(!enabled(c)){scheduler?.cancel(310);return}
        if(scheduler?.getPendingJob(310)==null) scheduler?.schedule(
            JobInfo.Builder(310,ComponentName(app,FeedJob::class.java)).setPeriodic(HOURS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
        sync(app,false)
    }
    fun sync(c: Context, force: Boolean, done: ()->Unit = {}) {
        val ctx=c.applicationContext
        if(!enabled(ctx)){done();return}
        if(!busy.compareAndSet(false,true)){done();return}
        worker.execute {
            try {
                load(ctx)
                val p=prefs(ctx)
                if(force || System.currentTimeMillis()-p.getLong("last",0) !in 0L until HOURS){
                    listener?.invoke()
                    update(ctx)
                }
            } catch (_: Exception) {prefs(ctx).edit().putBoolean("failed",true).apply()}
            finally { busy.set(false); listener?.invoke(); done() }
        }
    }
    private fun update(c: Context) {
        val p=prefs(c)
        val edit=p.edit()
        val feeds=listOf("domains","links")
        if(p.getLong("last",0)>0 && feeds.all { kind ->
            val tag=p.getString(kind,null)
            if(tag.isNullOrBlank()) false else runCatching {
                val head=URL("https://phish.co.za/latest/phishing-$kind-ACTIVE.txt").openConnection() as HttpsURLConnection
                try {
                    head.requestMethod="HEAD"
                    head.instanceFollowRedirects=false
                    head.connectTimeout=8000
                    head.readTimeout=8000
                    head.useCaches=false
                    head.responseCode==200 && head.getHeaderField("ETag")==tag
                } finally { head.disconnect() }
            }.getOrDefault(false)
        }){
            edit.putLong("last",System.currentTimeMillis()).putBoolean("failed",false).apply()
            return
        }
        val keys=LongArray(MAX)
        var n=0
        val md=MessageDigest.getInstance("SHA-256")
        for(kind in listOf("domains","links")){
            if(!enabled(c)) return
            val endpoint=URL("https://phish.co.za/latest/phishing-$kind-ACTIVE.txt")
            val conn=endpoint.openConnection() as HttpsURLConnection
            try {
                conn.instanceFollowRedirects=false
                conn.connectTimeout=12000
                conn.readTimeout=25000
                conn.useCaches=false
                require(conn.responseCode==200)
                edit.putString(kind,conn.getHeaderField("ETag"))
                val before=n
                var total=0
                conn.inputStream.bufferedReader().useLines { lines ->
                    for(line in lines){
                        total+=line.length
                        require(total<48000000 && line.length<65536)
                        val s=line.trim()
                        if(s.isEmpty() || s.startsWith("#")) continue
                        val key=runCatching {
                            if(kind=="domains"){
                                if(s.any { it in "/:@?# " }) null else "d:"+domain(s)
                            } else {
                                val url=URL(s)
                                if(url.protocol!="https" && url.protocol!="http") null else "u:"+domain(url.host)+path(url)
                            }
                        }.getOrNull() ?: continue
                        require(n<MAX)
                        keys[n++]=hash(md,key)
                    }
                }
                require(n-before >= if(kind=="domains") 10000 else 1000)
            } finally {conn.disconnect()}
        }
        java.util.Arrays.sort(keys,0,n)
        val db=file(c)
        val out=db.startWrite()
        try {
            val data=DataOutputStream(out.buffered())
            data.writeInt(n)
            for(i in 0 until n) data.writeLong(keys[i])
            data.flush()
            db.finishWrite(out)
        } catch(e: Exception){db.failWrite(out);throw e}
        index=keys.copyOf(n)
        edit.putLong("last",System.currentTimeMillis()).putBoolean("failed",false).apply()
    }
}
class FeedJob: JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Phishing.sync(this,false){jobFinished(params,false)}
        return true
    }
    override fun onStopJob(params: JobParameters)=true
}
