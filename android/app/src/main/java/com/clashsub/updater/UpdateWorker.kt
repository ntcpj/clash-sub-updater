package com.clashsub.updater

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

class UpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = applicationContext.getSharedPreferences("clash_updater_prefs", Context.MODE_PRIVATE)
            val subsJson = runCatching { JSONArray(prefs.getString("subs_json", "[]") ?: "[]") }.getOrDefault(JSONArray())
            val crawlersJson = runCatching { JSONArray(prefs.getString("crawlers_json", "[]") ?: "[]") }.getOrDefault(JSONArray())
            val apiUrl = prefs.getString("clash_api_url", "http://127.0.0.1:9090") ?: ""
            val apiSecret = prefs.getString("clash_api_secret", "") ?: ""

            val subs = buildList {
                for (i in 0 until subsJson.length()) {
                    val obj = subsJson.optJSONObject(i) ?: continue
                    val name = obj.optString("name")
                    val url = obj.optString("url")
                    if (url.isNotBlank()) {
                        add(SubItem(name, url, obj.optBoolean("enabled", true)))
                    }
                }
            }
            val crawlers = buildList {
                for (i in 0 until crawlersJson.length()) {
                    val obj = crawlersJson.optJSONObject(i) ?: continue
                    val name = obj.optString("name")
                    val pageUrl = obj.optString("pageUrl")
                    if (pageUrl.isNotBlank()) {
                        add(CrawlerItem(name, pageUrl, obj.optBoolean("enabled", true)))
                    }
                }
            }

            val report = BloodBridge.runUpdate(
                context = applicationContext,
                subs = subs,
                crawlers = crawlers,
                clashApiUrl = apiUrl,
                clashSecret = apiSecret,
                excludeKeywords = listOf("过期", "官网", "剩余流量"),
            )
            if (report.has("error")) Result.retry() else Result.success()
        }.getOrElse { Result.retry() }
    }
}
