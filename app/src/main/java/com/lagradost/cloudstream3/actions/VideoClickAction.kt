package com.lagradost.cloudstream3.actions

import android.content.Context
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.UiText
import java.util.concurrent.CopyOnWriteArrayList

object VideoClickActionHolder {
    val allVideoClickActions: MutableList<VideoClickAction> = CopyOnWriteArrayList()

    fun getByUniqueId(uniqueId: String): VideoClickAction? =
        allVideoClickActions.firstOrNull { it.uniqueId() == uniqueId }
}

abstract class VideoClickAction {
    abstract val name: UiText
    open val oneSource: Boolean = false
    open val isPlayer: Boolean = false
    open val sourceTypes: Set<ExtractorLinkType> = ExtractorLinkType.entries.toSet()
    var sourcePlugin: String? = null

    fun uniqueId(): String = "$sourcePlugin:${this::class.qualifiedName}"

    open fun shouldShow(context: Context?, video: Any?): Boolean = false
}
