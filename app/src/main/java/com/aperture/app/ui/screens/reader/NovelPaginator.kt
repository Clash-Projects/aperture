package com.aperture.app.ui.screens.reader

import kotlin.math.floor
import kotlin.math.max

enum class NovelLineSpacing(
    val key: String,
    val label: String,
    val multiplier: Float,
) {
    COMPACT("compact", "Compact", 1.4f),
    RELAXED("relaxed", "Relaxed", 1.65f),
    SPACIOUS("spacious", "Spacious", 1.9f);

    companion object {
        fun fromKey(key: String?): NovelLineSpacing =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: RELAXED
    }
}

internal sealed interface NovelBlock {
    data class Heading(val text: String, val level: Int) : NovelBlock
    data class Paragraph(val text: String) : NovelBlock
    data object Divider : NovelBlock
    data class Image(val url: String, val alt: String = "") : NovelBlock
}

internal data class NovelPageSlice(
    val block: NovelBlock,
    val sourceBlockIndex: Int,
    val isContinuation: Boolean = false,
)

internal data class NovelPage(
    val index: Int,
    val slices: List<NovelPageSlice>,
    val firstBlockIndex: Int,
)

/**
 * Pure Kotlin book-style paginator for Novel chapters.
 * Splits parsed blocks cleanly into balanced reading pages (and two-page spreads on wide screens)
 * while preserving every word and mapping accurately back to source block indices.
 */
internal object NovelPaginator {

    fun paginate(
        blocks: List<NovelBlock>,
        pageWidthDp: Float,
        pageHeightDp: Float,
        fontSizeSp: Float,
        lineSpacingMultiplier: Float,
        includeHeaderOnFirstPage: Boolean = true,
    ): List<NovelPage> {
        if (blocks.isEmpty()) return emptyList()

        val safeWidth = (pageWidthDp - 44f).coerceAtLeast(180f)
        val safeHeight = (pageHeightDp - 118f).coerceAtLeast(220f)
        val safeFontSp = fontSizeSp.coerceIn(14f, 26f)
        val safeLineMult = lineSpacingMultiplier.coerceIn(1.2f, 2.4f)

        val lineHeightDp = safeFontSp * safeLineMult
        val approxCharWidthDp = safeFontSp * 0.54f
        val charsPerLine = max(18, floor(safeWidth / approxCharWidthDp).toInt())
        val maxLinesPerPage = max(6, floor(safeHeight / lineHeightDp).toInt())
        val paragraphGapLines = (12f / lineHeightDp).coerceAtLeast(0.55f)

        val pages = mutableListOf<NovelPage>()
        var currentSlices = mutableListOf<NovelPageSlice>()
        var usedLines = if (includeHeaderOnFirstPage) {
            minOf(maxLinesPerPage * 0.35f, 3.2f)
        } else {
            0f
        }
        var currentFirstBlock = 0

        fun flushPage() {
            if (currentSlices.isNotEmpty()) {
                pages.add(
                    NovelPage(
                        index = pages.size,
                        slices = currentSlices,
                        firstBlockIndex = currentFirstBlock,
                    ),
                )
                currentSlices = mutableListOf()
                usedLines = 0f
            }
        }

        fun ensureCapacity(neededLines: Float, blockIndex: Int) {
            if (currentSlices.isNotEmpty() && usedLines + neededLines > maxLinesPerPage) {
                flushPage()
            }
            if (currentSlices.isEmpty()) {
                currentFirstBlock = blockIndex
            }
        }

        blocks.forEachIndexed { blockIdx, block ->
            when (block) {
                is NovelBlock.Heading -> {
                    val headingBoost = when (block.level) {
                        1 -> 1.45f
                        2 -> 1.3f
                        else -> 1.15f
                    }
                    val estLines = max(1.2f, estimateWrappedLines(block.text, (charsPerLine / headingBoost).toInt().coerceAtLeast(12)) * headingBoost)
                    ensureCapacity(estLines + 1.2f, blockIdx)
                    currentSlices.add(NovelPageSlice(block = block, sourceBlockIndex = blockIdx))
                    usedLines += estLines + paragraphGapLines * 0.9f
                }

                is NovelBlock.Divider -> {
                    ensureCapacity(1.5f, blockIdx)
                    currentSlices.add(NovelPageSlice(block = block, sourceBlockIndex = blockIdx))
                    usedLines += 1.25f
                }

                is NovelBlock.Image -> {
                    val imgLines = (maxLinesPerPage * 0.52f).coerceAtLeast(5f)
                    ensureCapacity(imgLines, blockIdx)
                    currentSlices.add(NovelPageSlice(block = block, sourceBlockIndex = blockIdx))
                    usedLines += imgLines + paragraphGapLines
                }

                is NovelBlock.Paragraph -> {
                    var remainingText = block.text.trim()
                    var isContinuation = false
                    while (remainingText.isNotEmpty()) {
                        val remainingLines = (maxLinesPerPage - usedLines).toInt()
                        if (remainingLines < 2 && currentSlices.isNotEmpty()) {
                            flushPage()
                            continue
                        }
                        val availableLines = max(2, remainingLines)
                        val fit = takeLinesThatFit(
                            text = remainingText,
                            charsPerLine = charsPerLine,
                            maxLines = availableLines,
                        )
                        if (currentSlices.isEmpty()) {
                            currentFirstBlock = blockIdx
                        }
                        currentSlices.add(
                            NovelPageSlice(
                                block = NovelBlock.Paragraph(fit.taken),
                                sourceBlockIndex = blockIdx,
                                isContinuation = isContinuation,
                            ),
                        )
                        usedLines += fit.usedLines + if (fit.remaining.isEmpty()) paragraphGapLines else 0f
                        remainingText = fit.remaining
                        isContinuation = remainingText.isNotEmpty()
                        if (remainingText.isNotEmpty()) {
                            flushPage()
                        }
                    }
                }
            }
        }

        flushPage()
        return pages
    }

