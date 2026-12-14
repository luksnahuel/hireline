package hireline.testsupport.fixtures

import java.util.concurrent.atomic.AtomicInteger

class TestExamples<T>(private vararg val values: T) {
    private val index = AtomicInteger(0)

    init {
        require(values.isNotEmpty()) { "TestExamples requires at least one value" }
    }

    fun one(): T = values[Math.floorMod(index.getAndIncrement(), values.size)]
}
