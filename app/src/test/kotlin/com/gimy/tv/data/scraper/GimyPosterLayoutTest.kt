package com.gimy.tv.data.scraper

import com.gimy.tv.data.scraper.parser.GimyLayout
import com.gimy.tv.data.scraper.parser.GimyParser
import com.gimy.tv.data.scraper.parser.GimyPaths
import com.gimy.tv.domain.model.SourceType
import com.google.common.truth.Truth.assertThat
import org.jsoup.Jsoup
import org.junit.Test

/**
 * gimyai.tw mirrors gimytv.me's catalogue (same ids, verified by opening the same id on both
 * and getting the same title) but ships a different template: a.poster cards instead of
 * a.card__thumb, and route blocks keyed by a data-route-sid attribute instead of encoding
 * the source id in the episode URL.
 *
 * Fixtures trimmed from real pages fetched 2026-09-10.
 */
class GimyPosterLayoutTest {

    private val posterParser = GimyParser(
        SourceType.GIMYTV,
        GimyPaths(list = "/genre", detail = "/detail", episode = "/play"),
        layout = GimyLayout.POSTER,
    )
    private val base = "https://gimyai.tw"

    private val listHtml = """
        <div class="grid">
          <a class="poster" href="/detail/483139.html">
            <span class="poster__thumb">
              <img src="https://imgs.1777cdn.com/upload/vod/a.jpg" alt="早春晴朗">
              <span class="poster__status">24集全</span>
            </span>
            <h3 class="poster__title">早春晴朗</h3>
          </a>
          <a class="poster" href="/detail/100.html">
            <span class="poster__thumb">
              <img src="/upload/vod/b.jpg" alt="電影X">
              <span class="poster__status">HD</span>
            </span>
            <h3 class="poster__title">電影X</h3>
          </a>
        </div>
    """.trimIndent()

    @Suppress("DEPRECATION")
    @Test fun `parses poster cards`() {
        val r = posterParser.parseVodList(Jsoup.parse(listHtml, base), base, page = 1)
        assertThat(r.items).hasSize(2)
        assertThat(r.items[0].id).isEqualTo(483139L)
        assertThat(r.items[0].title).isEqualTo("早春晴朗")
        assertThat(r.items[0].status).isEqualTo("24集全")
        assertThat(r.items[1].coverUrl).isEqualTo("https://gimyai.tw/upload/vod/b.jpg")
    }

    /**
     * 2026-12 起卡片外層從 `<a class="poster">` 換成 `<article class="poster">`，連結移到片名裡。
     * 還照舊找 `a.poster` 的話整頁是 0 筆，而且 HTTP 200、不會有任何錯誤。
     * 片段取自 2026-12-28 的 gimyai.tw/explore/38--------1---.html 同版型頁面。
     */
    private val articleListHtml = """
        <div class="grid">
          <article class="poster">
            <div class="poster__thumb">
              <img src="https://imgs.1777cdn.com/upload/vod/a.webp" srcset="/pic/240/a.webp 240w" alt="新聊齋">
              <span class="poster__status">更新至第30集</span>
            </div>
            <h3 class="poster__title"><a href="/detail/935844.html">新聊齋</a></h3>
            <p class="poster__meta">張淼怡,常華森</p>
          </article>
          <article class="poster">
            <div class="poster__thumb"><img src="/upload/vod/b.webp" alt="心訴"></div>
            <h3 class="poster__title"><a href="/detail/935900.html">心訴</a></h3>
          </article>
        </div>
    """.trimIndent()

    @Suppress("DEPRECATION")
    @Test fun `parses article cards whose link sits inside the title`() {
        val r = posterParser.parseVodList(Jsoup.parse(articleListHtml, base), base, page = 1)
        assertThat(r.items.map { it.id }).containsExactly(935844L, 935900L).inOrder()
        assertThat(r.items[0].title).isEqualTo("新聊齋")
        assertThat(r.items[0].status).isEqualTo("更新至第30集")
        assertThat(r.items[0].coverUrl).isEqualTo("https://imgs.1777cdn.com/upload/vod/a.webp")
        assertThat(r.items[1].coverUrl).isEqualTo("https://gimyai.tw/upload/vod/b.webp")
    }

