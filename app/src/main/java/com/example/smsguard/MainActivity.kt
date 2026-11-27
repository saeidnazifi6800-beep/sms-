package com.example.smsguard

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize()) { App() }
                }
            }
        }
    }
}

private fun isDefault(ctx: Context) = Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName

private fun readInbox(ctx: Context): List<Triple<String, String, Long>> = try {
    val out = mutableListOf<Triple<String, String, Long>>()
    ctx.contentResolver.query(
        Telephony.Sms.Inbox.CONTENT_URI,
        arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
        null, null, "date DESC"
    )?.use { c ->
        while (c.moveToNext() && out.size < 100)
            out += Triple(c.getString(0) ?: "", c.getString(1) ?: "", c.getLong(2))
    }
    out
} catch (e: SecurityException) { emptyList() }

@Composable
fun App() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var tab by remember { mutableIntStateOf(0) }
    var rules by remember { mutableStateOf(store.rules()) }
    var blocked by remember { mutableStateOf(store.blocked()) }
    var inbox by remember { mutableStateOf(readInbox(ctx)) }
    var def by remember { mutableStateOf(isDefault(ctx)) }

    fun refresh() {
        rules = store.rules(); blocked = store.blocked()
        inbox = readInbox(ctx); def = isDefault(ctx)
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }

    LaunchedEffect(Unit) {
        val p = mutableListOf(Manifest.permission.READ_SMS)
        if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
        permLauncher.launch(p.toTypedArray())
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (!def) {
            Card(Modifier.padding(12.dp).fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("برای فیلتر کردن، این برنامه باید برنامه پیش‌فرض پیامک باشد.")
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        val i = if (Build.VERSION.SDK_INT >= 29)
                            ctx.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_SMS)
                        else Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                            .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, ctx.packageName)
                        roleLauncher.launch(i)
                    }) { Text("تنظیم به‌عنوان پیش‌فرض") }
                }
            }
        }
        TabRow(selectedTabIndex = tab) {
            listOf("قوانین", "مسدودشده (${blocked.size})", "صندوق ورودی").forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i; refresh() }, text = { Text(t) })
            }
        }
        when (tab) {
            0 -> RulesTab(rules) { rules = it; store.saveRules(it) }
            1 -> MessageList(blocked.map { Triple(it.sender, it.body, it.time) },
                "پیامک مسدودشده‌ای وجود ندارد", "پاک‌کردن لیست") { store.clearBlocked(); refresh() }
            else -> MessageList(inbox, "صندوق خالی است (یا اجازهٔ خواندن داده نشده)", null, null)
        }
    }
}

@Composable
fun RulesTab(rules: List<Rule>, onChange: (List<Rule>) -> Unit) {
    var type by remember { mutableStateOf(RuleType.PREFIX) }
    var value by remember { mutableStateOf("") }
    Column(Modifier.padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RuleType.values().forEach {
                FilterChip(selected = type == it, onClick = { type = it }, label = { Text(it.label, maxLines = 1) })
            }
        }
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value, { value = it }, Modifier.weight(1f), singleLine = true,
                label = { Text("مقدار (مثلاً 3000 یا لغو 11)") })
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                val v = value.trim()
                if (v.isNotEmpty() && rules.none { it.type == type && it.value == v }) onChange(rules + Rule(type, v))
                value = ""
            }) { Text("افزودن") }
        }
        LazyColumn {
            items(rules) { r ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.value, style = MaterialTheme.typography.bodyLarge)
                        Text(r.type.label, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onChange(rules - r) }) { Text("حذف") }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun MessageList(items: List<Triple<String, String, Long>>, empty: String, actionLabel: String?, action: (() -> Unit)?) {
    val fmt = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US) }
    Column(Modifier.padding(12.dp)) {
        if (actionLabel != null && items.isNotEmpty()) TextButton(onClick = { action?.invoke() }) { Text(actionLabel) }
        if (items.isEmpty()) Text(empty)
        LazyColumn {
            items(items) { (s, b, t) ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text("$s  •  ${fmt.format(Date(t))}", style = MaterialTheme.typography.labelMedium)
                    Text(b)
                }
                HorizontalDivider()
            }
        }
    }
}
