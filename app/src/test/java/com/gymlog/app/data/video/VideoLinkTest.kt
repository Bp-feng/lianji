package com.gymlog.app.data.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoLinkTest {
    @Test
    fun `youtube links`() {
        assertEquals(VideoRef.YouTube("dQw4w9WgXcQ"), VideoLinks.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(VideoRef.YouTube("dQw4w9WgXcQ", 90), VideoLinks.parse("https://youtu.be/dQw4w9WgXcQ?t=90"))
        assertEquals(VideoRef.YouTube("dQw4w9WgXcQ", 83), VideoLinks.parse("https://m.youtube.com/watch?feature=share&v=dQw4w9WgXcQ&t=1m23s"))
        assertEquals(VideoRef.YouTube("abcdefghijk"), VideoLinks.parse("https://youtube.com/shorts/abcdefghijk?si=xyz"))
        assertEquals(VideoRef.YouTube("abcdefghijk", 5), VideoLinks.parse("https://www.youtube-nocookie.com/embed/abcdefghijk?start=5"))
        assertNull(VideoLinks.parse("https://www.youtube.com/@somechannel"))
        assertNull(VideoLinks.parse("https://www.youtube.com/watch?v=short"))
    }

    @Test
    fun `bilibili links`() {
        assertEquals(VideoRef.Bili("BV14z42187Vd"), VideoLinks.parse("https://www.bilibili.com/video/BV14z42187Vd/"))
        assertEquals(VideoRef.Bili("BV14z42187Vd", 3, 125), VideoLinks.parse("https://m.bilibili.com/video/BV14z42187Vd?p=3&t=125.4"))
        assertEquals(VideoRef.Bili("BV14z42187Vd"), VideoLinks.parse("BV14z42187Vd"))
        assertEquals(VideoRef.BiliShort("https://b23.tv/AbCd123"), VideoLinks.parse("【30分钟全身燃脂】 https://b23.tv/AbCd123"))
        assertNull(VideoLinks.parse("https://space.bilibili.com/12345"))
        assertNull(VideoLinks.parse("随便一段话"))
    }

    @Test
    fun `share text keeps the first video link`() {
        val text = "看看这个 https://example.com/x 还有 https://www.bilibili.com/video/BV14z42187Vd?share_source=copy_web"
        assertEquals(VideoRef.Bili("BV14z42187Vd"), VideoLinks.parse(text))
    }

    @Test
    fun `times`() {
        assertEquals(90, VideoLinks.parseTime("90"))
        assertEquals(3723, VideoLinks.parseTime("1h2m3s"))
        assertEquals(45, VideoLinks.parseTime("45s"))
        assertEquals(0, VideoLinks.parseTime("abc"))
    }

    @Test
    fun `web urls`() {
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=90s", VideoLinks.webUrl(VideoRef.YouTube("dQw4w9WgXcQ", 90)))
        assertEquals("https://www.bilibili.com/video/BV14z42187Vd?p=2&t=30", VideoLinks.webUrl(VideoRef.Bili("BV14z42187Vd", 2, 30)))
        assertEquals("https://www.bilibili.com/video/BV14z42187Vd", VideoLinks.webUrl(VideoRef.Bili("BV14z42187Vd")))
    }

    @Test
    fun `wbi signature matches the community example`() {
        val mixin = BiliWbi.mixinKey("7cd084941338484aae1ad9425b84077c", "4932caff0ff746eab6f01bf08b70ac45")
        assertEquals("ea1db124af3c7062474693fa704f4ff8", mixin)
        assertEquals(
            "foo=114&bar=514&zab=1919810&w_rid=8f6f2b5b3d485fe1886cec6a0be8c5d4&wts=1702204169",
            BiliWbi.sign(linkedMapOf("foo" to "114", "bar" to "514", "zab" to "1919810"), mixin, 1702204169),
        )
        assertEquals("7cd084941338484aae1ad9425b84077c", BiliWbi.keyOf("https://i0.hdslb.com/bfs/wbi/7cd084941338484aae1ad9425b84077c.png"))
    }

    @Test
    fun `wbi encoding is encodeURIComponent`() {
        assertEquals("%E4%BA%94%E4%B8%80%E5%9B%9B", BiliWbi.encode("五一四"))
        assertEquals("one%20one%20four", BiliWbi.encode("one one four"))
    }
}