    /**
     * Real structure: every route lives inside ONE div.block, each as a .route-title followed
     * by its .eps sibling. An earlier fixture gave each route its own block — it passed while
     * the real page yielded a single route with all 93 episodes merged into it.
     */
    private val detailHtml = """
        <html><head><meta property="og:image" content="https://cdn/c.jpg"></head><body>
          <h1>那些你不知道的我</h1>
          <p>導演： 王五 主演： 甲,乙 年代： 2026 類型： 韓劇 狀態： 更新至12集</p>
          <p>這是一段夠長的劇情介紹文字用來通過長度門檻超過五十個字所以多寫一些內容填充長度。</p>
          <div class="block">
            <div class="route-title">藍光線路 ᴴᴰ<span class="hd">HD</span></div>
            <div class="eps episodes-route is-open" data-route-sid="12">
              <a class="ep" href="/play/425737-12-1.html">第01集</a>
              <a class="ep" href="/play/425737-12-2.html">第02集</a>
            </div>
            <div class="route-title">無盡雲</div>
            <div class="eps episodes-route" data-route-sid="3">
              <a class="ep" href="/play/425737-3-1.html">第01集</a>
            </div>
          </div>
        </body></html>
    """.trimIndent()

    @Test fun `parses poster detail routes keyed by data-route-sid`() {
        val d = posterParser.parseVodDetail(Jsoup.parse(detailHtml, base), 425737L, base)
        assertThat(d.vod.title).isEqualTo("那些你不知道的我")
        assertThat(d.episodes).hasSize(2)
        val bluray = d.episodes.first { it.sourceName.startsWith("藍光線路") }
        assertThat(bluray.sourceId).isEqualTo(12)
        assertThat(bluray.episodes).hasSize(2)
        assertThat(bluray.episodes[0].playUrl).isEqualTo("/play/425737-12-1.html")
        assertThat(d.episodes.first { it.sourceName == "無盡雲" }.sourceId).isEqualTo(3)
    }

    /**
     * 綜藝詳情頁的線路名不在集數前面，而是放在另一區的切換按鈕，靠編號對應。
     * 認不得的話整部片會變成沒有線路（2026-12-28 抽到的 12 部綜藝全部如此）。
     */
    @Test fun `reads route names from the switch buttons when episodes have no title`() {
        val html = """
            <html><body><h1>某綜藝</h1>
              <section class="block"><div class="sources route-chips">
                <button type="button" class="source is-active" data-route-switch="6" data-line-name>藍光線路<span class="hd">HD</span></button>
                <button type="button" class="source" data-route-switch="3" data-line-name>優質雲</button>
              </div></section>
              <section class="block"><div class="eps-all">
                <div class="eps episodes-route is-wide active" data-route-sid="6"><a class="ep" href="/play/934608-6-1.html">20261204先導片</a></div>
                <div class="eps episodes-route is-wide" data-route-sid="3">
                  <a class="ep" href="/play/934608-3-1.html">20261204先導片</a>
                  <a class="ep" href="/play/934608-3-2.html">20261208花絮特輯</a>
                </div>
              </div></section>
            </body></html>
        """.trimIndent()
        val lines = posterParser.parseVodDetail(Jsoup.parse(html, base), 934608L, base).episodes
        assertThat(lines.map { it.sourceName to it.sourceId }).containsExactly("優質雲" to 3, "藍光線路" to 6).inOrder()
        assertThat(lines.first().episodes.map { it.title }).containsExactly("20261204先導片", "20261208花絮特輯").inOrder()
    }

    /** 只有一條線路的片，站方整頁都不寫線路名，仍然要能播。 */
    @Test fun `keeps the only route even when the page never names it`() {
        val html = """
            <html><body><h1>天堂執法者第八季</h1>
              <section class="block" data-eps-auto><div class="eps-auto">
                <div class="eps episodes-route is-open" data-route-sid="1">
                  <a class="ep" href="/play/939814-1-1.html">01</a>
                  <a class="ep" href="/play/939814-1-2.html">02</a>
                </div>
              </div></section>
            </body></html>
        """.trimIndent()
        val line = posterParser.parseVodDetail(Jsoup.parse(html, base), 939814L, base).episodes.single()
        assertThat(line.sourceName).isEqualTo("線路1")
        assertThat(line.episodes.map { it.playUrl }).containsExactly("/play/939814-1-1.html", "/play/939814-1-2.html").inOrder()
    }

