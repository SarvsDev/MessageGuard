package app.messageguard.local

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.UUID
import java.util.concurrent.Executors

fun Context.previewGranted() = if(Build.VERSION.SDK_INT < 27) PreviewListener.connected
    else getSystemService(NotificationManager::class.java)
    ?.isNotificationListenerAccessGranted(ComponentName(this,PreviewListener::class.java)) == true
fun Context.previewEnabled() = getSharedPreferences("setup",0).getBoolean("previews",false) && previewGranted()

// The alert intent holds a random key only. No message database is created.
object PreviewAlerts {
    data class Entry(val text:String,val source:String,val at:Long)
    private val cache=linkedMapOf<String,Entry>()
    @Synchronized fun save(text:String,source:String):String {
        val id=UUID.randomUUID().toString()
        while(cache.size>=12) cache.remove(cache.keys.first())
        cache[id]=Entry(text,source,SystemClock.elapsedRealtime())
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ forget(id) },600000L)
        return id
    }
    @Synchronized private fun forget(id:String) { cache.remove(id) }
    @Synchronized fun take(id:String)=cache.remove(id)?.takeIf { SystemClock.elapsedRealtime()-it.at<600000L }
    @Synchronized fun clear(){cache.clear()}
}

class PreviewListener: NotificationListenerService(){
    companion object { @Volatile var connected=false }
    private val worker=Executors.newSingleThreadExecutor()
    private val seen=linkedMapOf<String,Long>()
    private fun status(on:Boolean){
        connected=on
        getSharedPreferences("setup",0).edit().putLong("listenerChange",SystemClock.elapsedRealtime()).apply()
        if(!on) PreviewAlerts.clear()
    }
    override fun onListenerConnected(){status(true)}
    override fun onListenerDisconnected(){status(false)}
    override fun onDestroy(){
        status(false)
        worker.shutdownNow()
        super.onDestroy()
    }
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg=sbn.packageName
        if(pkg==packageName || !connected || !previewEnabled())return
        val source=when(pkg){
            "com.whatsapp" -> "WhatsApp"
            "com.whatsapp.w4b" -> "WhatsApp Business"
            Telephony.Sms.getDefaultSmsPackage(this) -> "SMS app"
            else -> return
        }
        val n=sbn.notification
        if(n.flags and Notification.FLAG_GROUP_SUMMARY!=0 ||
            n.category in listOf(Notification.CATEGORY_CALL,Notification.CATEGORY_PROGRESS,Notification.CATEGORY_TRANSPORT,Notification.CATEGORY_SERVICE))return
        val items=runCatching { extract(n) }.getOrNull() ?: return
        if(items.isEmpty() || worker.isShutdown)return
        val key=sbn.key.hashCode()
        worker.execute {
            if(!connected || !previewEnabled()) return@execute
            Phishing.load(this)
            for((body,time) in items){
                if(!connected || !previewEnabled()) break
                val now=SystemClock.elapsedRealtime()
                val fingerprint="$key/$time/${body.hashCode()}/${body.length}"
                if(now-(seen[fingerprint] ?: -900000L)<(if(time==0L) 5000L else 600000L))continue
                if(seen.size>=512)seen.remove(seen.keys.first())
                seen[fingerprint]=now
                val score=runCatching { SmsRisk.score(body) }.getOrNull() ?: continue
                if(!connected || !previewEnabled())break
                getSharedPreferences("setup",0).edit().putString("previewSource",source)
                    .putInt("previewScore",score).putLong("previewTime",System.currentTimeMillis()).apply()
                if(score>=30){
                    val token=PreviewAlerts.save(body,source)
                    notice(if(score>=60) "Likely scam · $source" else "Check message · $source",
                        "Risk $score/100 · Tap to review within 10 minutes",token.hashCode(),previewKey=token)
                }
            }
        }
    }
    @Suppress("DEPRECATION")
    private fun extract(n: Notification):List<Pair<String,Long>>{
        val e=n.extras ?: return emptyList()
        val raw=e.getParcelableArray(Notification.EXTRA_MESSAGES)
        if(!raw.isNullOrEmpty()){
            val messages=if(Build.VERSION.SDK_INT>=30){
                Notification.MessagingStyle.Message.getMessagesFromBundleArray(raw).mapNotNull { m ->
                    m.text?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { it to m.timestamp }
                }
            } else raw.filterIsInstance<Bundle>().mapNotNull { b ->
                b.getCharSequence("text")?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { it to b.getLong("time") }
            }
            if(messages.isNotEmpty())return messages
        }
        val lines=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank)?.let { s->s to 0L } }
        if(!lines.isNullOrEmpty())return lines
        val text=e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.takeIf { it.isNotBlank() }
            ?:e.getCharSequence(Notification.EXTRA_TEXT)
        return if(text.isNullOrBlank()) emptyList() else listOf(text.toString().trim() to 0L)
    }
}
