package fr.free.nrw.commons

import okhttp3.logging.HttpLoggingInterceptor
import timber.log.Timber

private const val HTTP_LOG_TAG = "OkHttp"

/**
 * Builds a logging interceptor that writes every line to Timber at DEBUG priority.
 *
 * The request line includes the method and the full URL, query parameters included,
 * and is written before the request is made.
 */
fun timberLoggingInterceptor(level: HttpLoggingInterceptor.Level): HttpLoggingInterceptor =
    HttpLoggingInterceptor { message ->
        Timber.tag(HTTP_LOG_TAG).d(message)
    }.apply { this.level = level }
        .redactSensitiveHeaders()

/**
 * Hides credential-bearing headers in the interceptor's log output.
 */
fun HttpLoggingInterceptor.redactSensitiveHeaders(): HttpLoggingInterceptor =
    apply {
        redactHeader("Authorization")
        redactHeader("Cookie")
        redactHeader("Set-Cookie")
    }
