package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastReadException
import io.netty.channel.ChannelOption
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.ExchangeFilterFunction
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import reactor.netty.http.client.HttpClient
import java.time.Duration

object KopisPastWebClient {
    private const val RESPONSE_TIMEOUT_SECONDS: Long = 30
    val RESPONSE_TIMEOUT: Duration = Duration.ofSeconds(RESPONSE_TIMEOUT_SECONDS)
    private const val CONNECT_TIMEOUT_MILLIS: Int = 10_000

    fun create(
        parser: KopisPastResponseParser,
        responseTimeout: Duration,
    ): WebClient {
        val httpClient =
            HttpClient
                .create()
                .disableRetry(true)
                .responseTimeout(responseTimeout)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, CONNECT_TIMEOUT_MILLIS)
        return WebClient
            .builder()
            .clientConnector(ReactorClientHttpConnector(httpClient))
            .filter(ExchangeFilterFunction.ofResponseProcessor { failOnError(it, parser) })
            .build()
    }

    private fun failOnError(
        response: ClientResponse,
        parser: KopisPastResponseParser,
    ): Mono<ClientResponse> {
        val status = response.statusCode()
        if (!status.isError) return Mono.just(response)
        val unreadable = parser.unreadable(status.value())
        return response
            .bodyToMono(String::class.java)
            .map { parser.errorOf(status.value(), it) }
            .defaultIfEmpty(unreadable)
            .onErrorReturn(unreadable)
            .flatMap { Mono.error(KopisPastReadException(it)) }
    }
}
