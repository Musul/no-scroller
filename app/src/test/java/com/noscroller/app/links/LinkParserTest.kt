package com.noscroller.app.links

import com.noscroller.app.data.SocialNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkParserTest {
    @Test
    fun normalizesBareSocialUrlAndDropsTracking() {
        val url = LinkParser.normalize(
            "www.tiktok.com/@someone/video/7412345678901234567?is_from_webapp=1&sender_device=pc",
        )
        assertEquals("https://www.tiktok.com/@someone/video/7412345678901234567", url)
    }

    @Test
    fun extractsUrlFromWhatsAppTextWithPunctuation() {
        val url = LinkParser.extractUrl(
            "Mira esto https://www.instagram.com/reel/AbC_123/?igsh=xyz, está buenísimo",
        )
        assertEquals("https://www.instagram.com/reel/AbC_123/", url)
    }

    @Test
    fun recognizesSinglePosts() {
        assertTrue(LinkParser.isSinglePost("https://x.com/user/status/123456789"))
        assertTrue(LinkParser.isSinglePost("https://www.tiktok.com/@user/video/7412345678901234567"))
        assertTrue(LinkParser.isSinglePost("https://www.instagram.com/reel/AbC_123/"))
        assertTrue(LinkParser.isSinglePost("https://www.facebook.com/reel/123456789"))
        assertTrue(LinkParser.isSinglePost("https://www.facebook.com/photo/?fbid=123456789&set=a.1"))
        assertTrue(LinkParser.isSinglePost("https://www.facebook.com/share/p/AbC123/"))
        assertTrue(LinkParser.isSinglePost("https://www.tiktok.com/@user/photo/7412345678901234567"))
        assertTrue(LinkParser.isSinglePost("https://fb.watch/abc123/"))
    }

    @Test
    fun rejectsProfilesStoriesAndFeeds() {
        assertFalse(LinkParser.isSinglePost("https://x.com/user"))
        assertFalse(LinkParser.isSinglePost("https://www.instagram.com/stories/user/123/"))
        assertFalse(LinkParser.isSinglePost("https://www.instagram.com/somebody/"))
        assertFalse(LinkParser.isSinglePost("https://www.tiktok.com/@user"))
        assertFalse(LinkParser.isSinglePost("https://www.facebook.com/somebody"))
    }

    @Test
    fun detectsNetworks() {
        assertEquals(SocialNetwork.X, LinkParser.networkFor("https://t.co/abc"))
        assertEquals(SocialNetwork.TIKTOK, LinkParser.networkFor("https://vm.tiktok.com/abc"))
        assertEquals(SocialNetwork.INSTAGRAM, LinkParser.networkFor("https://ig.me/abc"))
        assertEquals(SocialNetwork.FACEBOOK, LinkParser.networkFor("https://fb.watch/abc"))
    }

    @Test
    fun directMediaIsRecognized() {
        assertTrue(LinkParser.isDirectMedia("https://example.com/video.mp4?token=1"))
        assertTrue(LinkParser.isDirectMedia("https://example.com/live.m3u8"))
        assertFalse(LinkParser.isDirectMedia("https://example.com/page"))
    }
}
