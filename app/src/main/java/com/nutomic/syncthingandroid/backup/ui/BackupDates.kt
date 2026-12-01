package com.nutomic.syncthingandroid.backup.ui

import java.text.DateFormat
import java.util.Locale
import java.util.TimeZone

/** Dates on the backup screen: the phone's locale and time zone (spec ui-design R29). */
object BackupDates {

    @JvmStatic
    @JvmOverloads
    fun dateTime(
        millis: Long,
        locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault(),
    ): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
        .apply { timeZone = zone }
        .format(millis)

    @JvmStatic
    @JvmOverloads
    fun date(
        millis: Long,
        locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault(),
    ): String = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
        .apply { timeZone = zone }
        .format(millis)
}
