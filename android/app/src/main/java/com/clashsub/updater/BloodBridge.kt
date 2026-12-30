package com.clashsub.updater

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SubItem(
    val name: String,
    val url: String,
    val enabled: Boolean = true,
)

data class CrawlerItem(
    val name: String,
    val pageUrl: String,
    val enabled: Boolean = true,
    val maxLinks: Int = 10,
)

object BloodBridge {
    init {
        System.loadLibrary("clash_jni")
    }

    private external fun nativeRunUpdate(configJson: String): String

    fun runUpdate(
        context: Context,
        subs: List<SubItem>,
        crawlers: List<CrawlerItem>,
        clashApiUrl: String,
        clashSecret: String,
        excludeKeywords: List<String>,
    ): JSONObject {
        val outputFile = File(context.filesDir, "clash_config.yaml")
        val cfg = JSONObject().apply {
            put("subscriptions", JSONArray().apply {
                subs.forEach { s ->
                    put(JSONObject().apply {
                        put("name", s.name)
                        put("url", s.url)
                        put("enabled", s.enabled)
                        put("user_agent", "ClashMetaForAndroid/2.11.2")
                    })
                }
            })
            put("crawlers", JSONArray().apply {
                crawlers.forEach { c ->
                    put(JSONObject().apply {
                        put("name", c.name)
                        put("page_url", c.pageUrl)
                        put("enabled", c.enabled)
                        put("max_links", c.maxLinks)
                    })
                }
            })
            put("output_path", outputFile.absolutePath)
            put("clash_api_url", clashApiUrl)
            put("clash_api_secret", clashSecret)
            put("timeout_ms", 12000)
            put("include_keywords", JSONArray())
            put("exclude_keywords", JSONArray(excludeKeywords))
        }

        val raw = nativeRunUpdate(cfg.toString())
        return JSONObject(raw)
    }
}
