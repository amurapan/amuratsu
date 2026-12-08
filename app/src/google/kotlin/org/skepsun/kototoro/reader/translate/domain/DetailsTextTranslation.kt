package org.skepsun.kototoro.reader.translate.domain

import javax.inject.Inject
import kotlinx.coroutines.withTimeout
import org.skepsun.kototoro.core.util.ext.awaitCancellable

class DetailsTextTranslation @Inject constructor() {
    val isAvailable: Boolean get() = true

    suspend fun translate(text: String, sourceLang: String, targetLang: String): String {
        val resolvedSource = if (sourceLang.trim().lowercase() == "auto") {
            detectLanguage(text) ?: "en"
        } else {
            sourceLang
        }
        val mlSource = resolveMlKitLang(resolvedSource) ?: return ""
        val mlTarget = resolveMlKitLang(targetLang) ?: return ""

        val options = com.google.mlkit.nl.translate.TranslatorOptions.Builder()
            .setSourceLanguage(mlSource)
            .setTargetLanguage(mlTarget)
            .build()
        val translator = com.google.mlkit.nl.translate.Translation.getClient(options)
        return try {
            withTimeout(60_000) {
                translator.downloadModelIfNeeded().awaitCancellable()
            }
            withTimeout(15_000) {
                translator.translate(text).awaitCancellable()
            }
        } finally {
            translator.close()
        }
    }

    suspend fun detectLanguage(text: String): String? {
        return try {
            val identifier = com.google.mlkit.nl.languageid.LanguageIdentification.getClient()
            val lang = withTimeout(5_000) {
                identifier.identifyLanguage(text).awaitCancellable()
            }
            if (lang == "und") null else lang
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveMlKitLang(lang: String): String? {
        val normalized = lang.trim().lowercase().replace("-", "_")
        return com.google.mlkit.nl.translate.TranslateLanguage.fromLanguageTag(normalized)
    }
}
