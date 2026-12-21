package app.vaani.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val fmt = DateTimeFormatter.ofPattern("d MMM, HH:mm")

actual fun formatTime(millis: Long): String = fmt.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
