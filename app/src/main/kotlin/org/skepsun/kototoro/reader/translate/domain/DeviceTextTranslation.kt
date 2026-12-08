package org.skepsun.kototoro.reader.translate.domain

internal interface DeviceTextTranslation {
    suspend fun detectLanguage(text: String): String?
    suspend fun translateLocal(text: String, sourceLang: String, targetLang: String): String
    suspend fun translateLocalBatch(texts: List<String>, sourceLang: String, targetLang: String): Map<String, String>
}
