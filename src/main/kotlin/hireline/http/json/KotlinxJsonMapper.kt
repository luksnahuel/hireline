package hireline.http.json

import io.javalin.json.JsonMapper
import java.lang.reflect.Type
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

object KotlinxJsonMapper : JsonMapper {
    override fun toJsonString(obj: Any, type: Type): String {
        if (obj is List<*> && type is Class<*>) {
            return encodeList(obj)
        }
        return Json.encodeToString(serializer(type), obj)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> fromJsonString(json: String, targetType: Type): T =
        Json.decodeFromString(serializer(targetType), json) as T

    private fun encodeList(items: List<*>): String =
        items.joinToString(separator = ",", prefix = "[", postfix = "]") { item ->
            if (item == null) "null" else toJsonString(item, item.javaClass)
        }
}
