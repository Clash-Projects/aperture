package com.aperture.app.data.extension

import com.aperture.app.data.logging.AppLogger
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageData
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.Continuation

/**
 * Execution strategy chosen by [CloudStreamHomePageExecutor].
 */
enum class HomePageStrategy {
    PRIMARY_DECLARED_PAGES,
    FALLBACK_SINGLE_HOME_REQUEST,
    FALLBACK_REFLECTIVE_DISPATCH,
    SKIPPED_UNSUPPORTED,
}

/**
 * Classifies homepage failures separately from dependency/runtime failures so logs
 * and callers never confuse an unimplemented homepage with a broken extension.
 */
enum class HomePageFailureKind {
    NONE,
    UNSUPPORTED_METHOD,
    API_MISMATCH,
    DEPENDENCY_MISSING,
    INCOMPATIBLE_RESPONSE,
    TIMEOUT,
    NETWORK_OR_RUNTIME,
}

data class HomePageExecutionReport(
    val sections: List<NativeHomeSection>,
    val strategyUsed: HomePageStrategy,
    val attemptedStrategies: List<HomePageStrategy>,
    val hasNext: Boolean,
    val failureKind: HomePageFailureKind = HomePageFailureKind.NONE,
    val diagnosticMessage: String = "",
    val primaryError: Throwable? = null,
)

/**
 * Reusable fallback homepage execution coordinator for CloudStream [MainAPI] providers.
 *
 * Strategy order (bounded, no infinite retries):
 * 1. [HomePageStrategy.PRIMARY_DECLARED_PAGES] — calls `getMainPage(page, req)` for declared `mainPage` entries.
 * 2. [HomePageStrategy.FALLBACK_SINGLE_HOME_REQUEST] — if declared pages are empty or incompatible/empty,
 *    attempts a single CloudStream-compatible root `MainPageRequest(name, "", false)`.
 * 3. [HomePageStrategy.FALLBACK_REFLECTIVE_DISPATCH] — if direct coroutine dispatch hits an ABI/API mismatch
 *    (`NoSuchMethodError`, `AbstractMethodError`, `IncompatibleClassChangeError`), attempts reflective
 *    invocation of a compatible `getMainPage` / `getMainPage$suspendImpl` bridge on the concrete subclass.
 * 4. [HomePageStrategy.SKIPPED_UNSUPPORTED] — permanently short-circuits extensions where `hasMainPage == false`
 *    or `getMainPage()` is unimplemented / throws [NotImplementedError], keeping `search`, `load`, and `loadLinks` active.
 */
