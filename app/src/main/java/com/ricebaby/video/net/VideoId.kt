package com.ricebaby.video.net

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 站点可返回字符串或数字。取实际值，避免转义符进入详情请求和收藏主键。 */
internal fun JsonElement?.videoId(): String {
    val value = this as? JsonPrimitive ?: return ""
    val id = value.contentOrNull ?: return ""
    if (!value.isString && id.toLongOrNull() == null) return ""
    return id
}
