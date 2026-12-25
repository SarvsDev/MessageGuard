package app.messageguard.local

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.PhoneNumberUtils

fun Context.isHandler() = Telephony.Sms.getDefaultSmsPackage(this) == packageName
fun Context.monitoring() = getSharedPreferences("setup",0).getBoolean("monitor",false) &&
    checkSelfPermission(android.Manifest.permission.RECEIVE_SMS)==PackageManager.PERMISSION_GRANTED
fun Context.historyEnabled() = getSharedPreferences("setup",0).getBoolean("history",false) &&
    checkSelfPermission(android.Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED
fun cleanPhone(raw: String): String {
    val trimmed = raw.trim()
    if (!Regex("""\+?[0-9 ().-]+""").matches(trimmed)) return ""
    return PhoneNumberUtils.stripSeparators(trimmed).takeIf { Regex("""\+?[0-9]{3,18}""").matches(it) }.orEmpty()
}

fun Context.notice(title: String, description: String, id: Int, address: String? = null, messageId: Long = -1, reviewBody: String? = null, unusual: Boolean = false, previewKey: String? = null) {
    val service = getSystemService(NotificationManager::class.java) ?: return
    service.createNotificationChannel(NotificationChannel("sms","Incoming messages",NotificationManager.IMPORTANCE_HIGH))
    val open = Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
    if (address != null) open.putExtra("thread",address)
    if(messageId>=0) open.putExtra("messageId",messageId)
    if(reviewBody!=null) open.putExtra("warning",reviewBody).putExtra("unusual",unusual)
        .addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
    if(previewKey!=null) open.putExtra("previewKey",previewKey)
    val tap = PendingIntent.getActivity(this,id,open,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val notification = Notification.Builder(this,"sms").setSmallIcon(R.drawable.guard)
        .setTimeoutAfter(if(previewKey==null) 0L else 600000L).setContentTitle(title).setContentText(description).setContentIntent(tap)
        .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build()
    runCatching { if(previewKey==null) service.notify(id,notification) else service.notify("preview",id,notification) }
}

object Outgoing {
    @Synchronized fun send(ctx: Context, phone: String, body: String): Boolean {
        val number = cleanPhone(phone)
        if (!ctx.isHandler() || number.isEmpty() || body.isBlank() || body.length>1600) return false
        val manager = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) ?: return false else SmsManager.getDefault()
        val parts = manager.divideMessage(body)
        val values = ContentValues().apply {
            put("address",number); put("body",body); put("date",System.currentTimeMillis())
            put("read",1); put("seen",1); put("type",4)
        }
        val uri = ctx.contentResolver.insert(Telephony.Sms.Outbox.CONTENT_URI,values) ?: return false
        val id = ContentUris.parseId(uri)
        val prefs = ctx.getSharedPreferences("sending",0)
        prefs.edit().putInt("left$id",parts.size).commit()
        try {
            val callbacks = ArrayList(parts.indices.map { i ->
                val event = Intent(ctx,Sent::class.java).setAction("sms.$id.$i").putExtra("id",id)
                PendingIntent.getBroadcast(ctx,0,event,PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE)
            })
            if (parts.size == 1) manager.sendTextMessage(number,null,body,callbacks[0],null)
            else manager.sendMultipartTextMessage(number,null,parts,callbacks,null)
            return true
        } catch (_: Exception) {
            update(ctx,id,false)
            return false
        }
    }

    @Synchronized fun update(ctx: Context,id: Long,success: Boolean) {
        val prefs = ctx.getSharedPreferences("sending",0)
        val left = prefs.getInt("left$id",0)
        if (left<=0) return
        if (success && left>1) {
            prefs.edit().putInt("left$id",left-1).commit()
            return
        }
        val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,id)
        ctx.contentResolver.update(uri,ContentValues().apply { put("type",if(success) 2 else 5) },null,null)
        prefs.edit().remove("left$id").apply()
        if (!success) ctx.notice("SMS failed","Check your SIM and service. Some parts may have been sent.",id.toInt())
    }
}
class Sent : BroadcastReceiver() {
    override fun onReceive(context: Context,intent: Intent) {
        if(context.isHandler()) runCatching { Outgoing.update(context,intent.getLongExtra("id",-1),resultCode==Activity.RESULT_OK) }
    }
}
class QuickReply : Service() {
    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action=="android.intent.action.RESPOND_VIA_MESSAGE") {
            val phone = intent.data?.schemeSpecificPart?.substringBefore('?').orEmpty()
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (!runCatching { Outgoing.send(this,phone,text) }.getOrDefault(false)) notice("Reply failed","Open Message Guard to try again.",8)
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
class Mms : BroadcastReceiver() {
    override fun onReceive(context: Context,intent: Intent) {
        context.notice("MMS unsupported","Switch to an MMS app and ask the sender to resend.",7)
    }
}