class CloudStreamHomePageExecutor(
    private val mainApi: MainAPI,
    private val providerName: String,
    private val appLogger: AppLogger,
    private val maxHomePages: Int = DEFAULT_MAX_HOME_PAGES,
    private val maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY,
    private val itemMapper: (SearchResponse) -> NativeCatalogItem?,
) {
    private val unsupportedPermanently = AtomicBoolean(false)
    private val skipLoggedOnce = AtomicBoolean(false)
    private val apiMismatchPermanently = AtomicBoolean(false)
    private var lastMismatchMessage: String = ""

    private val overridesMainPage: Boolean by lazy {
        runCatching {
            val method = mainApi::class.java.methods.firstOrNull { m ->
                m.name == "getMainPage" &&
                    m.parameterTypes.size == 3 &&
                    m.parameterTypes[0] == Int::class.javaPrimitiveType &&
                    m.parameterTypes[1] == MainPageRequest::class.java
            }
            method != null && method.declaringClass != MainAPI::class.java
        }.getOrDefault(true)
    }

    fun isHomePageAvailable(): Boolean =
        mainApi.hasMainPage && !unsupportedPermanently.get() && !apiMismatchPermanently.get() && overridesMainPage

    private fun hasOverriddenGetMainPage(): Boolean = overridesMainPage

    suspend fun execute(page: Int = 1, timeoutMs: Long): HomePageExecutionReport {
        val attempted = mutableListOf<HomePageStrategy>()

        // Fast-path: already known unsupported or disabled
        if (!mainApi.hasMainPage) {
            markUnsupported("hasMainPage=false")
            return HomePageExecutionReport(
                sections = emptyList(),
                strategyUsed = HomePageStrategy.SKIPPED_UNSUPPORTED,
                attemptedStrategies = listOf(HomePageStrategy.SKIPPED_UNSUPPORTED),
                hasNext = false,
                failureKind = HomePageFailureKind.UNSUPPORTED_METHOD,
                diagnosticMessage = "$providerName declares hasMainPage=false.",
            )
        }
        if (unsupportedPermanently.get() || !hasOverriddenGetMainPage()) {
            markUnsupported("getMainPage() is not implemented")
            return HomePageExecutionReport(
                sections = emptyList(),
                strategyUsed = HomePageStrategy.SKIPPED_UNSUPPORTED,
                attemptedStrategies = listOf(HomePageStrategy.SKIPPED_UNSUPPORTED),
                hasNext = false,
                failureKind = HomePageFailureKind.UNSUPPORTED_METHOD,
                diagnosticMessage = "$providerName does not implement getMainPage().",
            )
        }
        if (apiMismatchPermanently.get()) {
            return HomePageExecutionReport(
                sections = emptyList(),
                strategyUsed = HomePageStrategy.SKIPPED_UNSUPPORTED,
                attemptedStrategies = listOf(HomePageStrategy.SKIPPED_UNSUPPORTED),
                hasNext = false,
                failureKind = HomePageFailureKind.API_MISMATCH,
                diagnosticMessage = lastMismatchMessage.ifBlank {
                    "$providerName homepage disabled after API mismatch."
                },
            )
        }

        val declaredPages = runCatching { mainApi.mainPage.take(maxHomePages) }.getOrDefault(emptyList())
        val hasDeclaredNonBlank = declaredPages.any { it.name.isNotBlank() || it.data.isNotBlank() }

        // Strategy 1: Declared mainPage entries
        if (declaredPages.isNotEmpty() && hasDeclaredNonBlank) {
            attempted.add(HomePageStrategy.PRIMARY_DECLARED_PAGES)
            val primary = runBatch(declaredPages, page, timeoutMs, useReflective = false)
            if (primary.sections.isNotEmpty()) {
                return primary.copy(
                    strategyUsed = HomePageStrategy.PRIMARY_DECLARED_PAGES,
                    attemptedStrategies = attempted.toList(),
                )
            }
            if (primary.failureKind == HomePageFailureKind.UNSUPPORTED_METHOD) {
                return primary.copy(
                    strategyUsed = HomePageStrategy.SKIPPED_UNSUPPORTED,
                    attemptedStrategies = attempted + HomePageStrategy.SKIPPED_UNSUPPORTED,
                )
            }
            if (primary.failureKind == HomePageFailureKind.DEPENDENCY_MISSING) {
                return primary.copy(
                    strategyUsed = HomePageStrategy.PRIMARY_DECLARED_PAGES,
                    attemptedStrategies = attempted.toList(),
                )
            }
            if (primary.failureKind == HomePageFailureKind.API_MISMATCH) {
                // Attempt Strategy 3 (reflective dispatch) before giving up
                attempted.add(HomePageStrategy.FALLBACK_REFLECTIVE_DISPATCH)
                val refl = runBatch(declaredPages.take(4), page, timeoutMs, useReflective = true)
                if (refl.sections.isNotEmpty()) {
                    return refl.copy(
                        strategyUsed = HomePageStrategy.FALLBACK_REFLECTIVE_DISPATCH,
                        attemptedStrategies = attempted.toList(),
                    )
                }
                val msg = describeDependencyOrApiError(primary.primaryError ?: refl.primaryError)
                apiMismatchPermanently.set(true)
                lastMismatchMessage = msg
                return refl.copy(
                    strategyUsed = HomePageStrategy.FALLBACK_REFLECTIVE_DISPATCH,
                    attemptedStrategies = attempted.toList(),
                    failureKind = HomePageFailureKind.API_MISMATCH,
                    diagnosticMessage = msg,
                )
            }
            // If declared entries returned empty / incompatible response, fall through to single root request
            appLogger.i(TAG, "Primary mainPage returned no usable sections for $providerName (${primary.failureKind}); trying fallback single home request")
        }

        // Strategy 2: Single root CloudStream MainPageRequest(name, "", false)
        val rootPage = listOf(MainPageData(name = mainApi.name.ifBlank { "Home" }, data = "", horizontalImages = false))
        attempted.add(HomePageStrategy.FALLBACK_SINGLE_HOME_REQUEST)
        val fallback = runBatch(rootPage, page, timeoutMs, useReflective = false)
        if (fallback.sections.isNotEmpty()) {
            return fallback.copy(
                strategyUsed = HomePageStrategy.FALLBACK_SINGLE_HOME_REQUEST,
                attemptedStrategies = attempted.toList(),
            )
        }
        if (fallback.failureKind == HomePageFailureKind.UNSUPPORTED_METHOD) {
            return fallback.copy(
                strategyUsed = HomePageStrategy.SKIPPED_UNSUPPORTED,
                attemptedStrategies = attempted + HomePageStrategy.SKIPPED_UNSUPPORTED,
            )
        }
        if (fallback.failureKind == HomePageFailureKind.API_MISMATCH) {
            // Strategy 3: Reflective dispatch for mismatched Kotlin suspend bridges
            attempted.add(HomePageStrategy.FALLBACK_REFLECTIVE_DISPATCH)
            val refl = runBatch(rootPage, page, timeoutMs, useReflective = true)
            if (refl.sections.isNotEmpty()) {
                return refl.copy(
                    strategyUsed = HomePageStrategy.FALLBACK_REFLECTIVE_DISPATCH,
                    attemptedStrategies = attempted.toList(),
                )
            }
            val msg = describeDependencyOrApiError(fallback.primaryError ?: refl.primaryError)
            apiMismatchPermanently.set(true)
            lastMismatchMessage = msg
            return refl.copy(
                strategyUsed = HomePageStrategy.FALLBACK_REFLECTIVE_DISPATCH,
                attemptedStrategies = attempted.toList(),
                failureKind = HomePageFailureKind.API_MISMATCH,
                diagnosticMessage = msg,
            )
        }

        return fallback.copy(
            strategyUsed = HomePageStrategy.FALLBACK_SINGLE_HOME_REQUEST,
            attemptedStrategies = attempted.toList(),
        )
    }

    private suspend fun runBatch(
        pages: List<MainPageData>,
        pageNumber: Int,
        timeoutMs: Long,
        useReflective: Boolean,
    ): HomePageExecutionReport {
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 6))
        val fetched = coroutineScope {
            pages.mapIndexed { idx, pageData ->
                async {
                    semaphore.withPermit {
                        val req = MainPageRequest(pageData.name, pageData.data, pageData.horizontalImages)
                        val res = withTimeoutOrNull(timeoutMs) {
                            runCatching {
                                if (useReflective) {
                                    invokeMainPageReflectively(pageNumber, req)
                                } else {
                                    mainApi.getMainPage(pageNumber, req)
                                }
                            }
                        }
                        Triple(idx, pageData, res)
                    }
                }
            }.awaitAll().sortedBy { it.first }
        }

        val sections = mutableListOf<NativeHomeSection>()
        var anyHasNext = false
        var firstError: Throwable? = null
        var worstKind = HomePageFailureKind.NONE
        var sawIncompatibleResponse = false
        var sawTimeout = false
        val loggedBatchErrors = HashSet<String>()

        for ((_, pageData, pageRes) in fetched) {
            if (pageRes == null) {
                sawTimeout = true
                if (firstError == null) {
                    firstError = IllegalStateException("$providerName getMainPage('${pageData.name}') timed out")
                }
                appLogger.w(TAG, "$providerName getMainPage('${pageData.name}') timed out")
                continue
            }
            val err = pageRes.exceptionOrNull()
            if (err != null) {
                val kind = classifyThrowable(err)
                if (kind == HomePageFailureKind.UNSUPPORTED_METHOD) {
                    markUnsupported("getMainPage() threw NotImplementedError")
                    return HomePageExecutionReport(
                        sections = emptyList(),
                        strategyUsed = HomePageStrategy.SKIPPED_UNSUPPORTED,
                        attemptedStrategies = emptyList(),
                        hasNext = false,
                        failureKind = HomePageFailureKind.UNSUPPORTED_METHOD,
                        diagnosticMessage = "$providerName does not implement getMainPage().",
                        primaryError = err,
                    )
                }
                if (firstError == null) firstError = err
                if (kind.ordinal > worstKind.ordinal) worstKind = kind
                val cleanMsg = NativeExtensionSecurityGuard.sanitizeForLogging(
                    "${err.javaClass.simpleName}: ${err.message.orEmpty()}",
                )
                if (kind == HomePageFailureKind.API_MISMATCH || kind == HomePageFailureKind.DEPENDENCY_MISSING) {
                    val sig = "$kind:$cleanMsg"
                    if (loggedBatchErrors.add(sig)) {
                        appLogger.e(TAG, "[$kind] getMainPage failed for $providerName (${pageData.name}): $cleanMsg", err)
                    } else {
                        appLogger.w(TAG, "[$kind] getMainPage failed for $providerName (${pageData.name}): $cleanMsg (duplicate suppressed)")
                    }
                } else {
                    appLogger.w(TAG, "[$kind] getMainPage failed for $providerName (${pageData.name}): $cleanMsg")
                }
                continue
            }

            val resp = pageRes.getOrNull()
            if (resp == null) {
                sawIncompatibleResponse = true
                continue
            }
            if (resp.hasNext) anyHasNext = true
            val listItems = runCatching { resp.items }.getOrElse {
                sawIncompatibleResponse = true
                emptyList()
            }
            if (listItems.isEmpty()) {
                sawIncompatibleResponse = true
                continue
            }
            for (list: HomePageList in listItems) {
                val mapped = runCatching { list.list.mapNotNull(itemMapper) }.getOrElse {
                    sawIncompatibleResponse = true
                    emptyList()
                }
                if (mapped.isNotEmpty()) {
                    sections.add(
                        NativeHomeSection(
                            name = list.name.ifBlank { pageData.name },
                            items = mapped,
                            isHorizontal = list.isHorizontalImages || pageData.horizontalImages,
                            hasNext = resp.hasNext,
                        ),
                    )
                } else if (list.list.isNotEmpty()) {
                    sawIncompatibleResponse = true
                }
            }
        }

        val finalKind = when {
            sections.isNotEmpty() -> HomePageFailureKind.NONE
            worstKind != HomePageFailureKind.NONE -> worstKind
            sawTimeout -> HomePageFailureKind.TIMEOUT
            sawIncompatibleResponse -> HomePageFailureKind.INCOMPATIBLE_RESPONSE
            else -> HomePageFailureKind.INCOMPATIBLE_RESPONSE
        }

        return HomePageExecutionReport(
            sections = sections,
            strategyUsed = if (useReflective) HomePageStrategy.FALLBACK_REFLECTIVE_DISPATCH else HomePageStrategy.PRIMARY_DECLARED_PAGES,
            attemptedStrategies = emptyList(),
            hasNext = anyHasNext,
            failureKind = finalKind,
            diagnosticMessage = when {
                sections.isNotEmpty() -> ""
                finalKind == HomePageFailureKind.DEPENDENCY_MISSING || finalKind == HomePageFailureKind.API_MISMATCH ->
                    describeDependencyOrApiError(firstError)
                finalKind == HomePageFailureKind.TIMEOUT -> "$providerName homepage timed out."
                finalKind == HomePageFailureKind.INCOMPATIBLE_RESPONSE ->
                    "$providerName returned an empty or incompatible homepage response."
                else -> firstError?.message?.let { NativeExtensionSecurityGuard.sanitizeForLogging(it) }
                    ?: "$providerName homepage failed."
            },
            primaryError = firstError,
        )
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun invokeMainPageReflectively(page: Int, request: MainPageRequest): HomePageResponse? {
        val methods = mainApi::class.java.methods
        val direct = methods.firstOrNull { m ->
            m.name == "getMainPage" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0] == Int::class.javaPrimitiveType &&
                m.parameterTypes[1] == MainPageRequest::class.java &&
                Continuation::class.java.isAssignableFrom(m.parameterTypes[2])
        }
        val suspendImpl = if (direct == null) {
            methods.firstOrNull { m ->
                m.name == "getMainPage\$suspendImpl" &&
                    m.parameterTypes.size == 4 &&
                    m.parameterTypes[1] == Int::class.javaPrimitiveType &&
                    m.parameterTypes[2] == MainPageRequest::class.java &&
                    Continuation::class.java.isAssignableFrom(m.parameterTypes[3])
            }
        } else null

        val target = direct ?: suspendImpl
            ?: throw NoSuchMethodError("No compatible getMainPage bridge found on ${mainApi::class.java.name}")

        return try {
            kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn<Any?> { cont ->
                if (target === direct) {
                    target.invoke(mainApi, page, request, cont)
                } else {
                    target.invoke(null, mainApi, page, request, cont)
                }
            } as? HomePageResponse
        } catch (ite: java.lang.reflect.InvocationTargetException) {
            throw ite.targetException ?: ite
        }
    }

    private fun markUnsupported(reason: String) {
        unsupportedPermanently.set(true)
        if (skipLoggedOnce.compareAndSet(false, true)) {
            appLogger.i(TAG, "Skipping homepage for $providerName: $reason (search/load/loadLinks remain active)")
        }
    }

    companion object {
        private const val TAG = "CloudStreamHomeExec"
        private const val DEFAULT_MAX_HOME_PAGES = 20
        private const val DEFAULT_MAX_CONCURRENCY = 4

        internal fun classifyThrowable(err: Throwable): HomePageFailureKind {
            val cause = err.cause
            val msg = "${err.javaClass.name} ${err.message.orEmpty()} ${cause?.javaClass?.name.orEmpty()} ${cause?.message.orEmpty()}"
            return when {
                err is NotImplementedError || cause is NotImplementedError ->
                    HomePageFailureKind.UNSUPPORTED_METHOD
                msg.contains("runBlockingK") ||
                    err is NoClassDefFoundError || cause is NoClassDefFoundError ||
                    err is ClassNotFoundException || cause is ClassNotFoundException ->
                    HomePageFailureKind.DEPENDENCY_MISSING
                err is NoSuchMethodError || cause is NoSuchMethodError ||
                    err is AbstractMethodError || cause is AbstractMethodError ||
                    err is IncompatibleClassChangeError || cause is IncompatibleClassChangeError ||
                    err is LinkageError || cause is LinkageError ->
                    HomePageFailureKind.API_MISMATCH
                err is ClassCastException || cause is ClassCastException ->
                    HomePageFailureKind.INCOMPATIBLE_RESPONSE
                err is java.util.concurrent.TimeoutException || cause is java.util.concurrent.TimeoutException ->
                    HomePageFailureKind.TIMEOUT
                else -> HomePageFailureKind.NETWORK_OR_RUNTIME
            }
        }

        internal fun describeDependencyOrApiError(err: Throwable?): String {
            if (err == null) return "Extension API mismatch."
            val raw = "${err.javaClass.simpleName}: ${err.message.orEmpty()}"
            return when {
                raw.contains("runBlockingK") ->
                    "Extension requires BuildersKt.runBlockingK (kotlinx-coroutines 1.11.0+); Aperture bundles 1.11.0 (Kotlin 2.2.21)."
                else -> NativeExtensionSecurityGuard.sanitizeForLogging(raw)
            }
        }
    }
}
