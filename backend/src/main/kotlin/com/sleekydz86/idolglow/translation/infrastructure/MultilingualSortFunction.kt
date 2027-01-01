package com.sleekydz86.idolglow.translation.infrastructure

import org.hibernate.boot.model.FunctionContributions
import org.hibernate.boot.model.FunctionContributor
import org.hibernate.dialect.PostgreSQLDialect
import org.hibernate.type.StandardBasicTypes

class MultilingualSortFunction : FunctionContributor {
    override fun contributeFunctions(functionContributions: FunctionContributions) {
        val pattern = if (functionContributions.dialect is PostgreSQLDialect) POSTGRES_PATTERN else DEFAULT_PATTERN
        val stringType =
            functionContributions.typeConfiguration.basicTypeRegistry.resolve(StandardBasicTypes.STRING)
        functionContributions.functionRegistry.registerPattern(NAME, pattern, stringType)
    }

    companion object {
        const val NAME: String = "multilingual_sort"
        private const val POSTGRES_PATTERN = "(?1 collate \"und-x-icu\")"
        private const val DEFAULT_PATTERN = "?1"
    }
}
