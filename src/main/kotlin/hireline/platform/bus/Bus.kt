package hireline.platform.bus

import kotlin.reflect.KClass

class Bus {
    private val handlers = mutableMapOf<KClass<*>, (Any) -> Any?>()

    fun <C : Command<R>, R> register(commandType: KClass<C>, handler: CommandHandler<C, R>) =
        add(commandType) { command -> handler.handle(command) }

    fun <Q : Query<R>, R> register(queryType: KClass<Q>, handler: QueryHandler<Q, R>) =
        add(queryType) { query -> handler.handle(query) }

    fun <R> send(command: Command<R>): R = dispatch(command)

    fun <R> ask(query: Query<R>): R = dispatch(query)

    private fun <T : Any> add(requestType: KClass<T>, handle: (T) -> Any?) {
        check(requestType !in handlers) { "${requestType.qualifiedName} already has a handler" }
        handlers[requestType] = { request -> handle(requestType.java.cast(request)) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <R> dispatch(request: Any): R {
        val handle =
            handlers[request::class]
                ?: throw IllegalStateException("${request::class.qualifiedName} has no handler")
        return handle(request) as R
    }
}
