package com.gaorfan.gplayerpromax

import android.net.Uri

data class BrowserEntry(
    val uri: Uri,
    val name: String,
    val isFolder: Boolean,
    val source: Int,
    val sizeBytes: Long = 0L,
    val dateModifiedSeconds: Long = 0L,
    val displayPath: String = "",
    val thumbnailUri: Uri? = null,
    /** Canonical path on the PC server, without the server address. */
    val remotePath: String = ""
) {
    companion object {
        const val SOURCE_LOCAL = 1
        const val SOURCE_NETWORK = 2
    }
}
