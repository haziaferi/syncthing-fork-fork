package com.nutomic.syncthingandroid.settings

/**
 * Looks up a stored list choice. A restored configuration can hold a value this build does not
 * know, because the restore checks only the type of a value.
 */
object ListValues {

    /** The position of [stored] in [values], or 0, the default entry, if it is not one of them. */
    @JvmStatic
    fun indexOrFirst(values: Array<String>, stored: String?): Int = values.indexOf(stored).coerceAtLeast(0)
}
