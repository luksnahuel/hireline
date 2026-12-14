package hireline.testsupport.testing

import ch.qos.logback.classic.Level as LogbackLevel
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.IThrowableProxy
import ch.qos.logback.core.read.ListAppender
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.reflect.KClass
import org.slf4j.LoggerFactory
import org.slf4j.event.Level

class LogCapture(target: KClass<*>) : AutoCloseable {
    private val logger = LoggerFactory.getLogger(target.java) as Logger
    private val appender = ThreadSafeListAppender()

    init {
        appender.start()
        logger.addAppender(appender)
    }

    val events: List<Event>
        get() = appender.list.map(::toEvent)

    override fun close() {
        logger.detachAppender(appender)
        appender.stop()
    }

    private fun toEvent(raw: ILoggingEvent): Event =
        Event(
            level = toSlf4jLevel(raw.level),
            message = raw.formattedMessage,
            throwable = raw.throwableProxy?.let(::toThrowable),
        )

    private fun toSlf4jLevel(level: LogbackLevel): Level =
        when (level.toInt()) {
            LogbackLevel.ERROR_INT -> Level.ERROR
            LogbackLevel.WARN_INT -> Level.WARN
            LogbackLevel.INFO_INT -> Level.INFO
            LogbackLevel.DEBUG_INT -> Level.DEBUG
            else -> Level.TRACE
        }

    private fun toThrowable(proxy: IThrowableProxy): LoggedThrowable =
        LoggedThrowable(
            className = proxy.className,
            message = proxy.message,
            cause = proxy.cause?.let(::toThrowable),
        )

    data class Event(
        val level: Level,
        val message: String,
        val throwable: LoggedThrowable? = null,
    )

    data class LoggedThrowable(
        val className: String,
        val message: String?,
        val cause: LoggedThrowable? = null,
    )

    private class ThreadSafeListAppender : ListAppender<ILoggingEvent>() {
        init {
            list = CopyOnWriteArrayList()
        }
    }

    companion object {
        fun <T> capture(target: KClass<*>, block: () -> T): Pair<T, List<Event>> =
            LogCapture(target).use { capture -> block() to capture.events }
    }
}
