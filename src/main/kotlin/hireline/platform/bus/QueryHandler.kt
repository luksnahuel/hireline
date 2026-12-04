package hireline.platform.bus

fun interface QueryHandler<Q : Query<R>, R> {
    fun handle(query: Q): R
}
