package com.lagradost.cloudstream3.extractors

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink

/**
 * Generated compatibility subclasses for standard extractor & mirror domains.
 * Direct `ExtractorApi` subclasses delegate to the guarded packed/direct source extractor;
 * mirror subclasses inherit their parent extractor's behavior while exposing exact class names.
 */

open class Acefile : ExtractorApi() {
    override var name: String = "Acefile"
    override var mainUrl: String = "https://acefile.co"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Blogger : ExtractorApi() {
    override var name: String = "Blogger"
    override var mainUrl: String = "https://www.blogger.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Bysezejataos : ByseSX() {
    override var name: String = "Bysezejataos"
    override var mainUrl: String = "https://bysezejataos.com"
}

open class ByseBuho : ByseSX() {
    override var name: String = "ByseBuho"
    override var mainUrl: String = "https://bysebuho.com"
}

open class ByseVepoin : ByseSX() {
    override var name: String = "ByseVepoin"
    override var mainUrl: String = "https://bysevepoin.com"
}

open class ByseQekaho : ByseSX() {
    override var name: String = "ByseQekaho"
    override var mainUrl: String = "https://byseqekaho.com"
}

open class Cda : ExtractorApi() {
    override var name: String = "Cda"
    override var mainUrl: String = "https://ebd.cda.pl"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class HgplayCDN : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://hgplaycdn.com"
}

open class Habetar : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://habetar.com"
}

open class Yuguaab : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://yuguaab.com"
}

open class Guxhag : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://guxhag.com"
}

open class Auvexiug : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://auvexiug.com"
}

open class Xenolyzb : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://xenolyzb.com"
}

open class Haxloppd : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://haxloppd.com"
}

open class Cavanhabg : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://cavanhabg.com"
}

open class Dumbalag : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://dumbalag.com"
}

open class Uasopt : VidHidePro() {
    override var name: String = "CineMM"
    override var mainUrl: String = "https://uasopt.com"
}

