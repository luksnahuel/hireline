package hireline.testsupport.fixtures

@ScenarioDsl
abstract class PersistentBuilder<T>(protected val repositories: RepositoryProvider? = null) {
    private val afterBuild = mutableListOf<(T) -> Unit>()

    fun build(): T {
        val value = doBuild()
        if (repositories != null) {
            doSave(value)
        }
        afterBuild.forEach { it(value) }
        return value
    }

    protected abstract fun doBuild(): T

    protected abstract fun doSave(value: T)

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
