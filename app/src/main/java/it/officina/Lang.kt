package it.officina

import java.util.Locale

/**
 * Italiano sui telefoni in italiano, inglese su tutti gli altri.
 * shortcut: due lingue scritte una accanto all'altra; se ne arriva una terza conviene passare a strings.xml.
 */
val italianPhone get() = Locale.getDefault().language == "it"

fun tr(it: String, en: String) = if (italianPhone) it else en

/** Per numeri e date, nella stessa lingua dei testi. */
val textLocale: Locale get() = if (italianPhone) Locale.ITALY else Locale.UK