    /** 「自動模式」區塊會把其中一條線路再列一次，不能因此多出一條沒有名稱的重複線路。 */
    @Test fun `ignores the auto mode copy of a named route`() {
        val html = """
            <html><body><h1>傳世</h1><section class="block" data-eps-auto>
              <div class="eps-auto"><div class="eps" data-route-sid="1"><a class="ep" href="/play/139439-1-1.html">第01集</a></div></div>
              <div class="eps-all">
                <h3 class="route-title">優質雲</h3>
                <div class="eps" data-route-sid="2"><a class="ep" href="/play/139439-2-1.html">01</a></div>
                <h3 class="route-title">墨都雲</h3>
                <div class="eps" data-route-sid="1"><a class="ep" href="/play/139439-1-1.html">第01集</a></div>
              </div>
            </section></body></html>
        """.trimIndent()
        val lines = posterParser.parseVodDetail(Jsoup.parse(html, base), 139439L, base).episodes
        assertThat(lines.map { it.sourceName }).containsExactly("優質雲", "墨都雲").inOrder()
    }

    /**
     * 「藍光線路」給的是 `qsvip-…` 代碼而不是網址，排在前面的話使用者要先等它播放失敗才會換線。
     * 「電光雲」不在穩定度清單裡，用來確認它連沒列名的線路都要讓。
     */
    @Test fun `ranks the undecodable bluray line after every other line`() {
        val html = """
            <html><body><h1>某部劇</h1><div class="block">
              <div class="route-title">藍光線路 ᴴᴰ</div>
              <div class="eps" data-route-sid="12"><a class="ep" href="/play/1-12-1.html">第01集</a></div>
              <div class="route-title">電光雲</div>
              <div class="eps" data-route-sid="5"><a class="ep" href="/play/1-5-1.html">第01集</a></div>
              <div class="route-title">優質雲</div>
              <div class="eps" data-route-sid="3"><a class="ep" href="/play/1-3-1.html">第01集</a></div>
            </div></body></html>
        """.trimIndent()
        val lines = posterParser.parseVodDetail(Jsoup.parse(html, base), 1L, base).episodes
        assertThat(lines.map { it.sourceName }).containsExactly("優質雲", "電光雲", "藍光線路").inOrder()
        // 合併其他來源後會依 linePriority 重排；沒列名的線路是 99，要比它大才會留在最後。
        assertThat(lines.last().linePriority).isGreaterThan(99)
    }

    /**
     * 沒有簡介的片（AI劇 很常見）整頁最長的段落就是頁尾版權聲明，不排除的話會被當成劇情簡介顯示。
     * 頁尾文字取自 2026-12-28 的 gimyai.tw 詳情頁。
     */
    @Test fun `does not use the site footer as synopsis`() {
        val html = """
            <html><body><h1>某部AI劇</h1>
              <div class="desc" data-desc><p>暫無簡介，敬請期待</p></div>
              <footer class="site-footer"><div class="container"><p class="site-footer__copy">&copy; 2026 Gimy 劇迷 — 高清追劇線上看。本站不存儲、不上傳任何視頻文件，所有視頻與圖文均引用自網絡公開的第三方資源，本站僅提供索引。</p></div></footer>
            </body></html>
        """.trimIndent()
        assertThat(posterParser.parseVodDetail(Jsoup.parse(html, base), 1L, base).synopsis).isEmpty()
    }

    /** A card-layout parser must not silently half-read a poster page. */
    @Test fun `card layout yields nothing on a poster page`() {
        val cardParser = GimyParser(
            SourceType.GIMYTV,
            GimyPaths(list = "/type", detail = "/vod", episode = "/ep"),
            layout = GimyLayout.CARD,
        )
        assertThat(cardParser.parseVodList(Jsoup.parse(listHtml, base), base, 1).items).isEmpty()
        assertThat(cardParser.parseVodDetail(Jsoup.parse(detailHtml, base), 425737L, base).episodes).isEmpty()
    }
}
