package com.example.asr

import android.content.Context
import java.io.File
import java.io.FileOutputStream

class ModelManager(private val context: Context) {

  data class ModelPaths(
    val encoderPath: String,
    val decoderPath: String,
    val joinerPath: String,
    val tokensPath: String,
  )

  fun ensureModelExtracted(): ModelPaths {
    val targetDir = File(context.filesDir, TARGET_MODEL_DIR)
    val readyMarker = File(targetDir, READY_MARKER_FILE)

    val allFilesPresent =
      readyMarker.exists() &&
        REQUIRED_FILES.all { fileName ->
          val f = File(targetDir, fileName)
          f.exists() && f.length() > 0L
        }

    if (!allFilesPresent) {
      if (!targetDir.exists()) {
        targetDir.mkdirs()
      }
      readyMarker.delete()
      val buffer = ByteArray(COPY_BUFFER_BYTES)
      for (fileName in REQUIRED_FILES) {
        val destFile = File(targetDir, fileName)
        val tmpFile = File(targetDir, "$fileName.tmp")
        context.assets.open("$ASSET_MODEL_DIR/$fileName").use { input ->
          FileOutputStream(tmpFile).use { output ->
            while (true) {
              val read = input.read(buffer)
              if (read <= 0) break
              output.write(buffer, 0, read)
            }
            output.fd.sync()
          }
        }
        if (destFile.exists()) {
          destFile.delete()
        }
        if (!tmpFile.renameTo(destFile)) {
          tmpFile.copyTo(destFile, overwrite = true)
          tmpFile.delete()
        }
      }
      readyMarker.writeText("v1")
    }

    return ModelPaths(
      encoderPath = File(targetDir, ENCODER_FILE).absolutePath,
      decoderPath = File(targetDir, DECODER_FILE).absolutePath,
      joinerPath = File(targetDir, JOINER_FILE).absolutePath,
      tokensPath = File(targetDir, TOKENS_FILE).absolutePath,
    )
  }

  companion object {
    private const val ASSET_MODEL_DIR = "model"
    private const val TARGET_MODEL_DIR = "sherpa_ru_zipformer_v1"
    private const val READY_MARKER_FILE = ".ready_v1"
    private const val COPY_BUFFER_BYTES = 32 * 1024

    private const val ENCODER_FILE = "encoder.int8.onnx"
    private const val DECODER_FILE = "decoder.onnx"
    private const val JOINER_FILE = "joiner.int8.onnx"
    private const val TOKENS_FILE = "tokens.txt"

    private val REQUIRED_FILES = listOf(ENCODER_FILE, DECODER_FILE, JOINER_FILE, TOKENS_FILE)
  }
}
