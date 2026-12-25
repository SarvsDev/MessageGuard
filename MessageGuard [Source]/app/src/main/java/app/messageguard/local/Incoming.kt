package app.messageguard.local

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import java.net.IDN
import java.util.concurrent.Executors

// Background checks never consult contacts or fetch the destination.
object SmsRisk {
    private val option = RegexOption.IGNORE_CASE
    private val rules = listOf(
        30 to Regex("""\b(won|winner|lottery|prize|reward|free gift)\b""", option),
        20 to Regex("""within\s+\d+\s*(minutes?|hours?)|\b(immediately|urgently?|urgent|last chance|expires today|tonight|right now)\b""", option),
        20 to Regex("""\b(blocked|suspended|disconnected|deactivated|legal action)\b""", option),
        60 to Regex("""\b(share|send|enter|tell|verify|provide)\b[^.!?]{0,30}\b(OTP|PIN|password|CVV|one.time code)\b""", option),
        30 to Regex("""\b(pay|send|transfer)\b[^.!?]{0,30}\b(fee|charge|deposit)\b""", option),
        15 to Regex("""\b(KYC|verify your account|update your (account|PAN))\b""", option),
        10 to Regex("""\b(click|tap|claim)\b""", option),




        35 to Regex("""\b(new number|lost my phone|don['’]t call)\b""", option),
        25 to Regex("""\b(send me|transfer money|send money)\b""", option),
    )
    private val links = Regex("""(?:https?:\/\/|upi:\/\/|www\.)[^\s<>"“”]+|(?:[a-z0-9][a-z0-9-]*\.)+(?:[a-z]{2,63}|xn--[a-z0-9-]+)\b(?::\d+)?(?:[/?#][^\s<>"“”]*)?|\b(?:\d{1,3}\.){3}\d{1,3}(?::\d+)?(?:\/[^\s<>]*)?""", option)
    private val negative = Regex("""\b(never|not|don['’]t|do not)\s+(?:ever\s+)?$""",option)
    private val short = Regex("""(^|\.)(bit\.ly|tinyurl\.com|t\.co|cutt\.ly|goo\.gl|is\.gd|shorturl\.at|rb\.gy)$""")
    private val familiar = Regex("""(^|\.)(examplebank|examplepost|exampleschool)\.example$""")
    private val suspicious = Regex("""(^|[.-])(kyc|verify|login|reward|claim|refund|secure|prize|unlock)([.-]|$)""")
    private val numeric = Regex("""\d+(\.\d+){3}""")
    private val request = Regex("""\b(pay|send money|send me|transfer|deposit|fee)\b""",option)
    fun unusual(c: Context, address: String, date: Long, body: String): Boolean {
        if(address.isBlank() || !request.containsMatchIn(body)) return false
        return runCatching {
            c.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI,arrayOf("body"),
                "address=? AND date<?",arrayOf(address,date.toString()),"date DESC")?.use {
                var count=0
                while(count<5 && it.moveToNext()) {
                    if(request.containsMatchIn(it.getString(0).orEmpty())) return@use false
                    count++
                }
                count>=2
            } ?: false
        }.getOrDefault(false)
    }
    fun score(body: String): Int {
        val words = rules.withIndex().sumOf { (index, rule) ->
            val matched = rule.second.findAll(body).any { m ->
                index != 3 || !negative.containsMatchIn(body.substring(maxOf(0,m.range.first-22),m.range.first))
            }
            if (matched) rule.first else 0
        }
        val flags = mutableMapOf<String,Int>()
        for (match in links.findAll(body)) {
            val raw = match.value.lowercase().trimEnd('.',',',';',':','!',')',']','}', '\'', '’')
            if (body.getOrNull(match.range.first-1)=='@' && "://" !in raw) continue
            if (raw.startsWith("http://")) flags["http"]=10
            if (Phishing.match(match.value.trimEnd('.',',',';',':','!',')',']','}', '\'', '’'))>0) flags["database"]=100
            val address = raw.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
            if ('@' in address) flags["mask"]=60
            val domain = address.substringAfterLast('@').substringBefore(':').trimEnd('.')
            val host = runCatching { IDN.toASCII(domain) }.getOrDefault("")
            if(Regex("""(paypa[1i]|g[o0]{2}g[1l]e|examp[1l]eb[a4]nk|micr[o0]s[o0]ft)""").containsMatchIn(host) && host.any { it.isDigit() } || "paypai." in host) flags["lookalike"]=35
            when {
                host.isBlank() -> flags["invalid"]=40
                raw.startsWith("upi://") -> flags["payment"]=35
                numeric.matches(host) || host.startsWith("[") -> flags["ip"]=40
                short.containsMatchIn(host) -> flags["short"]=35
                !familiar.containsMatchIn(host) -> flags["unknown"]=30
            }
            if (host.startsWith("xn--") || ".xn--" in host) flags["encoded"]=30
            if (suspicious.containsMatchIn(host)) flags["bait"]=30
        }
        return (words+flags.values.sum()).coerceAtMost(100)
    }
}

class Incoming : BroadcastReceiver() {
    companion object { private val worker = Executors.newSingleThreadExecutor() }
    override fun onReceive(context: Context, intent: Intent) {
        val companionMode = intent.action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION
        if (companionMode) {
            if (context.isHandler() || !context.monitoring()) return
        } else if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION || !context.isHandler()) return
        val pending = goAsync()
        worker.execute {
            try {
                val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                val first = messages.firstOrNull() ?: return@execute
                val body = messages.joinToString("") { it.messageBody.orEmpty() }
                val address = first.originatingAddress.orEmpty()
                if (companionMode) {
                    if (!context.monitoring() || context.isHandler()) return@execute
                    Phishing.load(context)
                    val extra = if(context.historyEnabled() && SmsRisk.unusual(context,address,System.currentTimeMillis(),body)) 15 else 0
                    val score = (SmsRisk.score(body)+extra).coerceAtMost(100)
                    if(context.monitoring()){
                        context.getSharedPreferences("setup",Context.MODE_PRIVATE).edit()
                            .putLong("lastCheck",System.currentTimeMillis()).putInt("lastScore",score).apply()
                        if(score>=30) context.notice(if(score>=60) "Likely scam SMS" else "Check this SMS",
                            "Risk $score/100 · View warning",android.os.SystemClock.elapsedRealtime().toInt(),
                            reviewBody=body,unusual=extra>0)
                    }
                    return@execute
                }
                val sub = intent.getIntExtra("subscription",-1)
                val values = ContentValues().apply {
                    put("address",address); put("body",body); put("date",System.currentTimeMillis())
                    put("date_sent",first.timestampMillis); put("read",0); put("seen",0)
                    if(sub>=0) put("sub_id",sub)
                }
                val saved = runCatching { context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI,values) }.getOrNull()
                Phishing.load(context)
                val extra=if(SmsRisk.unusual(context,address,values.getAsLong("date"),body)) 15 else 0
                val score = (SmsRisk.score(body)+extra).coerceAtMost(100)
                val title = if(score>=60) "Likely scam SMS" else if(score>=30) "Check this SMS" else "New SMS"
                val rowId=saved?.lastPathSegment?.toLongOrNull() ?: -1L
                context.notice(title, if(saved==null) "SMS could not be saved" else "Risk $score/100 · View evidence",if(rowId>=0) rowId.toInt() else address.hashCode(),address,rowId)
            } finally { pending.finish() }
        }
    }
}
