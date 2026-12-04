package hireline.webapi

import io.javalin.json.JsonMapper
import java.lang.reflect.Type
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

object KotlinxJsonMapper : JsonMapper {
    override fun toJsonString(obj: Any, type: Type): String =
        Json.encodeToString(serializer(type), obj)

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> fromJsonString(json: String, targetType: Type): T =
        Json.decodeFromString(serializer(targetType), json) as T
}
