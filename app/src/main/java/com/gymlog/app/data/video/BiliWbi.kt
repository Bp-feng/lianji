package com.gymlog.app.data.video

import java.security.MessageDigest

/**
 * B站's "WBI" signature, which its web API asks for on most read endpoints (the stream URLs among
 * them). Two keys from the nav endpoint, changed daily, are shuffled into a mixin key; the signature
 * is the MD5 of the sorted, encoded query followed by that key. Worked out by the community
 * (bilibili-API-collect, docs/misc/sign/wbi.md); the tests use that page's example.
 */
object BiliWbi {
    private val TAB = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49,
        33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40,
        61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11,
        36, 20, 34, 44, 52,
    )

    /** The file name, without extension, of nav's `wbi_img.img_url` or `sub_url`. */
    fun keyOf(url: String): String = url.substringAfterLast('/').substringBefore('.')

    fun mixinKey(imgKey: String, subKey: String): String {
        val raw = imgKey + subKey
        return TAB.map { raw[it] }.joinToString("").take(32)
    }

    /** [params] plus `wts` and `w_rid`, as a query string. */
    fun sign(params: Map<String, String>, mixinKey: String, wts: Long): String {
        val withTime = params + ("wts" to wts.toString())
        val sorted = withTime.toSortedMap().entries.joinToString("&") { (k, v) ->
            encode(k) + "=" + encode(v.filterNot { it in "!'()*" })
        }
        val wRid = md5(sorted + mixinKey)
        return params.entries.joinToString("&") { (k, v) -> encode(k) + "=" + encode(v) } +
            "&w_rid=$wRid&wts=$wts"
    }

    /** JavaScript's encodeURIComponent: upper-case hex, and a space is %20. */
    fun encode(s: String): String = buildString {
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xff
            if (c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c.toChar() in "-_.!~*'()") {
                append(c.toChar())
            } else {
                append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
            }
        }
    }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
