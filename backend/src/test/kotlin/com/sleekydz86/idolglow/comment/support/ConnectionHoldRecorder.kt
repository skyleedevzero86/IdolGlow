package com.sleekydz86.idolglow.comment.support

import com.sleekydz86.idolglow.comment.application.event.ContentCommentCreatedEvent
import com.zaxxer.hikari.HikariDataSource
import org.springframework.beans.factory.config.BeanPostProcessor
import org.springframework.context.event.EventListener
import org.springframework.jdbc.datasource.DelegatingDataSource
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.sql.Connection
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

data class ConnectionHold(
    val heldTogether: Int,
    val holdNanos: Long,
)

data class ConnectionWait(
    val waitNanos: Long,
    val acquired: Boolean,
)

data class PublishMoment(
    val transactionActive: Boolean,
    val heldConnections: Int,
)

class ConnectionHoldRecorder : BeanPostProcessor {
    val holds = ConcurrentLinkedQueue<ConnectionHold>()
    val waits = ConcurrentLinkedQueue<ConnectionWait>()
    val publishes = ConcurrentLinkedQueue<PublishMoment>()
    private val held = ThreadLocal.withInitial { 0 }

    fun reset() {
        holds.clear()
        waits.clear()
        publishes.clear()
    }

    override fun postProcessAfterInitialization(
        bean: Any,
        beanName: String,
    ): Any {
        if (bean !is HikariDataSource) return bean
        bean.maximumPoolSize = POOL_SIZE
        return RecordingDataSource(bean)
    }

    @EventListener
    fun onPublish(event: ContentCommentCreatedEvent) {
        check(event.commentId > 0)
        publishes += PublishMoment(TransactionSynchronizationManager.isActualTransactionActive(), held.get())
    }

    private inner class RecordingDataSource(
        target: HikariDataSource,
    ) : DelegatingDataSource(target) {
        override fun getConnection(): Connection {
            if (!Thread.currentThread().name.startsWith(WRITER_PREFIX)) return super.getConnection()
            val connection = waited { super.getConnection() }
            held.set(held.get() + 1)
            return recorded(connection, held.get())
        }
    }

    private fun waited(acquire: () -> Connection): Connection {
        val asked = System.nanoTime()
        var acquired = false
        try {
            return acquire().also { acquired = true }
        } finally {
            waits += ConnectionWait(System.nanoTime() - asked, acquired)
        }
    }

    private fun recorded(
        connection: Connection,
        heldTogether: Int,
    ): Connection {
        val acquired = System.nanoTime()
        val closed = AtomicBoolean()
        return Proxy.newProxyInstance(
            Connection::class.java.classLoader,
            arrayOf(Connection::class.java),
        ) { _, method, args ->
            try {
                method.invoke(connection, *args.orEmpty())
            } catch (failure: InvocationTargetException) {
                throw failure.targetException
            } finally {
                if (method.name == "close" && closed.compareAndSet(false, true)) {
                    held.set(held.get() - 1)
                    holds += ConnectionHold(heldTogether, System.nanoTime() - acquired)
                }
            }
        } as Connection
    }

    companion object {
        const val WRITER_PREFIX = "comment-writer-"
        const val POOL_SIZE = 10
    }
}
