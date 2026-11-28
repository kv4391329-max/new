package com.example.asr

import java.util.Locale

object RussianNumberConverter {

  private val units =
    mapOf(
      "ноль" to 0L,
      "нуль" to 0L,
      "один" to 1L,
      "одна" to 1L,
      "одно" to 1L,
      "два" to 2L,
      "две" to 2L,
      "три" to 3L,
      "четыре" to 4L,
      "пять" to 5L,
      "шесть" to 6L,
      "семь" to 7L,
      "восемь" to 8L,
      "девять" to 9L,
      "десять" to 10L,
      "одиннадцать" to 11L,
      "двенадцать" to 12L,
      "тринадцать" to 13L,
      "четырнадцать" to 14L,
      "пятнадцать" to 15L,
      "шестнадцать" to 16L,
      "семнадцать" to 17L,
      "восемнадцать" to 18L,
      "девятнадцать" to 19L,
    )

  private val tens =
    mapOf(
      "двадцать" to 20L,
      "тридцать" to 30L,
      "сорок" to 40L,
      "пятьдесят" to 50L,
      "шестьдесят" to 60L,
      "семьдесят" to 70L,
      "восемьдесят" to 80L,
      "девяносто" to 90L,
    )

  private val hundreds =
    mapOf(
      "сто" to 100L,
      "двести" to 200L,
      "триста" to 300L,
      "четыреста" to 400L,
      "пятьсот" to 500L,
      "шестьсот" to 600L,
      "семьсот" to 700L,
      "восемьсот" to 800L,
      "девятьсот" to 900L,
    )

  private val scales =
    mapOf(
      "тысяча" to 1_000L,
      "тысячи" to 1_000L,
      "тысяч" to 1_000L,
      "миллион" to 1_000_000L,
      "миллиона" to 1_000_000L,
      "миллионов" to 1_000_000L,
      "миллиард" to 1_000_000_000L,
      "миллиарда" to 1_000_000_000L,
      "миллиардов" to 1_000_000_000L,
    )

  private val decimalMarkers = setOf("точка", "запятая", "целых", "целая")
  private val negativeMarkers = setOf("минус")

  fun convertWordsToDigits(input: String): String {
    if (input.isBlank()) return input
    val rawTokens = input.trim().split(Regex("\\s+"))
    val output = mutableListOf<String>()

    var i = 0
    while (i < rawTokens.size) {
      val tokenClean = cleanWord(rawTokens[i])
      if (tokenClean in negativeMarkers && i + 1 < rawTokens.size && isNumberWord(cleanWord(rawTokens[i + 1]))) {
        val (numStr, nextIdx) = parseNumberSequence(rawTokens, i + 1)
        if (numStr != null) {
          output.add("-$numStr")
          i = nextIdx
          continue
        }
      }
      if (isNumberWord(tokenClean)) {
        val (numStr, nextIdx) = parseNumberSequence(rawTokens, i)
        if (numStr != null) {
          output.add(numStr)
          i = nextIdx
          continue
        }
      }
      output.add(rawTokens[i])
      i++
    }
    return output.joinToString(" ")
  }

  private fun parseNumberSequence(tokens: List<String>, startIndex: Int): Pair<String?, Int> {
    var i = startIndex
    var total = 0L
    var currentGroup = 0L
    var consumedAny = false

    while (i < tokens.size) {
      val word = cleanWord(tokens[i])
      when {
        word in units -> {
          val v = units.getValue(word)
          if (currentGroup > 0 && v == 0L) break
          currentGroup += v
          consumedAny = true
          i++
        }
        word in tens -> {
          currentGroup += tens.getValue(word)
          consumedAny = true
          i++
        }
        word in hundreds -> {
          currentGroup += hundreds.getValue(word)
          consumedAny = true
          i++
        }
        word in scales -> {
          val scale = scales.getValue(word)
          val multiplier = if (currentGroup == 0L) 1L else currentGroup
          total += multiplier * scale
          currentGroup = 0L
          consumedAny = true
          i++
        }
        word in decimalMarkers && consumedAny && i + 1 < tokens.size && isNumberWord(cleanWord(tokens[i + 1])) -> {
          val integerPart = total + currentGroup
          val (fracPart, nextIdx) = parseIntegerOnly(tokens, i + 1)
          return if (fracPart != null) {
            "$integerPart.$fracPart" to nextIdx
          } else {
            integerPart.toString() to i
          }
        }
        else -> break
      }
    }

    if (!consumedAny) return null to startIndex
    val result = total + currentGroup
    return result.toString() to i
  }

  private fun parseIntegerOnly(tokens: List<String>, startIndex: Int): Pair<Long?, Int> {
    var i = startIndex
    var total = 0L
    var currentGroup = 0L
    var consumedAny = false
    while (i < tokens.size) {
      val word = cleanWord(tokens[i])
      when {
        word in units -> {
          currentGroup += units.getValue(word)
          consumedAny = true
          i++
        }
        word in tens -> {
          currentGroup += tens.getValue(word)
          consumedAny = true
          i++
        }
        word in hundreds -> {
          currentGroup += hundreds.getValue(word)
          consumedAny = true
          i++
        }
        word in scales -> {
          val scale = scales.getValue(word)
          val multiplier = if (currentGroup == 0L) 1L else currentGroup
          total += multiplier * scale
          currentGroup = 0L
          consumedAny = true
          i++
        }
        else -> break
      }
    }
    return if (consumedAny) (total + currentGroup) to i else null to startIndex
  }

  private fun isNumberWord(word: String): Boolean =
    word in units || word in tens || word in hundreds || word in scales

  private fun cleanWord(token: String): String =
    token.lowercase(Locale.forLanguageTag("ru")).trim(',', '.', '!', '?', ';', ':')
}
