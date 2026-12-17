package com.sleekydz86.idolglow.exchangerate.adapter.graphql

import com.sleekydz86.idolglow.exchangerate.adapter.web.dto.DisplayExchangeRatesResponse
import com.sleekydz86.idolglow.exchangerate.application.DisplayExchangeRateService
import org.springframework.graphql.data.method.annotation.QueryMapping
import org.springframework.stereotype.Controller

@Controller
class DisplayExchangeRateGraphQlController(
    private val displayExchangeRateService: DisplayExchangeRateService,
) {
    @QueryMapping
    fun displayExchangeRates(): DisplayExchangeRatesResponse =
        DisplayExchangeRatesResponse.from(displayExchangeRateService.current())
}
