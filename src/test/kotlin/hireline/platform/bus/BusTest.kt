package hireline.platform.bus

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class BusTest {
    @Test
    fun `sending a registered command dispatches to its handler and returns the result`() {
        val bus = Bus()
        bus.register(RenameTopic::class) { command -> "renamed:${command.title}" }

        val result = bus.send(RenameTopic("Backend Hiring"))

        assertEquals("renamed:Backend Hiring", result)
        assertTrue(bus.hasHandlerFor(RenameTopic::class))
        assertFalse(bus.hasHandlerFor(FindTopic::class))
    }

    @Test
    fun `asking a registered query dispatches to its handler and returns the result`() {
        val bus = Bus()
        bus.register(FindTopic::class) { query -> "topic:${query.id}" }

        val result = bus.ask(FindTopic("42"))

        assertEquals("topic:42", result)
    }

    @Test
    fun `registering a second handler for the same request type fails`() {
        val bus = Bus()
        bus.register(RenameTopic::class) { "first" }

        assertThrows<IllegalStateException> { bus.register(RenameTopic::class) { "second" } }
    }

    @Test
    fun `sending an unregistered command fails`() {
        val bus = Bus()

        assertThrows<IllegalStateException> { bus.send(RenameTopic("Backend Hiring")) }
    }

    @Test
    fun `asking an unregistered query fails`() {
        val bus = Bus()

        assertThrows<IllegalStateException> { bus.ask(FindTopic("42")) }
    }

    @Test
    fun `an exception thrown by a handler propagates unchanged`() {
        val bus = Bus()
        val failure = IllegalArgumentException("downstream failure")
        bus.register(RenameTopic::class) { throw failure }

        val thrown =
            assertThrows<IllegalArgumentException> { bus.send(RenameTopic("Backend Hiring")) }

        assertSame(failure, thrown)
    }

    private data class RenameTopic(val title: String) : Command<String>

    private data class FindTopic(val id: String) : Query<String>
}