open class CineMMRedirect : ExtractorApi() {
    override var name: String = "CineMMRedirect"
    override var mainUrl: String = ""
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class CloudMailRu : ExtractorApi() {
    override var name: String = "CloudMailRu"
    override var mainUrl: String = "https://cloud.mail.ru"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class ContentX : ExtractorApi() {
    override var name: String = "ContentX"
    override var mainUrl: String = "https://contentx.me"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Dailymotion : ExtractorApi() {
    override var name: String = "Dailymotion"
    override var mainUrl: String = "https://www.dailymotion.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Doodspro : DoodLaExtractor() {
    override var name: String = "Doodspro"
    override var mainUrl: String = "https://doods.pro"
}

open class Dsvplay : DoodLaExtractor() {
    override var name: String = "Dsvplay"
    override var mainUrl: String = "https://dsvplay.com"
}

open class D0000d : DoodLaExtractor() {
    override var name: String = "D0000d"
    override var mainUrl: String = "https://d0000d.com"
}

open class D000dCom : DoodLaExtractor() {
    override var name: String = "D000dCom"
    override var mainUrl: String = "https://d000d.com"
}

open class DoodstreamCom : DoodLaExtractor() {
    override var name: String = "DoodstreamCom"
    override var mainUrl: String = "https://doodstream.com"
}

open class Dooood : DoodLaExtractor() {
    override var name: String = "Dooood"
    override var mainUrl: String = "https://dooood.com"
}

open class DoodWfExtractor : DoodLaExtractor() {
    override var name: String = "DoodWfExtractor"
    override var mainUrl: String = "https://dood.wf"
}

open class DoodCxExtractor : DoodLaExtractor() {
    override var name: String = "DoodCxExtractor"
    override var mainUrl: String = "https://dood.cx"
}

open class DoodShExtractor : DoodLaExtractor() {
    override var name: String = "DoodShExtractor"
    override var mainUrl: String = "https://dood.sh"
}

open class DoodWatchExtractor : DoodLaExtractor() {
    override var name: String = "DoodWatchExtractor"
    override var mainUrl: String = "https://dood.watch"
}

open class DoodPmExtractor : DoodLaExtractor() {
    override var name: String = "DoodPmExtractor"
    override var mainUrl: String = "https://dood.pm"
}

open class DoodToExtractor : DoodLaExtractor() {
    override var name: String = "DoodToExtractor"
    override var mainUrl: String = "https://dood.to"
}

open class DoodSoExtractor : DoodLaExtractor() {
    override var name: String = "DoodSoExtractor"
    override var mainUrl: String = "https://dood.so"
}

open class DoodWsExtractor : DoodLaExtractor() {
    override var name: String = "DoodWsExtractor"
    override var mainUrl: String = "https://dood.ws"
}

open class DoodYtExtractor : DoodLaExtractor() {
    override var name: String = "DoodYtExtractor"
    override var mainUrl: String = "https://dood.yt"
}

open class DoodLiExtractor : DoodLaExtractor() {
    override var name: String = "DoodLiExtractor"
    override var mainUrl: String = "https://dood.li"
}

open class Ds2play : DoodLaExtractor() {
    override var name: String = "Ds2play"
    override var mainUrl: String = "https://ds2play.com"
}

open class Ds2video : DoodLaExtractor() {
    override var name: String = "Ds2video"
    override var mainUrl: String = "https://ds2video.com"
}

open class Vide0Net : DoodLaExtractor() {
    override var name: String = "Vide0Net"
    override var mainUrl: String = "https://vide0.net"
}

open class MyVidPlay : DoodLaExtractor() {
    override var name: String = "MyVidPlay"
    override var mainUrl: String = "https://myvidplay.com"
}

open class Playmogo : DoodLaExtractor() {
    override var name: String = "Playmogo"
    override var mainUrl: String = "https://playmogo.com"
}

open class Embedgram : ExtractorApi() {
    override var name: String = "Embedgram"
    override var mainUrl: String = "https://embedgram.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class EmturbovidExtractor : ExtractorApi() {
    override var name: String = "Emturbovid"
    override var mainUrl: String = "https://emturbovid.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Evoload : ExtractorApi() {
    override var name: String = "Evoload"
    override var mainUrl: String = "https://www.evoload.io"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Fastream : ExtractorApi() {
    override var name: String = "Fastream"
    override var mainUrl: String = "https://fastream.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Filegram : ExtractorApi() {
    override var name: String = "Filegram"
    override var mainUrl: String = "https://filegram.to"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Multimoviesshg : Filesim() {
    override var name: String = "Multimoviesshg"
    override var mainUrl: String = "https://multimoviesshg.com"
}

open class Guccihide : Filesim() {
    override var name: String = "Guccihide"
    override var mainUrl: String = "https://guccihide.com"
}

open class Ahvsh : Filesim() {
    override var name: String = "Ahvsh"
    override var mainUrl: String = "https://ahvsh.com"
}

open class Moviesm4u : Filesim() {
    override var name: String = "Moviesm4u"
    override var mainUrl: String = "https://moviesm4u.com"
}

open class StreamhideTo : Filesim() {
    override var name: String = "Streamhide"
    override var mainUrl: String = "https://streamhide.to"
}

open class StreamhideCom : Filesim() {
    override var name: String = "Streamhide"
    override var mainUrl: String = "https://streamhide.com"
}

open class Movhide : Filesim() {
    override var name: String = "Movhide"
    override var mainUrl: String = "https://movhide.pro"
}

open class Ztreamhub : Filesim() {
    override var name: String = "Zstreamhub"
    override var mainUrl: String = "https://ztreamhub.com"
}

open class Firestream : ExtractorApi() {
    override var name: String = "Firestream"
    override var mainUrl: String = "https://firestream.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Flyfile : ExtractorApi() {
    override var name: String = "FlyFile"
    override var mainUrl: String = "https://flyfile.app"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Techinmind : GDMirrorbot() {
    override var name: String = "Techinmind Cloud AIO"
    override var mainUrl: String = "https://stream.techinmind.space"
}

open class GUpload : ExtractorApi() {
    override var name: String = "GUpload"
    override var mainUrl: String = "https://gupload.xyz"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class GamoVideo : ExtractorApi() {
    override var name: String = "GamoVideo"
    override var mainUrl: String = "https://gamovideo.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Gdriveplayer : ExtractorApi() {
    override var name: String = "Gdrive"
    override var mainUrl: String = "https://gdriveplayer.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class GenericM3U8 : ExtractorApi() {
    override var name: String = "Upstream"
    override var mainUrl: String = "https://upstream.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class GoodstreamExtractor : ExtractorApi() {
    override var name: String = "Goodstream"
    override var mainUrl: String = "https://goodstream.uno"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class HDMomPlayer : ExtractorApi() {
    override var name: String = "HDMomPlayer"
    override var mainUrl: String = "https://hdmomplayer.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class HDPlayerSystem : ExtractorApi() {
    override var name: String = "HDPlayerSystem"
    override var mainUrl: String = "https://hdplayersystem.live"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Hexload : ExtractorApi() {
    override var name: String = "Hexload"
    override var mainUrl: String = "https://hexload.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Hotlinger : ContentX() {
    override var name: String = "Hotlinger"
    override var mainUrl: String = "https://hotlinger.com"
}

open class FourCX : ContentX() {
    override var name: String = "FourCX"
    override var mainUrl: String = "https://four.contentx.me"
}

open class PlayRu : ContentX() {
    override var name: String = "PlayRu"
    override var mainUrl: String = "https://playru.net"
}

open class FourPlayRu : ContentX() {
    override var name: String = "FourPlayRu"
    override var mainUrl: String = "https://four.playru.net"
}

open class Pichive : ContentX() {
    override var name: String = "Pichive"
    override var mainUrl: String = "https://pichive.online"
}

open class FourPichive : ContentX() {
    override var name: String = "FourPichive"
    override var mainUrl: String = "https://four.pichive.online"
}

open class HubCloud : ExtractorApi() {
    override var name: String = "Hub-Cloud"
    override var mainUrl: String = "https://hubcloud.*"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class HubuCloud : ExtractorApi() {
    override var name: String = "Hubu"
    override var mainUrl: String = "https://hubu.cloud"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Hxfile : ExtractorApi() {
    override var name: String = "Hxfile"
    override var mainUrl: String = "https://hxfile.co"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class InternetArchive : ExtractorApi() {
    override var name: String = "Internet Archive"
    override var mainUrl: String = "https://archive.org"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class JWPlayer : ExtractorApi() {
    override var name: String = "JWPlayer"
    override var mainUrl: String = "https://www.jwplayer.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Jeniusplay : ExtractorApi() {
    override var name: String = "Jeniusplay"
    override var mainUrl: String = "https://jeniusplay.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Krakenfiles : ExtractorApi() {
    override var name: String = "Krakenfiles"
    override var mainUrl: String = "https://krakenfiles.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Linkbox : ExtractorApi() {
    override var name: String = "Linkbox"
    override var mainUrl: String = "https://www.linkbox.to"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Luluvdoo : LuluStream() {
    override var name: String = "Luluvdoo"
    override var mainUrl: String = "https://luluvdoo.com"
}

open class Lulustream1 : LuluStream() {
    override var name: String = "Lulustream"
    override var mainUrl: String = "https://lulustream.com"
}

open class Lulustream2 : LuluStream() {
    override var name: String = "Lulustream"
    override var mainUrl: String = "https://kinoger.pw"
}

open class MailRu : ExtractorApi() {
    override var name: String = "MailRu"
    override var mainUrl: String = "https://my.mail.ru"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Maxstream : ExtractorApi() {
    override var name: String = "Maxstream"
    override var mainUrl: String = "https://maxstream.video/"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Mediafire : ExtractorApi() {
    override var name: String = "Mediafire"
    override var mainUrl: String = "https://www.mediafire.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class MixDropPs : MixDrop() {
    override var name: String = "MixDropPs"
    override var mainUrl: String = "https://mixdrop.ps"
}

open class Mdy : MixDrop() {
    override var name: String = "Mdy"
    override var mainUrl: String = "https://mdy48tn97.com"
}

open class MxDropTo : MixDrop() {
    override var name: String = "MxDropTo"
    override var mainUrl: String = "https://mxdrop.to"
}

open class MixDropSi : MixDrop() {
    override var name: String = "MixDropSi"
    override var mainUrl: String = "https://mixdrop.si"
}

open class MixDropBz : MixDrop() {
    override var name: String = "MixDropBz"
    override var mainUrl: String = "https://mixdrop.bz"
}

open class MixDropAg : MixDrop() {
    override var name: String = "MixDropAg"
    override var mainUrl: String = "https://mixdrop.ag"
}

open class MixDropCh : MixDrop() {
    override var name: String = "MixDropCh"
    override var mainUrl: String = "https://mixdrop.ch"
}

open class MixDropTo : MixDrop() {
    override var name: String = "MixDropTo"
    override var mainUrl: String = "https://mixdrop.to"
}

open class Moviehab : ExtractorApi() {
    override var name: String = "Moviehab"
    override var mainUrl: String = "https://play.moviehab.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Mvidoo : ExtractorApi() {
    override var name: String = "Mvidoo"
    override var mainUrl: String = "https://mvidoo.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Odnoklassniki : ExtractorApi() {
    override var name: String = "Odnoklassniki"
    override var mainUrl: String = "https://odnoklassniki.ru"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class OkRuSSL : Odnoklassniki() {
    override var name: String = "OkRuSSL"
    override var mainUrl: String = "https://ok.ru"
}

open class OkRuHTTP : Odnoklassniki() {
    override var name: String = "OkRuHTTP"
    override var mainUrl: String = "http://ok.ru"
}

open class OkRuSSLMobile : OkRuSSL() {
    override var name: String = "OkRuSSLMobile"
    override var mainUrl: String = "https://m.ok.ru"
}

open class OkRuHTTPMobile : OkRuHTTP() {
    override var name: String = "OkRuHTTPMobile"
    override var mainUrl: String = "http://m.ok.ru"
}

open class PeaceMakerst : ExtractorApi() {
    override var name: String = "PeaceMakerst"
    override var mainUrl: String = "https://peacemakerst.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class PlayLtXyz : ExtractorApi() {
    override var name: String = "PlayLt"
    override var mainUrl: String = "https://play.playlt.xyz"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class PlayerVoxzer : ExtractorApi() {
    override var name: String = "Voxzer"
    override var mainUrl: String = "https://player.voxzer.org"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Playmate : ExtractorApi() {
    override var name: String = "Playmate"
    override var mainUrl: String = "https://playmate.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Rabbitstream : ExtractorApi() {
    override var name: String = "Rabbitstream"
    override var mainUrl: String = "https://rabbitstream.net"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class RapidVid : ExtractorApi() {
    override var name: String = "RapidVid"
    override var mainUrl: String = "https://rapidvid.net"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class SBPlay : ExtractorApi() {
    override var name: String = "SBPlay"
    override var mainUrl: String = "https://sbplay.one"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class SecvideoOnline : ExtractorApi() {
    override var name: String = "Secvideo1"
    override var mainUrl: String = "https://secvideo1.online"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class FsstOnline : SecvideoOnline() {
    override var name: String = "FsstOnline"
    override var mainUrl: String = "https://fsst.online"
}

open class CsstOnline : SecvideoOnline() {
    override var name: String = "CsstOnline"
    override var mainUrl: String = "https://csst.online"
}

open class DsstOnline : SecvideoOnline() {
    override var name: String = "DsstOnline"
    override var mainUrl: String = "https://dsst.online"
}

open class SeenSt : ExtractorApi() {
    override var name: String = "Seen"
    override var mainUrl: String = "https://seen.st"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class SibNet : ExtractorApi() {
    override var name: String = "SibNet"
    override var mainUrl: String = "https://video.sibnet.ru"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Sobreatsesuyp : ExtractorApi() {
    override var name: String = "Sobreatsesuyp"
    override var mainUrl: String = "https://sobreatsesuyp.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class StreamEmbed : ExtractorApi() {
    override var name: String = "StreamEmbed"
    override var mainUrl: String = "https://watch.gxplayer.xyz"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Sblona : StreamSB() {
    override var name: String = "Sblona"
    override var mainUrl: String = "https://sblona.com"
}

open class Lvturbo : StreamSB() {
    override var name: String = "Lvturbo"
    override var mainUrl: String = "https://lvturbo.com"
}

open class Sbrapid : StreamSB() {
    override var name: String = "Sbrapid"
    override var mainUrl: String = "https://sbrapid.com"
}

open class Sbface : StreamSB() {
    override var name: String = "Sbface"
    override var mainUrl: String = "https://sbface.com"
}

open class Sbsonic : StreamSB() {
    override var name: String = "Sbsonic"
    override var mainUrl: String = "https://sbsonic.com"
}

open class Vidgomunimesb : StreamSB() {
    override var name: String = "Vidgomunimesb"
    override var mainUrl: String = "https://vidgomunimesb.xyz"
}

open class Sbasian : StreamSB() {
    override var name: String = "Sbasian"
    override var mainUrl: String = "https://sbasian.pro"
}

open class Sbnet : StreamSB() {
    override var name: String = "Sbnet"
    override var mainUrl: String = "https://sbnet.one"
}

open class Keephealth : StreamSB() {
    override var name: String = "Keephealth"
    override var mainUrl: String = "https://keephealth.info"
}

open class Sbspeed : StreamSB() {
    override var name: String = "Sbspeed"
    override var mainUrl: String = "https://sbspeed.com"
}

open class Streamsss : StreamSB() {
    override var name: String = "Streamsss"
    override var mainUrl: String = "https://streamsss.net"
}

open class Sbflix : StreamSB() {
    override var name: String = "Sbflix"
    override var mainUrl: String = "https://sbflix.xyz"
}

open class Vidgomunime : StreamSB() {
    override var name: String = "Vidgomunime"
    override var mainUrl: String = "https://vidgomunime.xyz"
}

open class Sbthe : StreamSB() {
    override var name: String = "Sbthe"
    override var mainUrl: String = "https://sbthe.com"
}

open class Ssbstream : StreamSB() {
    override var name: String = "Ssbstream"
    override var mainUrl: String = "https://ssbstream.net"
}

open class SBfull : StreamSB() {
    override var name: String = "SBfull"
    override var mainUrl: String = "https://sbfull.com"
}

open class StreamSB1 : StreamSB() {
    override var name: String = "StreamSB1"
    override var mainUrl: String = "https://sbplay1.com"
}

open class StreamSB2 : StreamSB() {
    override var name: String = "StreamSB2"
    override var mainUrl: String = "https://sbplay2.com"
}

open class StreamSB3 : StreamSB() {
    override var name: String = "StreamSB3"
    override var mainUrl: String = "https://sbplay3.com"
}

open class StreamSB4 : StreamSB() {
    override var name: String = "StreamSB4"
    override var mainUrl: String = "https://cloudemb.com"
}

open class StreamSB5 : StreamSB() {
    override var name: String = "StreamSB5"
    override var mainUrl: String = "https://sbplay.org"
}

open class StreamSB6 : StreamSB() {
    override var name: String = "StreamSB6"
    override var mainUrl: String = "https://embedsb.com"
}

open class StreamSB7 : StreamSB() {
    override var name: String = "StreamSB7"
    override var mainUrl: String = "https://pelistop.co"
}

open class StreamSB8 : StreamSB() {
    override var name: String = "StreamSB8"
    override var mainUrl: String = "https://streamsb.net"
}

open class StreamSB9 : StreamSB() {
    override var name: String = "StreamSB9"
    override var mainUrl: String = "https://sbplay.one"
}

open class StreamSB10 : StreamSB() {
    override var name: String = "StreamSB10"
    override var mainUrl: String = "https://sbplay2.xyz"
}

open class StreamSB11 : StreamSB() {
    override var name: String = "StreamSB11"
    override var mainUrl: String = "https://sbbrisk.com"
}

open class Sblongvu : StreamSB() {
    override var name: String = "Sblongvu"
    override var mainUrl: String = "https://sblongvu.com"
}

open class StreamSilk : ExtractorApi() {
    override var name: String = "StreamSilk"
    override var mainUrl: String = "https://streamsilk.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Watchadsontape : StreamTape() {
    override var name: String = "Watchadsontape"
    override var mainUrl: String = "https://watchadsontape.com"
}

open class StreamTapeNet : StreamTape() {
    override var name: String = "StreamTapeNet"
    override var mainUrl: String = "https://streamtape.net"
}

open class StreamTapeXyz : StreamTape() {
    override var name: String = "StreamTapeXyz"
    override var mainUrl: String = "https://streamtape.xyz"
}

open class ShaveTape : StreamTape() {
    override var name: String = "ShaveTape"
    override var mainUrl: String = "https://shavetape.cash"
}

open class Mwish : StreamWishExtractor() {
    override var name: String = "Mwish"
    override var mainUrl: String = "https://mwish.pro"
}

open class Dwish : StreamWishExtractor() {
    override var name: String = "Dwish"
    override var mainUrl: String = "https://dwish.pro"
}

open class Ewish : StreamWishExtractor() {
    override var name: String = "Embedwish"
    override var mainUrl: String = "https://embedwish.com"
}

open class Hgcloudto : StreamWishExtractor() {
    override var name: String = "Hgcloud"
    override var mainUrl: String = "https://Hgcloud.to"
}

open class WishembedPro : StreamWishExtractor() {
    override var name: String = "Wishembed"
    override var mainUrl: String = "https://wishembed.pro"
}

open class Kswplayer : StreamWishExtractor() {
    override var name: String = "Kswplayer"
    override var mainUrl: String = "https://kswplayer.info"
}

open class Wishfast : StreamWishExtractor() {
    override var name: String = "Wishfast"
    override var mainUrl: String = "https://wishfast.top"
}

open class Streamwish2 : StreamWishExtractor() {
    override var name: String = "Streamwish2"
    override var mainUrl: String = "https://streamwish.site"
}

open class SfastwishCom : StreamWishExtractor() {
    override var name: String = "Sfastwish"
    override var mainUrl: String = "https://sfastwish.com"
}

open class Strwish : StreamWishExtractor() {
    override var name: String = "Strwish"
    override var mainUrl: String = "https://strwish.xyz"
}

open class Strwish2 : StreamWishExtractor() {
    override var name: String = "Strwish"
    override var mainUrl: String = "https://strwish.com"
}

open class FlaswishCom : StreamWishExtractor() {
    override var name: String = "Flaswish"
    override var mainUrl: String = "https://flaswish.com"
}

open class Awish : StreamWishExtractor() {
    override var name: String = "Awish"
    override var mainUrl: String = "https://awish.pro"
}

open class Obeywish : StreamWishExtractor() {
    override var name: String = "Obeywish"
    override var mainUrl: String = "https://obeywish.com"
}

open class Jodwish : StreamWishExtractor() {
    override var name: String = "Jodwish"
    override var mainUrl: String = "https://jodwish.com"
}

open class Swhoi : StreamWishExtractor() {
    override var name: String = "Swhoi"
    override var mainUrl: String = "https://swhoi.com"
}

open class Multimovies : StreamWishExtractor() {
    override var name: String = "Multimovies"
    override var mainUrl: String = "https://multimovies.cloud"
}

open class UqloadsXyz : StreamWishExtractor() {
    override var name: String = "Uqloads"
    override var mainUrl: String = "https://uqloads.xyz"
}

open class Doodporn : StreamWishExtractor() {
    override var name: String = "Doodporn"
    override var mainUrl: String = "https://doodporn.xyz"
}

open class CdnwishCom : StreamWishExtractor() {
    override var name: String = "Cdnwish"
    override var mainUrl: String = "https://cdnwish.com"
}

open class Asnwish : StreamWishExtractor() {
    override var name: String = "Asnwish"
    override var mainUrl: String = "https://asnwish.com"
}

open class Nekowish : StreamWishExtractor() {
    override var name: String = "Nekowish"
    override var mainUrl: String = "https://nekowish.my.id"
}

open class Nekostream : StreamWishExtractor() {
    override var name: String = "Nekostream"
    override var mainUrl: String = "https://neko-stream.click"
}

open class Swdyu : StreamWishExtractor() {
    override var name: String = "Swdyu"
    override var mainUrl: String = "https://swdyu.com"
}

open class Wishonly : StreamWishExtractor() {
    override var name: String = "Wishonly"
    override var mainUrl: String = "https://wishonly.site"
}

open class Playerwish : StreamWishExtractor() {
    override var name: String = "Playerwish"
    override var mainUrl: String = "https://playerwish.com"
}

open class StreamHLS : StreamWishExtractor() {
    override var name: String = "StreamHLS"
    override var mainUrl: String = "https://streamhls.to"
}

open class HlsWish : StreamWishExtractor() {
    override var name: String = "HlsWish"
    override var mainUrl: String = "https://hlswish.com"
}

open class Streamcash : ExtractorApi() {
    override var name: String = "Streamcash"
    override var mainUrl: String = "https://streamcash.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Slmaxed : ExtractorApi() {
    override var name: String = "Streamlare"
    override var mainUrl: String = "https://slmaxed.com/"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class StreamoUpload : ExtractorApi() {
    override var name: String = "StreamoUpload"
    override var mainUrl: String = "https://streamoupload.xyz"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Streamplay : ExtractorApi() {
    override var name: String = "Streamplay"
    override var mainUrl: String = "https://streamplay.to"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class TRsTX : ExtractorApi() {
    override var name: String = "TRsTX"
    override var mainUrl: String = "https://trstx.org"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Tantifilm : ExtractorApi() {
    override var name: String = "Tantifilm"
    override var mainUrl: String = "https://cercafilm.net"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class TauVideo : ExtractorApi() {
    override var name: String = "TauVideo"
    override var mainUrl: String = "https://tau-video.xyz"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Up4Stream : ExtractorApi() {
    override var name: String = "Up4Stream"
    override var mainUrl: String = "https://up4stream.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Uqload1 : Uqload() {
    override var name: String = "Uqload1"
    override var mainUrl: String = "https://uqload.com"
}

open class Uqload2 : Uqload() {
    override var name: String = "Uqload2"
    override var mainUrl: String = "https://uqload.co"
}

open class Uqloadcx : Uqload() {
    override var name: String = "Uqloadcx"
    override var mainUrl: String = "https://uqload.cx"
}

open class Uqloadbz : Uqload() {
    override var name: String = "Uqloadbz"
    override var mainUrl: String = "https://uqload.bz"
}

open class Userload : ExtractorApi() {
    override var name: String = "Userload"
    override var mainUrl: String = "https://userload.co"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Userscloud : ExtractorApi() {
    override var name: String = "Userscloud"
    override var mainUrl: String = "https://userscloud.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Uservideo : ExtractorApi() {
    override var name: String = "Uservideo"
    override var mainUrl: String = "https://uservideo.xyz"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Vicloud : ExtractorApi() {
    override var name: String = "Vicloud"
    override var mainUrl: String = "https://vicloud.sbs"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Ryderjet : VidHidePro() {
    override var name: String = "Ryderjet"
    override var mainUrl: String = "https://ryderjet.com"
}

open class VidHideHub : VidHidePro() {
    override var name: String = "VidHideHub"
    override var mainUrl: String = "https://vidhidehub.com"
}

open class VidHidePro1 : VidHidePro() {
    override var name: String = "VidHidePro1"
    override var mainUrl: String = "https://filelions.live"
}

open class VidHidePro2 : VidHidePro() {
    override var name: String = "VidHidePro2"
    override var mainUrl: String = "https://filelions.online"
}

open class VidHidePro3 : VidHidePro() {
    override var name: String = "VidHidePro3"
    override var mainUrl: String = "https://filelions.to"
}

open class VidHidePro4 : VidHidePro() {
    override var name: String = "VidHidePro4"
    override var mainUrl: String = "https://kinoger.be"
}

open class VidHidePro5 : VidHidePro() {
    override var name: String = "VidHidePro5"
    override var mainUrl: String = "https://vidhidevip.com"
}

open class VidHidePro6 : VidHidePro() {
    override var name: String = "VidHidePro6"
    override var mainUrl: String = "https://vidhidepre.com"
}

open class Smoothpre : VidHidePro() {
    override var name: String = "EarnVids"
    override var mainUrl: String = "https://smoothpre.com"
}

open class Dhtpre : VidHidePro() {
    override var name: String = "EarnVids"
    override var mainUrl: String = "https://dhtpre.com"
}

open class Peytonepre : VidHidePro() {
    override var name: String = "EarnVids"
    override var mainUrl: String = "https://peytonepre.com"
}

open class VidMoxy : ExtractorApi() {
    override var name: String = "VidMoxy"
    override var mainUrl: String = "https://vidmoxy.com"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Server1uns : VidStack() {
    override var name: String = "Vidstack"
    override var mainUrl: String = "https://server1.uns.bio"
}

open class Vidara : ExtractorApi() {
    override var name: String = "Vidara"
    override var mainUrl: String = "https://vidara.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Videa : ExtractorApi() {
    override var name: String = "Videa"
    override var mainUrl: String = "https://videa.hu"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class VideoSeyred : ExtractorApi() {
    override var name: String = "VideoSeyred"
    override var mainUrl: String = "https://videoseyred.in"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class VidhideExtractor : VidHidePro() {
    override var name: String = "VidHide"
    override var mainUrl: String = "https://vidhide.com"
}

open class Vidmolyme : Vidmoly() {
    override var name: String = "Vidmolyme"
    override var mainUrl: String = "https://vidmoly.me"
}

open class Vidmolyto : Vidmoly() {
    override var name: String = "Vidmolyto"
    override var mainUrl: String = "https://vidmoly.to"
}

open class Vidmolybiz : Vidmoly() {
    override var name: String = "Vidmolybiz"
    override var mainUrl: String = "https://vidmoly.biz"
}

open class Vido : ExtractorApi() {
    override var name: String = "Vido"
    override var mainUrl: String = "https://vido.lol"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Vidoza : ExtractorApi() {
    override var name: String = "Vidoza"
    override var mainUrl: String = "https://vidoza.net"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Vids : ExtractorApi() {
    override var name: String = "Vids"
    override var mainUrl: String = "https://vids.st"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Vidsonic : ExtractorApi() {
    override var name: String = "Vidsonic"
    override var mainUrl: String = "https://vidsonic.net"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class VinovoTo : ExtractorApi() {
    override var name: String = "VinovoTo"
    override var mainUrl: String = "https://vinovo.to"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Tubeless : Voe() {
    override var name: String = "Tubeless"
    override var mainUrl: String = "https://tubelessceliolymph.com"
}

open class Simpulumlamerop : Voe() {
    override var name: String = "Simplum"
    override var mainUrl: String = "https://simpulumlamerop.com"
}

open class Urochsunloath : Voe() {
    override var name: String = "Uroch"
    override var mainUrl: String = "https://urochsunloath.com"
}

open class NathanFromSubject : Voe() {
    override var name: String = "NathanFromSubject"
    override var mainUrl: String = "https://nathanfromsubject.com"
}

open class Yipsu : Voe() {
    override var name: String = "Yipsu"
    override var mainUrl: String = "https://yip.su"
}

open class MetaGnathTuggers : Voe() {
    override var name: String = "Metagnath"
    override var mainUrl: String = "https://metagnathtuggers.com"
}

open class Voe1 : Voe() {
    override var name: String = "Voe1"
    override var mainUrl: String = "https://donaldlineelse.com"
}

open class Voe2 : Voe() {
    override var name: String = "Voe2"
    override var mainUrl: String = "https://charlestoughrace.com"
}

open class Vtbe : ExtractorApi() {
    override var name: String = "Vtbe"
    override var mainUrl: String = "https://vtbe.to"
    override val requiresReferer: Boolean = true
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class WatchSB : ExtractorApi() {
    override var name: String = "WatchSB"
    override var mainUrl: String = "https://watchsb.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Wibufile : ExtractorApi() {
    override var name: String = "Wibufile"
    override var mainUrl: String = "https://wibufile.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class XStreamCdn : ExtractorApi() {
    override var name: String = "XStreamCdn"
    override var mainUrl: String = "https://embedsito.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class YourUpload : ExtractorApi() {
    override var name: String = "Yourupload"
    override var mainUrl: String = "https://www.yourupload.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class ZplayerV2 : ExtractorApi() {
    override var name: String = "Zplayer V2"
    override var mainUrl: String = "https://v2.zplayer.live"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class Dhcplay : CineMMRedirect() {
    override var name: String = "Dhcplay"
    override var mainUrl: String = "https://dhcplay.com"
}

open class HglinkTo : CineMMRedirect() {
    override var name: String = "HglinkTo"
    override var mainUrl: String = "https://hglink.to"
}

open class Geodailymotion : Dailymotion() {
    override var name: String = "GeoDailymotion"
    override var mainUrl: String = "https://geo.dailymotion.com"
}

open class Evoload1 : Evoload() {
    override var name: String = "Evoload1"
    override var mainUrl: String = "https://evoload.io"
}

open class FirestreamSite : Firestream() {
    override var name: String = "FirestreamSite"
    override var mainUrl: String = "https://firestream.site"
}

open class DatabaseGdrive2 : Gdriveplayer() {
    override var name: String = "DatabaseGdrive2"
    override var mainUrl: String = "https://databasegdriveplayer.co"
}

open class DatabaseGdrive : Gdriveplayer() {
    override var name: String = "DatabaseGdrive"
    override var mainUrl: String = "https://series.databasegdriveplayer.co"
}

open class Gdriveplayerapi : Gdriveplayer() {
    override var name: String = "Gdriveplayerapi"
    override var mainUrl: String = "https://gdriveplayerapi.com"
}

open class Gdriveplayerapp : Gdriveplayer() {
    override var name: String = "Gdriveplayerapp"
    override var mainUrl: String = "https://gdriveplayer.app"
}

open class Gdriveplayerfun : Gdriveplayer() {
    override var name: String = "Gdriveplayerfun"
    override var mainUrl: String = "https://gdriveplayer.fun"
}

open class Gdriveplayerio : Gdriveplayer() {
    override var name: String = "Gdriveplayerio"
    override var mainUrl: String = "https://gdriveplayer.io"
}

open class Gdriveplayerme : Gdriveplayer() {
    override var name: String = "Gdriveplayerme"
    override var mainUrl: String = "https://gdriveplayer.me"
}

open class Gdriveplayerbiz : Gdriveplayer() {
    override var name: String = "Gdriveplayerbiz"
    override var mainUrl: String = "https://gdriveplayer.biz"
}

open class Gdriveplayerorg : Gdriveplayer() {
    override var name: String = "Gdriveplayerorg"
    override var mainUrl: String = "https://gdriveplayer.org"
}

open class Gdriveplayerus : Gdriveplayer() {
    override var name: String = "Gdriveplayerus"
    override var mainUrl: String = "https://gdriveplayer.us"
}

open class Gdriveplayerco : Gdriveplayer() {
    override var name: String = "Gdriveplayerco"
    override var mainUrl: String = "https://gdriveplayer.co"
}

open class HDStreamAble : PeaceMakerst() {
    override var name: String = "HDStreamAble"
    override var mainUrl: String = "https://hdstreamable.com"
}

open class Neonime7n : Hxfile() {
    override var name: String = "Neonime7n"
    override var mainUrl: String = "https://neonime.fun"
}

open class Neonime8n : Hxfile() {
    override var name: String = "Neonime8n"
    override var mainUrl: String = "https://8njctn.neonime.net"
}

open class KotakAnimeid : Hxfile() {
    override var name: String = "KotakAnimeid"
    override var mainUrl: String = "https://nontonanimeid.bio"
}

open class Yufiles : Hxfile() {
    override var name: String = "Yufiles"
    override var mainUrl: String = "https://yufiles.com"
}

open class Aico : Hxfile() {
    override var name: String = "Aico"
    override var mainUrl: String = "https://aico.pw"
}

open class Meownime : JWPlayer() {
    override var name: String = "Meownime"
    override var mainUrl: String = "https://meownime.ltd"
}

open class DesuOdchan : JWPlayer() {
    override var name: String = "DesuOdchan"
    override var mainUrl: String = "https://desustream.me/odchan/"
}

open class DesuArcg : JWPlayer() {
    override var name: String = "DesuArcg"
    override var mainUrl: String = "https://desustream.me/arcg/"
}

open class DesuDrive : JWPlayer() {
    override var name: String = "DesuDrive"
    override var mainUrl: String = "https://desustream.me/desudrive/"
}

open class DesuOdvip : JWPlayer() {
    override var name: String = "DesuOdvip"
    override var mainUrl: String = "https://desustream.me/odvip/"
}

open class VidNest : JWPlayer() {
    override var name: String = "Vidnest"
    override var mainUrl: String = "https://vidnest.io"
}

open class BigwarpIO : JWPlayer() {
    override var name: String = "Bigwarp"
    override var mainUrl: String = "https://bigwarp.io"
}

open class BgwpCC : BigwarpIO() {
    override var name: String = "BgwpCC"
    override var mainUrl: String = "https://bgwp.cc"
}

open class BigwarpArt : BigwarpIO() {
    override var name: String = "BigwarpArt"
    override var mainUrl: String = "https://bigwarp.art"
}

open class MoviehabNet : Moviehab() {
    override var name: String = "MoviehabNet"
    override var mainUrl: String = "https://play.moviehab.asia"
}

open class Megacloud : Rabbitstream() {
    override var name: String = "Megacloud"
    override var mainUrl: String = "https://megacloud.tv"
}

open class Dokicloud : Rabbitstream() {
    override var name: String = "Dokicloud"
    override var mainUrl: String = "https://dokicloud.one"
}

open class Up4FunTop : Up4Stream() {
    override var name: String = "Up4FunTop"
    override var mainUrl: String = "https://up4fun.top"
}

open class Vidavaca : Vidara() {
    override var name: String = "Vidavaca"
    override var mainUrl: String = "https://vidavaca.net"
}

open class VidaaraxNet : Vidara() {
    override var name: String = "VidaaraxNet"
    override var mainUrl: String = "https://vidaarax.net"
}

open class VidaaraxCom : Vidara() {
    override var name: String = "VidaaraxCom"
    override var mainUrl: String = "https://vidaarax.com"
}

open class Vidaratem : Vidara() {
    override var name: String = "Vidaratem"
    override var mainUrl: String = "https://vidaratem.com"
}

open class Vidaraw : Vidara() {
    override var name: String = "Vidaraw"
    override var mainUrl: String = "https://vidaraw.com"
}

open class Vidarax : Vidara() {
    override var name: String = "Vidarax"
    override var mainUrl: String = "https://vidarax.cc"
}

open class Vidaraa : Vidara() {
    override var name: String = "Vidaraa"
    override var mainUrl: String = "https://vidaraa.cc"
}

open class VidaraSo : Vidara() {
    override var name: String = "VidaraSo"
    override var mainUrl: String = "https://vidara.so"
}

open class Odysseusa : Vidara() {
    override var name: String = "Odysseusa"
    override var mainUrl: String = "https://odysseusa.cc"
}

open class Handfacesnap : Vidara() {
    override var name: String = "Handfacesnap"
    override var mainUrl: String = "https://handfacesnap.cc"
}

open class Namefacesnap : Vidara() {
    override var name: String = "Namefacesnap"
    override var mainUrl: String = "https://namefacesnap.cc"
}

open class Thebesthostertv : Vidara() {
    override var name: String = "Thebesthostertv"
    override var mainUrl: String = "https://thebesthosterv.com"
}

open class Vidmatrixa : Vidara() {
    override var name: String = "Vidmatrixa"
    override var mainUrl: String = "https://vidmatrixa.com"
}

open class VidChampions : Vidara() {
    override var name: String = "VidChampions"
    override var mainUrl: String = "https://vidchampions.com/"
}

open class Antarcticadocs : Vidara() {
    override var name: String = "Antarcticadocs"
    override var mainUrl: String = "https://antarcticadocs.com"
}

open class Nameitweb : Vidara() {
    override var name: String = "Nameitweb"
    override var mainUrl: String = "https://nameitweb.com"
}

open class Videzz : Vidoza() {
    override var name: String = "Videzz"
    override var mainUrl: String = "https://videzz.net"
}

open class Vixeo : Vidsonic() {
    override var name: String = "Vixeo"
    override var mainUrl: String = "https://vixeo.io"
}

open class VinovoSi : VinovoTo() {
    override var name: String = "VinovoSi"
    override var mainUrl: String = "https://vinovo.si"
}

open class StreamM4u : XStreamCdn() {
    override var name: String = "StreamM4u"
    override var mainUrl: String = "https://streamm4u.club"
}

open class Fembed9hd : XStreamCdn() {
    override var name: String = "Fembed9hd"
    override var mainUrl: String = "https://fembed9hd.com"
}

open class Cdnplayer : XStreamCdn() {
    override var name: String = "Cdnplayer"
    override var mainUrl: String = "https://cdnplayer.online"
}

open class Kotakajair : XStreamCdn() {
    override var name: String = "Kotakajair"
    override var mainUrl: String = "https://kotakajair.xyz"
}

open class FEnet : XStreamCdn() {
    override var name: String = "FEnet"
    override var mainUrl: String = "https://fembed.net"
}

open class Rasacintaku : XStreamCdn() {
    override var name: String = "Rasacintaku"
    override var mainUrl: String = "https://rasa-cintaku-semakin-berantai.xyz"
}

open class LayarKaca : XStreamCdn() {
    override var name: String = "LayarKaca-xxi"
    override var mainUrl: String = "https://layarkacaxxi.icu"
}

open class DBfilm : XStreamCdn() {
    override var name: String = "DBfilm"
    override var mainUrl: String = "https://dbfilm.bar"
}

open class Luxubu : XStreamCdn() {
    override var name: String = "FE"
    override var mainUrl: String = "https://www.luxubu.review"
}

open class FEmbed : XStreamCdn() {
    override var name: String = "FEmbed"
    override var mainUrl: String = "https://www.fembed.com"
}

open class Fplayer : XStreamCdn() {
    override var name: String = "Fplayer"
    override var mainUrl: String = "https://fplayer.info"
}

open class FeHD : XStreamCdn() {
    override var name: String = "FeHD"
    override var mainUrl: String = "https://fembed-hd.com"
}

open class Zplayer : ZplayerV2() {
    override var name: String = "Zplayer"
    override var mainUrl: String = "https://zplayer.live"
}

open class Upstream : ZplayerV2() {
    override var name: String = "Upstream"
    override var mainUrl: String = "https://upstream.to"
}

open class Streamhub2 : ZplayerV2() {
    override var name: String = "Streamhub"
    override var mainUrl: String = "https://streamhub.to"
}

open class YoutubeMobileExtractor : ExtractorApi() {
    override var name: String = "YoutubeMobileExtractor"
    override var mainUrl: String = "https://m.youtube.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class YoutubeNoCookieExtractor : ExtractorApi() {
    override var name: String = "YoutubeNoCookieExtractor"
    override var mainUrl: String = "https://www.youtube-nocookie.com"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

open class YoutubeShortLinkExtractor : ExtractorApi() {
    override var name: String = "YoutubeShortLinkExtractor"
    override var mainUrl: String = "https://youtu.be"
    override val requiresReferer: Boolean = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ) {
        extractPackedOrSourcesCompat(name, url, referer, subtitleCallback, callback)
    }
}

val generatedCompatExtractors: List<ExtractorApi> by lazy {
    listOf(
        Acefile(),
        Blogger(),
        Bysezejataos(),
        ByseBuho(),
        ByseVepoin(),
        ByseQekaho(),
        Cda(),
        HgplayCDN(),
        Habetar(),
        Yuguaab(),
        Guxhag(),
        Auvexiug(),
        Xenolyzb(),
        Haxloppd(),
        Cavanhabg(),
        Dumbalag(),
        Uasopt(),
        CloudMailRu(),
        ContentX(),
        Dailymotion(),
        Doodspro(),
        Dsvplay(),
        D0000d(),
        D000dCom(),
        DoodstreamCom(),
        Dooood(),
        DoodWfExtractor(),
        DoodCxExtractor(),
        DoodShExtractor(),
        DoodWatchExtractor(),
        DoodPmExtractor(),
        DoodToExtractor(),
        DoodSoExtractor(),
        DoodWsExtractor(),
        DoodYtExtractor(),
        DoodLiExtractor(),
        Ds2play(),
        Ds2video(),
        Vide0Net(),
        MyVidPlay(),
        Playmogo(),
        Embedgram(),
        EmturbovidExtractor(),
        Evoload(),
        Fastream(),
        Filegram(),
        Multimoviesshg(),
        Guccihide(),
        Ahvsh(),
        Moviesm4u(),
        StreamhideTo(),
        StreamhideCom(),
        Movhide(),
        Ztreamhub(),
        Firestream(),
        Flyfile(),
        Techinmind(),
        GUpload(),
        GamoVideo(),
        Gdriveplayer(),
        GenericM3U8(),
        GoodstreamExtractor(),
        HDMomPlayer(),
        HDPlayerSystem(),
        Hexload(),
        Hotlinger(),
        FourCX(),
        PlayRu(),
        FourPlayRu(),
        Pichive(),
        FourPichive(),
        HubCloud(),
        HubuCloud(),
        Hxfile(),
        InternetArchive(),
        JWPlayer(),
        Jeniusplay(),
        Krakenfiles(),
        Linkbox(),
        Luluvdoo(),
        Lulustream1(),
        Lulustream2(),
        MailRu(),
        Maxstream(),
        Mediafire(),
        MixDropPs(),
        Mdy(),
        MxDropTo(),
        MixDropSi(),
        MixDropBz(),
        MixDropAg(),
        MixDropCh(),
        MixDropTo(),
        Moviehab(),
        Mvidoo(),
        Odnoklassniki(),
        OkRuSSL(),
        OkRuHTTP(),
        OkRuSSLMobile(),
        OkRuHTTPMobile(),
        PeaceMakerst(),
        PlayLtXyz(),
        PlayerVoxzer(),
        Playmate(),
        Rabbitstream(),
        RapidVid(),
        SBPlay(),
        SecvideoOnline(),
        FsstOnline(),
        CsstOnline(),
        DsstOnline(),
        SeenSt(),
        SibNet(),
        Sobreatsesuyp(),
        StreamEmbed(),
        Sblona(),
        Lvturbo(),
        Sbrapid(),
        Sbface(),
        Sbsonic(),
        Vidgomunimesb(),
        Sbasian(),
        Sbnet(),
        Keephealth(),
        Sbspeed(),
        Streamsss(),
        Sbflix(),
        Vidgomunime(),
        Sbthe(),
        Ssbstream(),
        SBfull(),
        StreamSB1(),
        StreamSB2(),
        StreamSB3(),
        StreamSB4(),
        StreamSB5(),
        StreamSB6(),
        StreamSB7(),
        StreamSB8(),
        StreamSB9(),
        StreamSB10(),
        StreamSB11(),
        Sblongvu(),
        StreamSilk(),
        Watchadsontape(),
        StreamTapeNet(),
        StreamTapeXyz(),
        ShaveTape(),
        Mwish(),
        Dwish(),
        Ewish(),
        Hgcloudto(),
        WishembedPro(),
        Kswplayer(),
        Wishfast(),
        Streamwish2(),
        SfastwishCom(),
        Strwish(),
        Strwish2(),
        FlaswishCom(),
        Awish(),
        Obeywish(),
        Jodwish(),
        Swhoi(),
        Multimovies(),
        UqloadsXyz(),
        Doodporn(),
        CdnwishCom(),
        Asnwish(),
        Nekowish(),
        Nekostream(),
        Swdyu(),
        Wishonly(),
        Playerwish(),
        StreamHLS(),
        HlsWish(),
        Streamcash(),
        Slmaxed(),
        StreamoUpload(),
        Streamplay(),
        TRsTX(),
        Tantifilm(),
        TauVideo(),
        Up4Stream(),
        Uqload1(),
        Uqload2(),
        Uqloadcx(),
        Uqloadbz(),
        Userload(),
        Userscloud(),
        Uservideo(),
        Vicloud(),
        Ryderjet(),
        VidHideHub(),
        VidHidePro1(),
        VidHidePro2(),
        VidHidePro3(),
        VidHidePro4(),
        VidHidePro5(),
        VidHidePro6(),
        Smoothpre(),
        Dhtpre(),
        Peytonepre(),
        VidMoxy(),
        Server1uns(),
        Vidara(),
        Videa(),
        VideoSeyred(),
        VidhideExtractor(),
        Vidmolyme(),
        Vidmolyto(),
        Vidmolybiz(),
        Vido(),
        Vidoza(),
        Vids(),
        Vidsonic(),
        VinovoTo(),
        Tubeless(),
        Simpulumlamerop(),
        Urochsunloath(),
        NathanFromSubject(),
        Yipsu(),
        MetaGnathTuggers(),
        Voe1(),
        Voe2(),
        Vtbe(),
        WatchSB(),
        Wibufile(),
        XStreamCdn(),
        YourUpload(),
        ZplayerV2(),
        Dhcplay(),
        HglinkTo(),
        Geodailymotion(),
        Evoload1(),
        FirestreamSite(),
        DatabaseGdrive2(),
        DatabaseGdrive(),
        Gdriveplayerapi(),
        Gdriveplayerapp(),
        Gdriveplayerfun(),
        Gdriveplayerio(),
        Gdriveplayerme(),
        Gdriveplayerbiz(),
        Gdriveplayerorg(),
        Gdriveplayerus(),
        Gdriveplayerco(),
        HDStreamAble(),
        Neonime7n(),
        Neonime8n(),
        KotakAnimeid(),
        Yufiles(),
        Aico(),
        Meownime(),
        DesuOdchan(),
        DesuArcg(),
        DesuDrive(),
        DesuOdvip(),
        VidNest(),
        BigwarpIO(),
        BgwpCC(),
        BigwarpArt(),
        MoviehabNet(),
        Megacloud(),
        Dokicloud(),
        Up4FunTop(),
        Vidavaca(),
        VidaaraxNet(),
        VidaaraxCom(),
        Vidaratem(),
        Vidaraw(),
        Vidarax(),
        Vidaraa(),
        VidaraSo(),
        Odysseusa(),
        Handfacesnap(),
        Namefacesnap(),
        Thebesthostertv(),
        Vidmatrixa(),
        VidChampions(),
        Antarcticadocs(),
        Nameitweb(),
        Videzz(),
        Vixeo(),
        VinovoSi(),
        StreamM4u(),
        Fembed9hd(),
        Cdnplayer(),
        Kotakajair(),
        FEnet(),
        Rasacintaku(),
        LayarKaca(),
        DBfilm(),
        Luxubu(),
        FEmbed(),
        Fplayer(),
        FeHD(),
        Zplayer(),
        Upstream(),
        Streamhub2(),
        YoutubeMobileExtractor(),
        YoutubeNoCookieExtractor(),
        YoutubeShortLinkExtractor(),
    )
}
