package com.novabeat.music.core.model

/**
 * 用户自行导入的公开音源配置。
 *
 * 应用不内置任何未经验证的第三方接口；所有在线音源都由用户给出地址与字段映射，
 * 请求由本机直接发出，可用性与合规性由服务方决定。
 */
data class CustomSource(
    val id: String,
    val name: String,
    /** 搜索地址，用 {query} 占位关键词。 */
    val search: String,
    /** 取流地址，可选，用 {id} 占位；为空时要求搜索结果直接给出 url 字段。 */
    val resolve: String = "",
    /** JSON 数组路径，点分隔，如 data.list；空表示根数组。 */
    val list: String = "",
    val fieldId: String = "id",
    val fieldTitle: String = "name",
    val fieldArtist: String = "singer",
    val fieldCover: String = "pic",
    val fieldUrl: String = "music",
    val referer: String = "",
) {
    fun toJson(): String = org.json.JSONObject().apply {
        put("id", id); put("name", name); put("search", search); put("resolve", resolve)
        put("list", list)
        put("fields", org.json.JSONObject().apply {
            put("id", fieldId); put("title", fieldTitle); put("artist", fieldArtist)
            put("cover", fieldCover); put("url", fieldUrl)
        })
        put("referer", referer)
    }.toString()

    companion object {
        fun fromJson(raw: String): CustomSource? = runCatching {
            val o = org.json.JSONObject(raw)
            val f = o.optJSONObject("fields") ?: org.json.JSONObject()
            val search = o.optString("search", o.optString("searchUrl")).trim()
            if (search.isBlank()) return@runCatching null
            CustomSource(
                id = o.optString("id").ifBlank { "cs_" + System.currentTimeMillis().toString() },
                name = o.optString("name").ifBlank { "自定义音源" },
                search = search,
                resolve = o.optString("resolve", o.optString("resolveUrl")),
                list = o.optString("list", o.optString("listPath")),
                fieldId = f.optString("id", "id"),
                fieldTitle = f.optString("title", "name"),
                fieldArtist = f.optString("artist", "singer"),
                fieldCover = f.optString("cover", "pic"),
                fieldUrl = f.optString("url", "music"),
                referer = o.optString("referer"),
            )
        }.getOrNull()
    }
}
