package com.example.asr

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RussianTextPostProcessorTest {

  @Test
  fun convertsSpokenNumbersToDigits() {
    assertEquals("25", RussianNumberConverter.convertWordsToDigits("двадцать пять"))
    assertEquals("105", RussianNumberConverter.convertWordsToDigits("сто пять"))
    assertEquals("2026", RussianNumberConverter.convertWordsToDigits("две тысячи двадцать шесть"))
    assertEquals("-14", RussianNumberConverter.convertWordsToDigits("минус четырнадцать"))
    assertEquals("3.5", RussianNumberConverter.convertWordsToDigits("три целых пять"))
  }

  @Test
  fun formatsFinalRussianUtteranceWithCapitalAndPunctuation() {
    assertEquals(
      "Привет, я скоро буду.",
      RussianTextPostProcessor.formatFinalSegment(
        rawText = "привет я скоро буду",
        autoPunctuation = true,
        isNumericField = false,
      ),
    )
    assertEquals(
      "Где ты сейчас находишься?",
      RussianTextPostProcessor.formatFinalSegment(
        rawText = "где ты сейчас находишься",
        autoPunctuation = true,
        isNumericField = false,
      ),
    )
    assertEquals(
      "Я хотел прийти, но опоздал.",
      RussianTextPostProcessor.formatFinalSegment(
        rawText = "я хотел прийти но опоздал",
        autoPunctuation = true,
        isNumericField = false,
      ),
    )
  }

  @Test
  fun detectsNumericEditorInfoAndConverts() {
    val numInfo = EditorInfo().apply { inputType = InputType.TYPE_CLASS_NUMBER }
    val textInfo = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }

    assertTrue(RussianTextPostProcessor.isNumericInputField(numInfo))
    assertFalse(RussianTextPostProcessor.isNumericInputField(textInfo))

    assertEquals(
      "42",
      RussianTextPostProcessor.formatFinalSegment(
        rawText = "сорок два",
        autoPunctuation = true,
        isNumericField = true,
      ),
    )
  }
}
