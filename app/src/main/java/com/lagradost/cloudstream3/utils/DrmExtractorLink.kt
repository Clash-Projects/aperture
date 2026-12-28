package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.AudioFile
import java.util.UUID

/**
 * Compatibility implementation of CloudStream's `DrmExtractorLink`.
 * ClearKey `kid`/`key` pairs are forwarded into Aperture's existing `ClearKeyDrmHelper`.
 *
 * Note: `CLEARKEY_UUID`, `WIDEVINE_UUID`, `PLAYREADY_UUID`, and `newDrmExtractorLink` live in
 * `ExtractorApi.kt` (`ExtractorApiKt`) to match the upstream JVM class signature.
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
