package com.example.asr

import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.util.Locale

object RussianTextPostProcessor {

  private val ruLocale = Locale.forLanguageTag("ru")

  private val commaBeforeSingleWords =
    setOf("но", "а", "чтобы", "который", "которая", "которое", "которые", "если", "когда", "хотя", "однако")

  private val questionStarters =
    setOf("кто", "что", "где", "куда", "откуда", "когда", "почему", "зачем", "как", "сколько", "какой", "какая", "какое", "какие", "чей", "чья")

  private val greetingWords = setOf("привет", "здравствуйте", "здравствуй", "добрый день", "доброе утро", "добрый вечер")

  fun isNumericInputField(editorInfo: EditorInfo?): Boolean {
    if (editorInfo == null) return false
    val typeClass = editorInfo.inputType and InputType.TYPE_MASK_CLASS
    return typeClass == InputType.TYPE_CLASS_NUMBER ||
      typeClass == InputType.TYPE_CLASS_PHONE ||
      typeClass == InputType.TYPE_CLASS_DATETIME
  }

  /**
   * Formats a finalized utterance segment (called on endpoint or pause/commit).
   */
  fun formatFinalSegment(
    rawText: String,
    autoPunctuation: Boolean,
    isNumericField: Boolean,
    addTerminalPunctuation: Boolean = true,
  ): String {
    val trimmed = rawText.trim().replace(Regex("\\s+"), " ")
    if (trimmed.isEmpty()) return ""

    if (isNumericField) {
      return RussianNumberConverter.convertWordsToDigits(trimmed)
    }

    var text = trimmed
    if (autoPunctuation) {
      text = insertLightweightCommas(text)
    }
    text = capitalizeFirstLetter(text)

    if (autoPunctuation && addTerminalPunctuation && !endsWithTerminalPunctuation(text)) {
      val firstWord = text.substringBefore(' ').lowercase(ruLocale).trim(',', '.', '!', '?')
      val lastWord = text.substringAfterLast(' ').lowercase(ruLocale).trim(',', '.', '!', '?')
      val punctuation =
        when {
          firstWord in questionStarters || lastWord == "ли" -> "?"
          else -> "."
        }
      text += punctuation
    }
    return text
  }

  /**
   * Formats live partial (draft) text without aggressive terminal punctuation flickering.
   */
  fun formatPartialSegment(
    rawText: String,
    autoPunctuation: Boolean,
    isNumericField: Boolean,
    capitalizeStart: Boolean,
  ): String {
    val trimmed = rawText.trim().replace(Regex("\\s+"), " ")
    if (trimmed.isEmpty()) return ""

    if (isNumericField) {
      return RussianNumberConverter.convertWordsToDigits(trimmed)
    }

    var text = if (autoPunctuation) insertLightweightCommas(trimmed) else trimmed
    if (capitalizeStart) {
      text = capitalizeFirstLetter(text)
    }
    return text
  }

  fun combineDisplayText(confirmed: String, draft: String): Pair<String, String> {
    val cleanConfirmed = confirmed.trim()
    val cleanDraft = draft.trim()
    return cleanConfirmed to cleanDraft
  }

  fun buildCommitText(confirmed: String, draft: String, autoPunctuation: Boolean, isNumericField: Boolean): String {
    val formattedDraft =
      if (draft.isNotBlank()) {
        formatFinalSegment(
          rawText = draft,
          autoPunctuation = autoPunctuation,
          isNumericField = isNumericField,
          addTerminalPunctuation = true,
        )
      } else {
        ""
      }

    return listOf(confirmed.trim(), formattedDraft)
      .filter { it.isNotBlank() }
      .joinToString(" ")
      .trim()
  }

  private fun insertLightweightCommas(text: String): String {
    var result = text
    // Multi-word conjunctions
    result = result.replace(Regex("(?<=\\S)\\s+(потому что|так как|несмотря на то что)\\b", RegexOption.IGNORE_CASE)) {
      ", ${it.groupValues[1]}"
    }
    // Polite / introductory phrases when followed by more words
    for (greeting in greetingWords) {
      result =
        result.replace(Regex("^($greeting)\\s+(?=\\S)", RegexOption.IGNORE_CASE)) {
          "${it.groupValues[1]}, "
        }
    }
    // Single-word conjunctions only when preceded by at least 2 words
    val words = result.split(' ')
    if (words.size >= 3) {
      val rebuilt = StringBuilder()
      for ((idx, word) in words.withIndex()) {
        val clean = word.lowercase(ruLocale).trim(',', '.', '!', '?')
        if (idx >= 2 && clean in commaBeforeSingleWords && !words[idx - 1].endsWith(",")) {
          rebuilt.append(", ").append(word)
        } else if (idx > 0) {
          rebuilt.append(' ').append(word)
        } else {
          rebuilt.append(word)
        }
      }
      result = rebuilt.toString()
    }
    return result
  }

  private fun capitalizeFirstLetter(text: String): String {
    val idx = text.indexOfFirst { it.isLetter() }
    if (idx < 0) return text
    return buildString(text.length) {
      append(text, 0, idx)
      append(text[idx].uppercaseChar())
      append(text, idx + 1, text.length)
    }
  }

  private fun endsWithTerminalPunctuation(text: String): Boolean =
    text.endsWith('.') || text.endsWith('!') || text.endsWith('?') || text.endsWith('…')
}
