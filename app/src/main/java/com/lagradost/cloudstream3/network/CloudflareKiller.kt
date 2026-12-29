package com.lagradost.cloudstream3.network

import okhttp3.Interceptor
import okhttp3.Response

/** Lightweight pass-through interceptor matching Cloudstream3's `CloudflareKiller` API. */
class CloudflareKiller : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())
}
