package ru.procoins.reborn.data.remote

import org.json.JSONArray
import org.json.JSONObject

/** Объекты массива: не-объекты пропускаются — общий обход ответов сервера. */
internal fun JSONArray.optObjects(): List<JSONObject> =
    (0 until length()).mapNotNull { index -> optJSONObject(index) }
