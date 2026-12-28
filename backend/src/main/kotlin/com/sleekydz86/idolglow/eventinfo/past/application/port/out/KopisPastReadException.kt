package com.sleekydz86.idolglow.eventinfo.past.application.port.out

import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorDetail

class KopisPastReadException(
    val detail: KopisPastErrorDetail,
) : RuntimeException(detail.describe())
