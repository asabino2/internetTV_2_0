package com.retrotv.directiptv.teletext

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * Transparent Media3 [DataSource] decorator that taps raw bytes read by ExoPlayer
 * into [MpegTsTeletextSniffer] so DVB Teletext is extracted directly from live MPEG-TS
 * and HLS TS segments without opening a second network connection.
 */
@OptIn(UnstableApi::class)
class TeletextSniffingDataSourceFactory(
    private val upstreamFactory: DataSource.Factory,
    private val engine: EbuTeletextEngine,
) : DataSource.Factory {

    override fun createDataSource(): DataSource {
        return TeletextSniffingDataSource(
            upstream = upstreamFactory.createDataSource(),
            engine = engine,
        )
    }
}

@OptIn(UnstableApi::class)
private class TeletextSniffingDataSource(
    private val upstream: DataSource,
    private val engine: EbuTeletextEngine,
) : DataSource {

    private var sniffer: MpegTsTeletextSniffer? = null

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val uriStr = dataSpec.uri.toString().lowercase()
        // Skip sniffing on obvious text manifests (.m3u8 / .mpd) to avoid any wasted work
        val skipSniff = uriStr.endsWith(".m3u8") || uriStr.contains(".m3u8?") ||
            uriStr.endsWith(".mpd") || uriStr.contains(".mpd?")
        sniffer = if (skipSniff) {
            null
        } else {
            MpegTsTeletextSniffer(
                sessionId = engine.currentSessionId,
                engine = engine,
            )
        }
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val bytesRead = upstream.read(buffer, offset, length)
        if (bytesRead > 0) {
            sniffer?.feed(buffer, offset, bytesRead)
        } else if (bytesRead == C.RESULT_END_OF_INPUT) {
            sniffer?.finish()
        }
        return bytesRead
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        sniffer?.finish()
        sniffer = null
        upstream.close()
    }
}
