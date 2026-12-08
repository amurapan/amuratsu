package org.skepsun.kototoro.sync.google.data

import android.accounts.Account
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import org.skepsun.kototoro.sync.google.domain.GoogleDriveSyncAuthorizationException

data class GoogleDriveAuthorization(
    val accessToken: String,
    val email: String?,
    val displayName: String?,
    val account: Account?,
)

internal interface DriveAuthorizationClient {
    suspend fun authorize(promptSelectAccount: Boolean): GoogleDriveAuthorization
    fun authorizationFromIntent(data: Intent?): GoogleDriveAuthorization
    suspend fun revokeAccess(account: Account?)
}

@Singleton
class GoogleDriveSyncAuth @Inject constructor(@ApplicationContext context: Context) {
    private val client = googleDriveClient(context)

    private fun requireClient() = client ?: throw GoogleDriveSyncAuthorizationException(
        message = "Google Drive sign-in is unavailable in this build",
    )

    suspend fun authorize(promptSelectAccount: Boolean = false) = requireClient().authorize(promptSelectAccount)
    suspend fun requireAccessToken(): String = authorize().accessToken
    fun authorizationFromIntent(data: Intent?) = requireClient().authorizationFromIntent(data)
    suspend fun revokeAccess(account: Account?) { client?.revokeAccess(account) }
}
