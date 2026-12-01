package com.gaorfan.gplayerpromax

object PlayerQueueStore {
    var uriStrings: List<String> = emptyList()
    var titles: List<String> = emptyList()
    var albumTitle: String = "播放列表"

    fun setQueue(uris: List<String>, names: List<String>, title: String) {
        uriStrings = uris
        titles = names
        albumTitle = title
    }

    fun clear() {
        uriStrings = emptyList()
        titles = emptyList()
        albumTitle = "播放列表"
    }
}
