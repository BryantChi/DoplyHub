package com.gimy.tv.data.scraper

import org.json.JSONObject
import java.net.URLDecoder
import java.util.Base64

/**
 * 從 `videourls` 的一筆資料取出播放網址。
 *
 * 2026-12 起站方不再給明文，而是 base64，而且兩種頁面的編法不同：電影頁多包了一層
 * percent-encoding（解出來是 `https%3A%2F%2F…`），影集頁沒有。所以要看解出來的開頭
 * 決定要不要再解一次——一律多解的話，網址裡原本的 %20 會被還原成空白而失效。
 *
 * 解不開就原樣回傳：那條線路會播放失敗並自動換線，不會拖累整部片的線路清單。
 */
internal fun ffmStreamUrl(entry: JSONObject): String {
    val raw = entry.optString("url", "").replace("\\/", "/").trim()
    if (raw.isEmpty() || raw.startsWith("http")) return raw
    return runCatching {
        val decoded = String(Base64.getDecoder().decode(raw), Charsets.UTF_8)
        if (decoded.startsWith("http%3A", ignoreCase = true) || decoded.startsWith("https%3A", ignoreCase = true)) {
            URLDecoder.decode(decoded, "UTF-8")
        } else {
            decoded
        }
    }.getOrNull()?.takeIf { it.startsWith("http") } ?: raw
}
