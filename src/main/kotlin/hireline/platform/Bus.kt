package hireline.platform

import kotlin.reflect.KClass

class Bus {
    private val commandHandlers = mutableMapOf<KClass<*>, (Any) -> Any?>()
    private val queryHandlers = mutableMapOf<KClass<*>, (Any) -> Any?>()

    fun <C : Any> registerCommand(commandType: KClass<C>, handler: (C) -> Any?) =
        register(commandHandlers, commandType, handler)

    fun <Q : Any> registerQuery(queryType: KClass<Q>, handler: (Q) -> Any?) =
        register(queryHandlers, queryType, handler)

    fun <R> send(command: Any): R = dispatch(commandHandlers, command)

    fun <R> ask(query: Any): R = dispatch(queryHandlers, query)

    private fun <M : Any> register(
        handlers: MutableMap<KClass<*>, (Any) -> Any?>,
        messageType: KClass<M>,
        handler: (M) -> Any?,
    ) {
        require(messageType !in handlers) { "${messageType.qualifiedName} already has a handler" }
        handlers[messageType] = { message -> handler(messageType.java.cast(message)) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <R> dispatch(handlers: Map<KClass<*>, (Any) -> Any?>, message: Any): R {
        val handler =
            handlers[message::class]
                ?: throw IllegalArgumentException("${message::class.qualifiedName} has no handler")
        return handler(message) as R
    }
}
