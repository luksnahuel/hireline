package hireline.testsupport

abstract class PersistentBuilder<T>(private val persist: ((T) -> Unit)? = null) {
    private val afterBuild = mutableListOf<(T) -> Unit>()

    protected abstract fun create(): T

    fun build(): T {
        val value = create()
        persist?.invoke(value)
        afterBuild.forEach { it(value) }
        return value
    }

    protected fun <C, B : PersistentBuilder<C>> child(
        createChild: (T) -> B,
        configure: B.() -> Unit = {},
    ) {
        afterBuild += { parent ->
            val childBuilder = createChild(parent)
            childBuilder.configure()
            childBuilder.build()
        }
    }
}
