package com.braseiro.talesvtt.audio

object NarrationSanitizer {
  fun sanitizeVisibleText(rawText: String): String {
    var text = rawText
    text = text.replace(Regex("<[^>]+>"), " ") // Strip HTML/XML-like tags (<sigh>, <pause>)
    text = text.replace(Regex("\\[[^\\]]+\\]"), " ") // Strip [male voice], [narrator], [gm_only]
    text = text.replace(Regex("(?im)^\\s*(male voice|female voice|narrator|gm only):\\s*"), " ")
    text = text.replace(Regex("[*#_`~]"), "") // Strip markdown formatting
    text = text.replace(Regex("\\s+"), " ").trim()
    return text
  }
}
