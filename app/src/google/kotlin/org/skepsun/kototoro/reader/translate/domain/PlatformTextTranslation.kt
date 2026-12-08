package org.skepsun.kototoro.reader.translate.domain

import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.withTimeout
import org.skepsun.kototoro.core.util.ext.awaitCancellable

internal fun platformTextTranslation(
    log: (() -> String) -> Unit,
    oneLine: (String, Int) -> String,
): DeviceTextTranslation? = MlKitTextTranslation(log, oneLine)

private class MlKitTextTranslation(
    private val log: (() -> String) -> Unit,
    private val oneLine: (String, Int) -> String,
) : DeviceTextTranslation {
    override suspend fun translateLocal(text: String, sourceLang: String, targetLang: String): String {
        // 如果源语言是 auto，先检测
        val resolvedSourceLang = if (sourceLang.trim().lowercase() == "auto") {
            detectLanguage(text) ?: "en"
        } else {
            sourceLang
        }

        val source = resolveMlKitLanguage(resolvedSourceLang)
        val target = resolveMlKitLanguage(targetLang)
        if (source == null || target == null) {
            log { "translate local skip unsupported source=$resolvedSourceLang target=$targetLang" }
            return ""  // 返回空字符串，不返回原文
        }
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(source)
            .setTargetLanguage(target)
            .build()
        val translator = Translation.getClient(options)
        return try {
            ensureMlKitModel(translator, source, target)
            withTimeout(15_000) {
                translator.translate(text).awaitCancellable()
            }
        } finally {
            translator.close()
        }
    }

    /**
     * Downloads the ML Kit language pack if needed. A timeout is rethrown as [java.io.IOException]: the
     * callers rethrow every [kotlinx.coroutines.CancellationException], so the timeout would otherwise abort the
     * page silently instead of being logged as a failed translation.
     */
    private suspend fun ensureMlKitModel(translator: Translator, source: String, target: String) {
        log { "translate local mlkit model check source=$source target=$target" }
        try {
            withTimeout(MLKIT_MODEL_DOWNLOAD_TIMEOUT_MS) {
                translator.downloadModelIfNeeded().awaitCancellable()
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            log { "translate local mlkit model download timed out source=$source target=$target" }
            throw java.io.IOException("ML Kit language pack $source->$target was not downloaded in time", e)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            log { "translate local mlkit model download failed source=$source target=$target: ${e.javaClass.simpleName} ${e.message.orEmpty()}" }
            throw e
        }
        log { "translate local mlkit model ready source=$source target=$target" }
    }

    override suspend fun translateLocalBatch(
        texts: List<String>,
        sourceLang: String,
        targetLang: String,
    ): Map<String, String> {
        android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch entered: texts.size=${texts.size}, source=$sourceLang, target=$targetLang")
        if (texts.isEmpty()) return emptyMap()

        // 如果源语言是 auto，先检测第一段文本的语言
        val resolvedSourceLang = if (sourceLang.trim().lowercase() == "auto") {
            android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch detecting language...")
            val sampleText = texts.filter { it.isNotBlank() }.joinToString("\n").take(500)
            if (sampleText.isNotBlank()) {
                detectLanguage(sampleText) ?: "en"
            } else {
                "en"
            }
        } else {
            sourceLang
        }
        android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch resolved source language: $resolvedSourceLang")

        val source = resolveMlKitLanguage(resolvedSourceLang)
        val target = resolveMlKitLanguage(targetLang)
        android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch ML Kit languages: source=$source, target=$target")
        if (source == null || target == null) {
            log { "translate local batch skip unsupported source=$resolvedSourceLang target=$targetLang size=${texts.size}" }
            android.util.Log.w("ReaderTranslationCoordinator", "translateLocalBatch unsupported languages, returning empty")
            return texts.associateWith { "" }
        }
        android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch creating translator...")
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(source)
            .setTargetLanguage(target)
            .build()
        val translator = Translation.getClient(options)
        return try {
            log { "translate local batch start size=${texts.size} source=$resolvedSourceLang target=$targetLang" }

            android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch downloading model if needed...")
            ensureMlKitModel(translator, source, target)
            android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch model ready, starting translation...")

            val results = LinkedHashMap<String, String>(texts.size)
            for ((index, text) in texts.withIndex()) {
                val out = runCatching {
                    withTimeout(15_000) {
                        translator.translate(text).awaitCancellable()
                    }
                }.onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    log { "translate local item failed src=${oneLine(text, 140)} err=${it.message.orEmpty()}" }
                    android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch item $index failed: ${it.javaClass.simpleName}")
                }.getOrDefault("").trim()
                results[text] = out
                if (index == 0) {
                    android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch first item done, result length=${out.length}")
                }
            }
            android.util.Log.d("ReaderTranslationCoordinator", "translateLocalBatch done translated=${results.count { it.value.isNotBlank() }}/${texts.size}")
            log { "translate local batch done translated=${results.count { it.value.isNotBlank() }}/${texts.size}" }
            results
        } catch (e: Exception) {
            android.util.Log.e("ReaderTranslationCoordinator", "translateLocalBatch failed: ${e.javaClass.simpleName}: ${e.message}", e)
            throw e
        } finally {
            translator.close()
        }
    }

    /**
     * 使用 ML Kit Language Identification 检测文本语言
     * 返回 BCP-47 语言标签（如 "en", "zh", "ja"），失败返回 null
     */
    override suspend fun detectLanguage(text: String): String? {
        if (text.isBlank()) return null
        val languageIdentifier = LanguageIdentification.getClient()
        return try {
            val result = withTimeout(15_000) {
                languageIdentifier.identifyLanguage(text).awaitCancellable()
            }
            if (result == "und") {
                log { "language detection undetermined for text=${oneLine(text, 100)}" }
                null
            } else {
                log { "language detected: $result for text=${oneLine(text, 100)}" }
                result
            }
        } catch (e: Exception) {
            log { "language detection failed: ${e.message.orEmpty()}" }
            null
        } finally {
            languageIdentifier.close()
        }
    }

    private fun resolveMlKitLanguage(languageTag: String): String? {
        val normalized = languageTag
            .trim()
            .lowercase()
            .replace('_', '-')
            .substringBefore('-')
        return TranslateLanguage.fromLanguageTag(normalized) ?: when (normalized) {
            "ar" -> TranslateLanguage.ARABIC
            "bg" -> TranslateLanguage.BULGARIAN
            "bn" -> TranslateLanguage.BENGALI
            "ca" -> TranslateLanguage.CATALAN
            "cs" -> TranslateLanguage.CZECH
            "da" -> TranslateLanguage.DANISH
            "de" -> TranslateLanguage.GERMAN
            "el" -> TranslateLanguage.GREEK
            "en" -> TranslateLanguage.ENGLISH
            "es" -> TranslateLanguage.SPANISH
            "fi" -> TranslateLanguage.FINNISH
            "fr" -> TranslateLanguage.FRENCH
            "hi" -> TranslateLanguage.HINDI
            "hr" -> TranslateLanguage.CROATIAN
            "it" -> TranslateLanguage.ITALIAN
            "ja" -> TranslateLanguage.JAPANESE
            "ko" -> TranslateLanguage.KOREAN
            "th" -> TranslateLanguage.THAI
            "nl" -> TranslateLanguage.DUTCH
            "pl" -> TranslateLanguage.POLISH
            "pt" -> TranslateLanguage.PORTUGUESE
            "ro" -> TranslateLanguage.ROMANIAN
            "ru" -> TranslateLanguage.RUSSIAN
            "sk" -> TranslateLanguage.SLOVAK
            "sv" -> TranslateLanguage.SWEDISH
            "tl" -> TranslateLanguage.TAGALOG
            "tr" -> TranslateLanguage.TURKISH
            "uk" -> TranslateLanguage.UKRAINIAN
            "vi" -> TranslateLanguage.VIETNAMESE
            "zh" -> TranslateLanguage.CHINESE
            else -> null
        }
    }

    private companion object {
        const val MLKIT_MODEL_DOWNLOAD_TIMEOUT_MS = 60_000L
    }
}
