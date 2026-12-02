package com.paneplay.session

object SessionRestorePolicy {
    fun restoreOnLaunch(): Boolean = false

    fun restoreAfterUserSelection(): Boolean = true
}
