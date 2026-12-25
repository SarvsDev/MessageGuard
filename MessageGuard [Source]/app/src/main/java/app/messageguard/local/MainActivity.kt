package app.messageguard.local

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import android.Manifest.permission.*
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.provider.ContactsContract.PhoneLookup
import android.net.Uri
import android.webkit.JavascriptInterface
import org.json.JSONArray
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var page: WebView
    private var ready = false
    private var pending: String? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var watching = false
    @Volatile private var generation = 0
    private val reload = Runnable { refresh() }
    private val observer = object : ContentObserver(ui) {
        override fun onChange(selfChange: Boolean) {
            ui.removeCallbacks(reload)
            ui.postDelayed(reload, 350)
        }
    }
    private fun allowed(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    private fun ask(reason: String, vararg permissions: String) = runOnUiThread {
        val missing = permissions.filterNot { allowed(it) }.toTypedArray()
        if (missing.isNotEmpty() && !isFinishing && !isDestroyed)
            AlertDialog.Builder(this).setTitle("Message Guard").setMessage(reason)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Continue") { _, _ -> requestPermissions(missing, 1) }.show()
    }
    private fun feedStatus() {
        if (ready && !isDestroyed) page.evaluateJavascript("feedChanged("+JSONObject.quote(Phishing.status(this))+")",null)
    }
    private val labels by lazy { getSharedPreferences("review",0) }
    private val setup by lazy { getSharedPreferences("setup",0) }
    private fun roleAvailable() = Build.VERSION.SDK_INT < 29 ||
        getSystemService(android.app.role.RoleManager::class.java)?.isRoleAvailable(android.app.role.RoleManager.ROLE_SMS)==true
    private fun requestCompanion(history: Boolean) {
        val permission = if(history) READ_SMS else RECEIVE_SMS
        val key = if(history) "history" else "monitor"
        if(setup.getBoolean(key,false) && allowed(permission)){
            setup.edit().putBoolean(key,false).apply()
            if (!history) getSystemService(android.app.NotificationManager::class.java)?.cancelAll()
            refresh()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(if(history) "Show existing SMS?" else "Check incoming SMS?")
            .setMessage(if(history) "Read stored SMS from your phone to show conversations and compare recent payment requests. This is optional. No SMS are changed."
                else "Allow Message Guard to read new SMS in the background, including private codes and texts from contacts. Checks stay on this phone. Risky texts can trigger a private alert. Your existing messaging app stays in place. Stop checks here at any time.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Continue") { _, _ ->
                if(allowed(permission)) {
                    setup.edit().putBoolean(key,true).apply()
                    refresh()
                } else requestPermissions(arrayOf(permission), if(history) 52 else 51)
            }.show()
    }
    private fun previewStatus(){
        if (!ready || isDestroyed) return
        val manager=getSystemService(android.app.NotificationManager::class.java)
        val alerts=manager?.areNotificationsEnabled()==true && manager.getNotificationChannel("sms")?.importance!=android.app.NotificationManager.IMPORTANCE_NONE
        val last=setup.getLong("previewTime",0)
        val source=JSONObject.quote(setup.getString("previewSource","") ?: "")
        val score=setup.getInt("previewScore",0)
        page.evaluateJavascript("previewStatus(${previewGranted()},${PreviewListener.connected},${setup.getBoolean("previews",false)},$alerts,$last,$score,$source)",null)
    }
    private fun notificationSettings(){
        runCatching { startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            .onFailure { android.widget.Toast.makeText(this,"Open Notification access in Android Settings.",android.widget.Toast.LENGTH_LONG).show() }
    }
    inner class Controls {
        @JavascriptInterface fun listenerSettings()=runOnUiThread { notificationSettings() }
        @JavascriptInterface fun togglePreviews()=runOnUiThread {
            if(previewEnabled()){
                setup.edit().putBoolean("previews",false).apply()
                PreviewAlerts.clear()
                val nm=getSystemService(android.app.NotificationManager::class.java)
                nm?.activeNotifications?.filter { it.tag=="preview" }?.forEach { nm.cancel(it.tag,it.id) }
                previewStatus()
                return@runOnUiThread
            }
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Check notification previews?")
                .setMessage("Android notification access can expose notifications from all apps. Message Guard checks visible previews from your SMS app, WhatsApp and WhatsApp Business on this phone, including saved contacts. Flagged text stays in memory for up to 10 minutes for review. Only the latest scan time, source app and score are saved. You can pause here and revoke access in Android settings.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Continue") { _,_ ->
                    setup.edit().putBoolean("previews",true).apply()
                    if(!previewGranted())notificationSettings()
                    else if(!PreviewListener.connected) runCatching { android.service.notification.NotificationListenerService.requestRebind(android.content.ComponentName(this@MainActivity,PreviewListener::class.java)) }
                    previewStatus()
                }.show()
        }
        @JavascriptInterface fun monitor() = runOnUiThread { requestCompanion(false) }
        @JavascriptInterface fun history() = runOnUiThread { requestCompanion(true) }
        @JavascriptInterface fun compose(number:String, body:String) = runOnUiThread {
            val recipient=cleanPhone(number)
            if (isHandler() || (number.isNotBlank() && recipient.isEmpty())) return@runOnUiThread
            val intent=Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",recipient,null)).putExtra("sms_body",body.take(1600))
            Telephony.Sms.getDefaultSmsPackage(this@MainActivity)?.let { intent.setPackage(it) }
            runCatching { startActivity(intent) }.onFailure { page.evaluateJavascript("notify('Open your messaging app to send.')",null) }
        }
        @JavascriptInterface fun appInfo() = runOnUiThread {
            runCatching { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName"))) }
        }
        @JavascriptInterface fun defaults() = runOnUiThread {
            runCatching { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                .onFailure { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
        }
        @JavascriptInterface fun pin(id: String, value: Boolean) {
            if(id.length in 1..100) setup.edit().putBoolean("pin:$id",value).apply()
        }
        @JavascriptInterface fun pinned(id: String) = setup.getBoolean("pin:$id",false)
        @JavascriptInterface fun updates() = Phishing.enabled(applicationContext)
        @JavascriptInterface fun toggleUpdates() = runOnUiThread {
            if (Phishing.enabled(this@MainActivity)) Phishing.configure(applicationContext,false)
            else AlertDialog.Builder(this@MainActivity).setTitle("Download phishing lists?")
                .setMessage("Check for updates every six hours when Android allows. Full downloads can use about 15 MB. Only the lists are requested from phish.co.za. Messages and URLs stay on this phone.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Enable downloads") { _,_->Phishing.configure(applicationContext,true) }.show()
        }
        @JavascriptInterface fun feedback(id: String, label: String) {
            if(id.toLongOrNull()==null || label !in listOf("spam","mistake","dismiss",""))return
            labels.edit().putString(id,label).apply()
        }
        @JavascriptInterface fun reputation(url: String): Int {
            Phishing.load(applicationContext)
            return Phishing.match(url)
        }
        @JavascriptInterface fun updateList() { Phishing.sync(applicationContext,true) }
        @JavascriptInterface fun enable() = runOnUiThread {
            if (!roleAvailable()) { refresh(); return@runOnUiThread }
            if (isHandler()) {
                ask("Read, receive and send SMS on this phone.", READ_SMS,RECEIVE_SMS,SEND_SMS)
            } else {
                AlertDialog.Builder(this@MainActivity).setTitle("Use Message Guard for SMS?")
                    .setMessage("Message Guard will receive and save standard text messages. It cannot receive MMS pictures or group MMS, and does not support RCS. MMS may be missed. Switch back in Settings → Default apps to restore MMS.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Choose SMS app") { _,_ ->
                        val chooser = if(Build.VERSION.SDK_INT>=29)
                            getSystemService(android.app.role.RoleManager::class.java)!!.createRequestRoleIntent(android.app.role.RoleManager.ROLE_SMS)
                        else Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME,packageName)
                        runCatching { startActivityForResult(chooser,42) }.onFailure {
                            setup.edit().putBoolean("roleDeclined",true).apply()
                            refresh()
                        }
                    }.show()
            }
        }
        @JavascriptInterface fun send(number: String, body: String) = runOnUiThread {
            val phone = cleanPhone(number)
            if (!isHandler() || !allowed(SEND_SMS) || phone.isBlank() || body.isBlank() || body.length>1600) {
                page.evaluateJavascript("notify('Check the number and SMS permissions.')",null)
                return@runOnUiThread
            }
            val risk = SmsRisk.score(body)
            AlertDialog.Builder(this@MainActivity).setTitle("Send SMS to $phone?")
                .setMessage((if(risk>=30) "Warning signs detected · $risk/100\n\n" else "") + body + "\n\nCarrier charges may apply.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Send SMS") { _,_ ->
                    worker.execute {
                        val ok = runCatching { Outgoing.send(this@MainActivity,phone,body) }.getOrDefault(false)
                        ui.post { if(!isDestroyed) { page.evaluateJavascript("sentResult($ok)",null); refresh() } }
                    }
                }.show()
        }
        @JavascriptInterface fun seen(id: String) {
            val row = id.toLongOrNull() ?: return
            if (isHandler()) worker.execute {
                runCatching { contentResolver.update(android.content.ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,row),
                    android.content.ContentValues().apply { put("read",1); put("seen",1) }, "read=0 AND type=1",null) }
            }
        }
        @JavascriptInterface fun contacts() = ask("Look up sender names on this phone. Names never affect the score.", READ_CONTACTS)
        @JavascriptInterface fun alerts() {
            if (Build.VERSION.SDK_INT < 33 || allowed(POST_NOTIFICATIONS)) appInfo() else ask("Show a warning for incoming SMS with risk signals. Message contents stay out of notifications.", POST_NOTIFICATIONS)
        }
    }
    override fun onActivityResult(code:Int, result:Int, data:Intent?) {
        super.onActivityResult(code,result,data)
        if(code==42) setup.edit().putBoolean("roleDeclined",!isHandler()).apply()
        if(code==42 && isHandler()) ask("Allow Message Guard to handle standard text messages.",READ_SMS,RECEIVE_SMS,SEND_SMS)
    }
    override fun onResume() { super.onResume(); refresh() }
    override fun onBackPressed() {
        if (!ready) { finish(); return }
        page.evaluateJavascript("back()") { if (it != "true") finish() }
    }
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if(code==51 || code==52) {
            val granted=results.firstOrNull()==PackageManager.PERMISSION_GRANTED
            setup.edit().putBoolean(if(code==51) "monitor" else "history",granted)
                .putBoolean(if(code==51) "blockedMonitor" else "blockedHistory",!granted).apply()
        }
        if (results.any { it != PackageManager.PERMISSION_GRANTED })
            android.widget.Toast.makeText(this, "Access unavailable. Check app permissions in Settings.", android.widget.Toast.LENGTH_LONG).show()
        refresh()
    }
    private fun displayName(number: String): String? {
        if (number.isBlank()) return null
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }
    private fun refresh() {
        if (!ready || isDestroyed) return
        previewStatus()
        val token = ++generation
        val read = (isHandler() && allowed(READ_SMS)) || historyEnabled()
        val names = allowed(READ_CONTACTS)
        val manager=getSystemService(android.app.NotificationManager::class.java)
        val alerts = manager?.areNotificationsEnabled()==true &&
            manager.getNotificationChannel("sms")?.importance!=android.app.NotificationManager.IMPORTANCE_NONE
        val handler=isHandler()
        val receive=if(handler) allowed(RECEIVE_SMS) && allowed(SEND_SMS) else monitoring()
        val blocked=setup.getBoolean("blockedMonitor",false) || (setup.getBoolean("monitor",false) && !allowed(RECEIVE_SMS))
        val last=setup.getLong("lastCheck",0)
        val lastScore=setup.getInt("lastScore",0)
        page.evaluateJavascript("state($read,$receive,$names,$alerts,$handler,$blocked,${roleAvailable()},$last,$lastScore)",null)
        if (!read && watching) {
            contentResolver.unregisterContentObserver(observer)
            watching = false
        }
        if (!read) return
        if (!watching) {
            runCatching {
                contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
                watching = true
            }
        }
        worker.execute {
            try {
                val cache = mutableMapOf<String, String?>()
                val cursor = contentResolver.query(Telephony.Sms.CONTENT_URI,
                    arrayOf("_id","address","body","date","type","read"), "type IN (1,2,4,5,6)",null,"date DESC") ?: error("SMS unavailable")
                cursor.use {
                    var rows = JSONArray()
                    var reset = true
                    fun flush() {
                        val js = "ingest($rows,$reset)"
                        ui.post { if (token == generation && allowed(READ_SMS)) page.evaluateJavascript(js, null) }
                        rows = JSONArray()
                        reset = false
                    }
                    while (it.moveToNext()) {
                        if (token != generation) return@execute
                        val number = it.getString(1).orEmpty()
                        if (names && number !in cache) cache[number] = runCatching { displayName(number) }.getOrNull()
                        val name = cache[number]
                        val body=it.getString(2).orEmpty()
                        rows.put(JSONObject().put("id",it.getLong(0)).put("body",body)
                            .put("label",labels.getString(it.getString(0),""))
                            .put("unusual",it.getInt(4)==1 && SmsRisk.unusual(this@MainActivity,number,it.getLong(3),body))
                            .put("pinned",setup.getBoolean("pin:"+number.replace(Regex("[ ()-]"),""),false))
                            .put("sender",name ?: number.ifBlank { "Unknown" }).put("saved",name != null)
                            .put("time",it.getLong(3)).put("number",number).put("type",it.getInt(4)).put("unread",it.getInt(5)==0))
                        if (rows.length() >= 200) flush()
                    }
                    if (reset || rows.length() > 0) flush()
                }
            } catch (_: Exception) {
                ui.post { if (token == generation) page.evaluateJavascript("loadFailed()", null) }
            }
        }
    }

    private val statusListener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
        if(key=="previewTime" || key=="listenerChange") ui.post {previewStatus()}
        if (key=="lastCheck") ui.post { if (ready && !isDestroyed) page.evaluateJavascript("lastScan("+setup.getLong("lastCheck",0)+","+setup.getInt("lastScore",0)+")",null) }
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.statusBarColor = 0xff080a0e.toInt()
        window.navigationBarColor=0xff080a0e.toInt()
        setup.registerOnSharedPreferenceChangeListener(statusListener)
        Phishing.listener = { ui.post { feedStatus() } }
        Phishing.start(applicationContext)
        page = WebView(this)
        page.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        page.addJavascriptInterface(Controls(), "Guard")
        setContentView(page)
        page.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
        }
        page.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun onPageFinished(view: WebView, url: String) {
                ready = true
                feedStatus()
                refresh()
                deliver()
            }
        }
        accept(intent)
        val html = assets.open("index.html").bufferedReader().use { it.readText() }
        page.loadDataWithBaseURL("https://messageguard.invalid/", html, "text/html", "UTF-8", null)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        accept(intent)
    }

    private var alertId = -1L
    private var target: String? = null
    private var draft = ""
    private var unusualWarning=false
    private var previewToken:String?=null
    private fun accept(source: Intent) {
        if(source.hasExtra("previewKey")){
            previewToken=source.getStringExtra("previewKey")
            source.removeExtra("previewKey")
            deliver()
            return
        }
        if (monitoring() && source.hasExtra("warning")) {
            pending=source.getStringExtra("warning")
            unusualWarning=source.getBooleanExtra("unusual",false)
            source.removeExtra("warning")
            deliver()
            return
        }
        alertId=source.getLongExtra("messageId",-1)
        target = if(source.action==Intent.ACTION_SENDTO) source.data?.schemeSpecificPart?.substringBefore('?').orEmpty() else source.getStringExtra("thread")
        draft = source.getStringExtra("sms_body").orEmpty()
        if(target!=null) deliver()
        if (source.action == Intent.ACTION_SEND && source.type == "text/plain") {
            pending = source.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            deliver()
        }
    }

    private fun deliver() {
        if (!ready) return
        previewToken?.let { token ->
            previewToken=null
            val item=if(previewEnabled()) PreviewAlerts.take(token) else null
            if(item==null)page.evaluateJavascript("notify('Preview expired. Review the original message in its app.')",null)
            else page.evaluateJavascript("receiveText("+JSONObject.quote(item.text)+",false,"+JSONObject.quote(item.source)+")",null)
            return
        }
        target?.let {
            if(alertId>=0) page.evaluateJavascript("showAlert($alertId)",null)
            else page.evaluateJavascript("openNumber(" + JSONObject.quote(it) + "," + JSONObject.quote(draft) + ")",null)
            target = null
        }
        val text = pending ?: return
        pending = null
        page.evaluateJavascript("receiveText(" + JSONObject.quote(text) + "," + unusualWarning + ")", null)
        unusualWarning=false
    }

    override fun onDestroy() {
        ++generation
        if (watching) contentResolver.unregisterContentObserver(observer)
        ui.removeCallbacks(reload)
        worker.shutdownNow()
        setup.unregisterOnSharedPreferenceChangeListener(statusListener)
        Phishing.listener = null
        page.destroy()
        super.onDestroy()
    }
}