    private data class FitResult(
        val taken: String,
        val remaining: String,
        val usedLines: Int,
    )

    internal fun estimateWrappedLines(text: String, charsPerLine: Int): Int {
        if (text.isBlank()) return 0
        val width = charsPerLine.coerceAtLeast(10)
        var totalLines = 0
        text.split('\n').forEach { hardLine ->
            val words = hardLine.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                totalLines += 1
            } else {
                var lines = 1
                var col = 0
                for (word in words) {
                    val wLen = word.length
                    if (col == 0) {
                        lines += (wLen - 1) / width
                        col = wLen % width
                        if (col == 0) col = width
                    } else if (col + 1 + wLen <= width) {
                        col += 1 + wLen
                    } else {
                        lines += 1
                        lines += (wLen - 1) / width
                        col = wLen % width
                        if (col == 0) col = width
                    }
                }
                totalLines += lines
            }
        }
        return totalLines.coerceAtLeast(1)
    }

    private fun takeLinesThatFit(
        text: String,
        charsPerLine: Int,
        maxLines: Int,
    ): FitResult {
        val safeWidth = charsPerLine.coerceAtLeast(10)
        val safeMaxLines = maxLines.coerceAtLeast(1)
        val totalEstimated = estimateWrappedLines(text, safeWidth)
        if (totalEstimated <= safeMaxLines) {
            return FitResult(taken = text, remaining = "", usedLines = totalEstimated)
        }

        val words = text.replace('\n', ' ').split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return FitResult("", "", 0)

        var lines = 1
        var col = 0
        var lastFitWordCount = 0
        for ((idx, word) in words.withIndex()) {
            val wLen = word.length
            val nextLines: Int
            val nextCol: Int
            if (col == 0) {
                val extra = (wLen - 1) / safeWidth
                nextLines = lines + extra
                val rem = wLen % safeWidth
                nextCol = if (rem == 0) safeWidth else rem
            } else if (col + 1 + wLen <= safeWidth) {
                nextLines = lines
                nextCol = col + 1 + wLen
            } else {
                val extra = (wLen - 1) / safeWidth
                nextLines = lines + 1 + extra
                val rem = wLen % safeWidth
                nextCol = if (rem == 0) safeWidth else rem
            }
            if (nextLines > safeMaxLines) {
                if (idx == 0) {
                    // Single ultra-long word: force-slice cleanly so pagination always progresses.
                    val cut = (safeWidth * safeMaxLines).coerceIn(1, word.length)
                    val taken = word.substring(0, cut)
                    val rest = buildString {
                        if (cut < word.length) append(word.substring(cut))
                        if (words.size > 1) {
                            if (isNotEmpty()) append(' ')
                            append(words.drop(1).joinToString(" "))
                        }
                    }
                    return FitResult(taken = taken, remaining = rest, usedLines = safeMaxLines)
                }
                break
            }
            lines = nextLines
            col = nextCol
            lastFitWordCount = idx + 1
        }

        val count = lastFitWordCount.coerceIn(1, words.size)
        val taken = words.take(count).joinToString(" ")
        val remaining = words.drop(count).joinToString(" ")
        return FitResult(taken = taken, remaining = remaining, usedLines = lines.coerceAtMost(safeMaxLines))
    }

    fun groupIntoSpreads(
        pages: List<NovelPage>,
        twoPageEnabled: Boolean,
    ): List<List<NovelPage>> {
        if (pages.isEmpty()) return emptyList()
        if (!twoPageEnabled) return pages.map { listOf(it) }
        return pages.chunked(2)
    }

    fun spreadIndexForPage(
        pageIndex: Int,
        spreads: List<List<NovelPage>>,
        twoPageEnabled: Boolean,
    ): Int {
        if (spreads.isEmpty()) return 0
        val idx = if (twoPageEnabled) pageIndex.coerceAtLeast(0) / 2 else pageIndex.coerceAtLeast(0)
        return idx.coerceIn(0, spreads.lastIndex)
    }

    fun firstPageIndexOfSpread(
        spreadIndex: Int,
        twoPageEnabled: Boolean,
        totalPages: Int,
    ): Int {
        if (totalPages <= 0) return 0
        val pageIdx = if (twoPageEnabled) spreadIndex.coerceAtLeast(0) * 2 else spreadIndex.coerceAtLeast(0)
        return pageIdx.coerceIn(0, totalPages - 1)
    }

    fun pageIndexForBlockIndex(
        blockIndex: Int,
        pages: List<NovelPage>,
    ): Int {
        if (pages.isEmpty()) return 0
        val target = blockIndex.coerceAtLeast(0)
        val found = pages.indexOfLast { it.firstBlockIndex <= target }
        return if (found >= 0) found else 0
    }
}
