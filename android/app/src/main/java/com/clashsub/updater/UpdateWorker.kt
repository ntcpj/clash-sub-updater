package com.clashsub.updater

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.json.JSONArray

class UpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("clash_updater_prefs", Context.MODE_PRIVATE)
        val subsJson = JSONArray(prefs.getString("subs_json", "[]") ?: "[]")
        val crawlersJson = JSONArray(prefs.getString("crawlers_json", "[]") ?: "[]")
        val apiUrl = prefs.getString("clash_api_url", "http://127.0.0.1:9090") ?: ""
        val apiSecret = prefs.getString("clash_api_secret", "") ?: ""

        val subs = buildList {
            for (i in 0 until subsJson.length()) {
                val obj = subsJson.getJSONObject(i)
                add(SubItem(obj.getString("name"), obj.getString("url"), obj.optBoolean("enabled", true)))
            }
        }
        val crawlers = buildList {
            for (i in 0 until crawlersJson.length()) {
                val obj = crawlersJson.getJSONObject(i)
                add(CrawlerItem(obj.getString("name"), obj.getString("pageUrl"), obj.optBoolean("enabled", true)))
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
        return if (report.has("error")) Result.retry() else Result.success()
    }
}
