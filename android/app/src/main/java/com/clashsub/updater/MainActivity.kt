package com.clashsub.updater

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                ClashUpdaterScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClashUpdaterScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("clash_updater_prefs", Context.MODE_PRIVATE) }

    var subs by remember { mutableStateOf(loadSubs(prefs.getString("subs_json", "[]"))) }
    var crawlers by remember { mutableStateOf(loadCrawlers(prefs.getString("crawlers_json", "[]"))) }
    var clashApiUrl by remember { mutableStateOf(prefs.getString("clash_api_url", "http://127.0.0.1:9090") ?: "http://127.0.0.1:9090") }
    var clashSecret by remember { mutableStateOf(prefs.getString("clash_api_secret", "") ?: "") }
    var autoUpdateEnabled by remember { mutableStateOf(prefs.getBoolean("auto_update", false)) }

    var newSubName by remember { mutableStateOf("") }
    var newSubUrl by remember { mutableStateOf("") }
    var newCrawlUrl by remember { mutableStateOf("") }

    var isUpdating by remember { mutableStateOf(false) }
    var reportText by remember { mutableStateOf("等待更新：添加订阅链接或公开爬取源后点击“爬取并更新”") }

    fun persistAll() {
        val sArr = JSONArray().apply {
            subs.forEach { s ->
                put(JSONObject().apply {
                    put("name", s.name)
                    put("url", s.url)
                    put("enabled", s.enabled)
                })
            }
        }
        val cArr = JSONArray().apply {
            crawlers.forEach { c ->
                put(JSONObject().apply {
                    put("name", c.name)
                    put("pageUrl", c.pageUrl)
                    put("enabled", c.enabled)
                })
            }
        }
        prefs.edit()
            .putString("subs_json", sArr.toString())
            .putString("crawlers_json", cArr.toString())
            .putString("clash_api_url", clashApiUrl)
            .putString("clash_api_secret", clashSecret)
            .putBoolean("auto_update", autoUpdateEnabled)
            .apply()
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Clash 订阅爬取更新器 (Blood)") })
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("运行状态", style = MaterialTheme.typography.titleMedium)
                        Text(reportText, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    persistAll()
                                    isUpdating = true
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            runCatching {
                                                BloodBridge.runUpdate(
                                                    context = context,
                                                    subs = subs,
                                                    crawlers = crawlers,
                                                    clashApiUrl = clashApiUrl,
                                                    clashSecret = clashSecret,
                                                    excludeKeywords = listOf("过期", "官网", "剩余流量"),
                                                )
                                            }
                                        }
                                        isUpdating = false
                                        reportText = res.fold(
                                            onSuccess = { obj ->
                                                if (obj.has("error")) {
                                                    "失败: ${obj.getString("error")}"
                                                } else {
                                                    val filtered = obj.optLong("filtered_nodes", 0)
                                                    val raw = obj.optLong("total_raw_nodes", 0)
                                                    val reloaded = obj.optBoolean("clash_reloaded", false)
                                                    val srcArr = obj.optJSONArray("sources") ?: JSONArray()
                                                    val details = buildString {
                                                        append("更新成功！原始节点 $raw -> 去重过滤后 $filtered 个\n")
                                                        append("Clash 热重载: ${if (reloaded) "已成功" else "未连接或跳过"}\n")
                                                        append("输出路径: ${obj.optString("output_path")}\n")
                                                        for (i in 0 until srcArr.length()) {
                                                            val s = srcArr.getJSONObject(i)
                                                            val sName = s.optString("name")
                                                            val sOk = s.optBoolean("ok", false)
                                                            val sCnt = s.optLong("node_count", 0)
                                                            if (sOk) {
                                                                append("\n• $sName: $sCnt 个节点")
                                                                val ui = s.optJSONObject("user_info")
                                                                if (ui != null) {
                                                                    val usedGb = (ui.optLong("upload_bytes", 0) + ui.optLong("download_bytes", 0)) / (1024.0 * 1024.0 * 1024.0)
                                                                    val totalGb = ui.optLong("total_bytes", 0) / (1024.0 * 1024.0 * 1024.0)
                                                                    append(" (已用 %.2f / %.2f GB)".format(usedGb, totalGb))
                                                                }
                                                            } else {
                                                                append("\n• $sName: 失败 (${s.optString("error_msg")})")
                                                            }
                                                        }
                                                    }
                                                    details
                                                }
                                            },
                                            onFailure = { e -> "调用异常: ${e.message}" }
                                        )
                                    }
                                },
                                enabled = !isUpdating
                            ) {
                                Text(if (isUpdating) "爬取更新中..." else "爬取并更新订阅")
                            }
                            OutlinedButton(onClick = {
                                val file = File(context.filesDir, "clash_config.yaml")
                                if (file.exists()) {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("clash_config", file.readText()))
                                    Toast.makeText(context, "已复制配置 YAML 到剪贴板", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "尚未生成配置文件", Toast.LENGTH_SHORT).show()
                                }
                            }) {
                                Text("复制 YAML")
                            }
                            OutlinedButton(onClick = {
                                val file = File(context.filesDir, "clash_config.yaml")
                                if (!file.exists()) {
                                    Toast.makeText(context, "尚未生成配置文件", Toast.LENGTH_SHORT).show()
                                } else {
                                    val ok = exportYamlToDownloads(context, file.readText())
                                    Toast.makeText(
                                        context,
                                        if (ok) "已导出至 Download/clash_config.yaml" else "导出失败",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }) {
                                Text("导出文件")
                            }
                        }
                    }
                }
            }

            item {
                Text("订阅链接 (${subs.size})", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newSubName,
                        onValueChange = { newSubName = it },
                        label = { Text("名称") },
                        modifier = Modifier.weight(0.35f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newSubUrl,
                        onValueChange = { newSubUrl = it },
                        label = { Text("订阅 URL (https://...)") },
                        modifier = Modifier.weight(0.65f),
                        singleLine = true,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Button(onClick = {
                    if (newSubUrl.isNotBlank()) {
                        val title = newSubName.ifBlank { "订阅-${subs.size + 1}" }
                        subs = subs + SubItem(title, newSubUrl.trim(), true)
                        newSubName = ""
                        newSubUrl = ""
                        persistAll()
                    }
                }) {
                    Text("添加订阅")
                }
            }

            itemsIndexed(subs) { idx, item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(10.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text(item.url, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        Switch(
                            checked = item.enabled,
                            onCheckedChange = { checked ->
                                subs = subs.toMutableList().also { it[idx] = item.copy(enabled = checked) }
                                persistAll()
                            }
                        )
                        TextButton(onClick = {
                            subs = subs.toMutableList().also { it.removeAt(idx) }
                            persistAll()
                        }) { Text("删除") }
                    }
                }
            }

            item {
                Text("公开节点爬取源 (${crawlers.size})", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = newCrawlUrl,
                    onValueChange = { newCrawlUrl = it },
                    label = { Text("聚合页 / GitHub Raw URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = {
                    if (newCrawlUrl.isNotBlank()) {
                        crawlers = crawlers + CrawlerItem("爬虫-${crawlers.size + 1}", newCrawlUrl.trim(), true)
                        newCrawlUrl = ""
                        persistAll()
                    }
                }) {
                    Text("添加爬取源")
                }
            }

            itemsIndexed(crawlers) { idx, item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(10.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text(item.pageUrl, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        Switch(
                            checked = item.enabled,
                            onCheckedChange = { checked ->
                                crawlers = crawlers.toMutableList().also { it[idx] = item.copy(enabled = checked) }
                                persistAll()
                            }
                        )
                        TextButton(onClick = {
                            crawlers = crawlers.toMutableList().also { it.removeAt(idx) }
                            persistAll()
                        }) { Text("删除") }
                    }
                }
            }

            item {
                Text("Clash / Mihomo 控制器与定时", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = clashApiUrl,
                    onValueChange = { clashApiUrl = it; persistAll() },
                    label = { Text("External Controller URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = clashSecret,
                    onValueChange = { clashSecret = it; persistAll() },
                    label = { Text("Controller Secret (可选)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("每 6 小时后台自动更新")
                    Switch(
                        checked = autoUpdateEnabled,
                        onCheckedChange = { enabled ->
                            autoUpdateEnabled = enabled
                            persistAll()
                            val wm = WorkManager.getInstance(context)
                            if (enabled) {
                                val req = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
                                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                                    .build()
                                wm.enqueueUniquePeriodicWork("clash_sub_auto_update", ExistingPeriodicWorkPolicy.UPDATE, req)
                            } else {
                                wm.cancelUniqueWork("clash_sub_auto_update")
                            }
                        }
                    )
                }
            }
        }
    }
}

private fun loadSubs(raw: String?): List<SubItem> {
    val arr = JSONArray(raw ?: "[]")
    return buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            add(SubItem(obj.getString("name"), obj.getString("url"), obj.optBoolean("enabled", true)))
        }
    }
}

private fun loadCrawlers(raw: String?): List<CrawlerItem> {
    val arr = JSONArray(raw ?: "[]")
    return buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            add(CrawlerItem(obj.getString("name"), obj.getString("pageUrl"), obj.optBoolean("enabled", true)))
        }
    }
}

private fun exportYamlToDownloads(context: Context, yamlText: String): Boolean {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "clash_config.yaml")
                put(MediaStore.Downloads.MIME_TYPE, "text/yaml")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { it.write(yamlText.toByteArray()) } ?: return false
            true
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            File(dir, "clash_config.yaml").writeText(yamlText)
            true
        }
    }.getOrDefault(false)
}
