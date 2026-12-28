package com.gimy.tv.data.scraper

import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test

/**
 * 2026-12 起 MovieFFM 的 videourls 不再給明文網址，而是 base64。沒解碼就交給播放器的話，
 * 線路清單看起來一切正常，但每一條都播不出來。
 * 編碼字串取自 2026-12-28 的線上頁面。
 */
class MovieffmStreamUrlTest {

    private fun entry(url: String) = JSONObject().put("url", url)

    /** 電影頁：先 percent-encode 再 base64（站方用 decodeURIComponent(atob(raw)) 還原）。 */
    @Test fun `decodes the movie page form`() {
        val raw = "aHR0cHMlM0ElMkYlMkZjZG4ueXp6eXZpcC0yOS5jb20lMkYyMDI1MDgwMSUyRjQ2MV8wMzUzYWI0YyUyRmluZGV4Lm0zdTg="
        assertThat(ffmStreamUrl(entry(raw))).isEqualTo("https://cdn.yzzyvip-29.com/20250801/461_0353ab4c/index.m3u8")
    }

    /** 影集頁：只有 base64（站方用 atob(str) 還原）。 */
    @Test fun `decodes the drama page form`() {
        val raw = "aHR0cHM6Ly92MS5nZ2hoaWouY29tL3dqdjEvMjAyNjEyLzIzLzl3WEZKQ0RkOUs5NS92aWRlby9pbmRleC5tM3U4"
        assertThat(ffmStreamUrl(entry(raw))).isEqualTo("https://v1.gghhij.com/wjv1/202612/23/9wXFJCDd9K95/video/index.m3u8")
    }

    /** 站方若改回明文，或個別線路沒編碼，不能反而被解壞。 */
    @Test fun `leaves a plain url untouched`() {
        assertThat(ffmStreamUrl(entry("https:\\/\\/a.com\\/x%20y.m3u8"))).isEqualTo("https://a.com/x%20y.m3u8")
    }

    /** 影集頁只有一層 base64，解出來的 %20 與 + 都是網址自己的內容，再多解一次會變成空白。 */
    @Test fun `does not percent decode a url that was only base64 encoded`() {
        val url = "https://a.com/x%20y/i.m3u8?sign=a+b"
        val raw = java.util.Base64.getEncoder().encodeToString(url.toByteArray())
        assertThat(ffmStreamUrl(entry(raw))).isEqualTo(url)
    }

    /** 解不開的字串原樣交出去，由播放失敗自動換線處理，不能讓整部片的線路清單一起消失。 */
    @Test fun `returns undecodable input as is`() {
        assertThat(ffmStreamUrl(entry("qsvip-@@@"))).isEqualTo("qsvip-@@@")
        assertThat(ffmStreamUrl(JSONObject())).isEmpty()
    }
}
