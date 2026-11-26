package com.github.kostyasha.yabuild.logging

import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.ConsoleAppender

/** Route engine diagnostics through the same display lock while a CLI build is active. */
class BuildConsoleAppender : ConsoleAppender<ILoggingEvent>() {
    override fun append(event: ILoggingEvent) {
        val logger = scope.get()?.logger
        if (logger == null) {
            super.append(event)
        } else {
            val line = encoder.encode(event).toString(Charsets.UTF_8).removeSuffix("\n").removeSuffix("\r")
            logger.emit(BuildEvent.Message(null, line))
        }
    }

    companion object {
        private class Scope(@Volatile var logger: BuildLogger?)
        private val scope = InheritableThreadLocal<Scope>()

        @JvmStatic
        fun bind(logger: BuildLogger): AutoCloseable {
            val parent = scope.get()
            val current = Scope(logger)
            scope.set(current)
            return AutoCloseable {
                current.logger = null
                if (parent == null) scope.remove() else scope.set(parent)
            }
        }
    }
}
