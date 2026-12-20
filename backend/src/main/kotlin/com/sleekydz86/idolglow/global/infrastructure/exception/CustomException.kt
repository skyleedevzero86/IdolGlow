package com.sleekydz86.idolglow.global.infrastructure.exception

open class CustomException(
    private val customExceptionType: CustomExceptionType,
    val detail: String? = null,
    cause: Throwable? = null,
) : RuntimeException(
        listOfNotNull("[${customExceptionType.errorCode}]: ${customExceptionType.message}", detail).joinToString(" "),
    ) {
    init {
        if (cause != null) initCause(cause)
    }

    fun getExceptionType(): CustomExceptionType = customExceptionType
}
