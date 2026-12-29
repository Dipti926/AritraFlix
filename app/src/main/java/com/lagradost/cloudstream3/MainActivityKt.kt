@file:JvmName("MainActivityKt")
package com.lagradost.cloudstream3

import com.lagradost.nicehttp.Requests

/**
 * Shared NiceHttp client matching Cloudstream3's top-level `app` property
 * (`Lcom/lagradost/cloudstream3/MainActivityKt;.getApp:()Lcom/lagradost/nicehttp/Requests;`).
 */
val app: Requests by lazy { Requests() }
