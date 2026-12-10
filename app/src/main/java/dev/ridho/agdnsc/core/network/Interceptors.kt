package dev.ridho.agdnsc.core.network

import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(private val authState: AuthState) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val key = authState.apiKey
        val request = chain.request().newBuilder().apply {
            if (!key.isNullOrBlank()) header("Authorization", "ApiKey $key")
        }.build()
        return chain.proceed(request)
    }
}

class AccountInterceptor(private val authState: AuthState) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val accountId = authState.accountId
        val request = chain.request().newBuilder().apply {
            if (accountId != null) header("X-Account-Id", accountId.toString())
        }.build()
        return chain.proceed(request)
    }
}

class LocaleInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val locale = java.util.Locale.getDefault()
        val tag = locale.toLanguageTag()
        val request = chain.request().newBuilder()
            .header("Accept-Language", "$tag,en;q=0.8")
            .header("Accept", "application/json")
            .build()
        return chain.proceed(request)
    }
}
