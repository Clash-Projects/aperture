package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.AudioFile
import java.util.UUID

val CLEARKEY_UUID: UUID = UUID(-0x1d8e62a7567a4c37L, 0x781AB030AF78D30EL)
val WIDEVINE_UUID: UUID = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)
val PLAYREADY_UUID: UUID = UUID(-0x65fb0f8667bfbd7aL, -0x546d19a41f77a06bL)

/**
 * Compatibility implementation of CloudStream's `DrmExtractorLink`.
 * ClearKey `kid`/`key` pairs are forwarded into Aperture's existing `ClearKeyDrmHelper`.
 */
open class DrmExtractorLink(
    override val source: String,
    override val name: String,
    override val url: String,
    override var referer: String = "",
    override var quality: Int = Qualities.Unknown.value,
    override var headers: Map<String, String> = mapOf(),
    override var extractorData: String? = null,
    override var type: ExtractorLinkType = ExtractorLink.inferType(url),
    open var kid: String? = null,
    open var key: String? = null,
    open var uuid: UUID = CLEARKEY_UUID,
    open var kty: String? = "oct",
    open var keyRequestParameters: HashMap<String, String> = hashMapOf(),
    open var licenseUrl: String? = null,
    override var audioTracks: List<AudioFile> = emptyList(),
) : ExtractorLink(
    source = source,
    name = name,
    url = url,
    referer = referer,
    quality = quality,
    headers = headers,
    extractorData = extractorData,
    type = type,
    audioTracks = audioTracks,
)

suspend fun newDrmExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType? = null,
    uuid: UUID = CLEARKEY_UUID,
    initializer: suspend DrmExtractorLink.() -> Unit = {},
): DrmExtractorLink {
    val builder = DrmExtractorLink(
        source = source,
        name = name,
        url = url,
        type = type ?: ExtractorLink.inferType(url),
        uuid = uuid,
    )
    builder.initializer()
    return builder
}
