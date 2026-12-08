package org.skepsun.kototoro.reader.translate.domain

import android.content.Context
import android.os.Build
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import org.skepsun.kototoro.core.prefs.AppSettings

class DetailsTextTranslation @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: AppSettings,
    private val engine: OnnxReaderTranslationEngine,
) {
    val isAvailable: Boolean get() = settings.readerTranslationOnnxModelId.isNotBlank()

    fun detectLanguage(text: String): String? {
        if (text.isBlank() || Build.VERSION.SDK_INT < 29) return null
        val classifier = context.getSystemService(TextClassificationManager::class.java)?.textClassifier ?: return null
        return try {
            val result = classifier.detectLanguage(TextLanguage.Request.Builder(text).build())
            if (result.localeHypothesisCount > 0) result.getLocale(0).toLanguageTag() else null
        } catch (_: RuntimeException) {
            null
        }
    }

    suspend fun translate(text: String, sourceLang: String, targetLang: String): String {
        val model = settings.readerTranslationOnnxModelId
        if (model.isBlank()) return ""
        val source = if (sourceLang.equals("auto", ignoreCase = true)) detectLanguage(text) ?: "en" else sourceLang
        return engine.translateBatch(listOf(text), source, targetLang, model)[text].orEmpty()
    }
}
