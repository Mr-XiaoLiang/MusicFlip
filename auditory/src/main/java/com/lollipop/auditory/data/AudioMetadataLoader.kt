package com.lollipop.auditory.data

import com.lollipop.common.tools.BasicMetadataLoader

object AudioMetadataLoader : BasicMetadataLoader<AudioInfo, AudioMetadataInfo>() {



    override fun loadMetadata(input: AudioInfo): AudioMetadataInfo {
        TODO("Not yet implemented")
    }

    override fun inputKey(input: AudioInfo): String {
        TODO("Not yet implemented")
    }
}