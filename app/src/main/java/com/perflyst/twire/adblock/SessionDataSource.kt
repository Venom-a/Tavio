package com.perflyst.twire.adblock

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/** Lets the player go on with an opened stream, instead of opening it again on Twitch */
@UnstableApi
class SessionDataSource private constructor(private val network: DataSource) : DataSource {
    private var source = network

    override fun open(dataSpec: DataSpec): Long {
        val overview = StreamSessions.overview(dataSpec.uri.toString())
        source = if (overview == null) network else ByteArrayDataSource(overview.toByteArray())
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        source.read(buffer, offset, length)

    override fun getUri(): Uri? = source.uri

    override fun getResponseHeaders(): Map<String, List<String>> = source.responseHeaders

    override fun close() = source.close()

    override fun addTransferListener(transferListener: TransferListener) =
        network.addTransferListener(transferListener)

    class Factory(private val network: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource() = SessionDataSource(network.createDataSource())
    }
}
