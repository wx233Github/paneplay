package com.guanlan.compare.session

object SessionUriAccess {
    fun canRestore(accessibility: List<Boolean>): Boolean =
        accessibility.isNotEmpty() && accessibility.all { it }
}
