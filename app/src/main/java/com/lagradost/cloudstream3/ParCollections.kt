@file:JvmName("ParCollectionsKt")

package com.lagradost.cloudstream3

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Provides `com.lagradost.cloudstream3.ParCollectionsKt` (`amap`, `apmap`, `amapIndexed`)
 * matching the JVM facade compiled CloudStream `.cs3` extensions link against.
 */
suspend fun <A, B> Iterable<A>.amap(f: suspend (A) -> B): List<B> = coroutineScope {
    map { async { f(it) } }.awaitAll()
}

suspend fun <A, B> Iterable<A>.apmap(f: suspend (A) -> B): List<B> = amap(f)

suspend fun <A, B> Iterable<A>.amapIndexed(f: suspend (Int, A) -> B): List<B> = coroutineScope {
    mapIndexed { idx, item -> async { f(idx, item) } }.awaitAll()
}
