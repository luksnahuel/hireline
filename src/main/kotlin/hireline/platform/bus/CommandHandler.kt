package hireline.platform.bus

fun interface CommandHandler<C : Command<R>, R> {
    fun handle(command: C): R
}
