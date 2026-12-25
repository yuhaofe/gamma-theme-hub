package com.yuhaofe.gammathemehub.nativebridge

import com.yuhaofe.gammathemehub.model.InstallOutcomeDto
import com.yuhaofe.gammathemehub.model.InstalledTheme
import com.yuhaofe.gammathemehub.model.StorageCandidatesPayload
import com.yuhaofe.gammathemehub.model.TaskProgress
import com.yuhaofe.gammathemehub.model.ThemeDetail
import com.yuhaofe.gammathemehub.model.ThemePage
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object RustBridge {
    init {
        System.loadLibrary("gamma_theme_hub")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Serializable
    private data class Envelope<T>(
        val ok: Boolean,
        val data: T? = null,
        val error: String? = null,
    )

    @Serializable
    private data class DownloadInstallRequest(
        val id: Int,
        val downloadUrl: String,
        val catalogTitle: String,
        val regionTag: String,
        val themesDir: String,
        val cacheDir: String?,
        val appendRegionTag: Boolean,
        val conflictPolicy: String,
        val previewUrl: String?,
    )

    @JvmStatic
    private external fun nativeListThemes(
        region: String,
        offset: Int,
        count: Int,
        sortBy: String,
        sortOrder: String,
    ): String

    @JvmStatic
    private external fun nativeSearchThemes(
        query: String,
        region: String,
        offset: Int,
        count: Int,
    ): String

    @JvmStatic
    private external fun nativeGetThemeDetail(id: Int): String

    @JvmStatic
    private external fun nativeValidateDownloadUrl(url: String): String

    @JvmStatic
    private external fun nativeDownloadAndInstall(requestJson: String): String

    @JvmStatic
    private external fun nativeGetTaskProgress(): String

    @JvmStatic
    private external fun nativeCancelActiveTask(): Boolean

    @JvmStatic
    private external fun nativeResolveConflict(
        themesDir: String,
        stagedDir: String,
        targetFolderName: String,
        resolution: String,
    ): String

    @JvmStatic
    private external fun nativeImportLocalPackage(
        filePath: String,
        themesDir: String,
        appendRegionTag: Boolean,
        conflictPolicy: String,
    ): String

    @JvmStatic
    private external fun nativeScanInstalled(themesDir: String): String

    @JvmStatic
    private external fun nativeDeleteInstalled(themesDir: String, folderName: String): String

    @JvmStatic
    private external fun nativeRenameInstalled(
        themesDir: String,
        oldName: String,
        newName: String,
    ): String

    @JvmStatic
    private external fun nativeStorageCandidates(): String

    private inline fun <reified T> unwrap(raw: String): T {
        val env = json.decodeFromString<Envelope<T>>(raw)
        if (!env.ok) {
            throw IllegalStateException(env.error ?: "未知 Rust 内部错误")
        }
        return env.data ?: throw IllegalStateException("Rust 返回空数据")
    }

    private inline fun <reified T> unwrapNullable(raw: String): T? {
        val env = json.decodeFromString<Envelope<T?>>(raw)
        if (!env.ok) {
            throw IllegalStateException(env.error ?: "未知 Rust 内部错误")
        }
        return env.data
    }

    fun listThemes(
        region: String,
        offset: Int,
        count: Int,
        sortBy: String,
        sortOrder: String,
    ): ThemePage = unwrap(nativeListThemes(region, offset, count, sortBy, sortOrder))

    fun searchThemes(
        query: String,
        region: String,
        offset: Int,
        count: Int,
    ): ThemePage = unwrap(nativeSearchThemes(query, region, offset, count))

    fun getThemeDetail(id: Int): ThemeDetail = unwrap(nativeGetThemeDetail(id))

    fun validateDownloadUrl(url: String): String = unwrap(nativeValidateDownloadUrl(url))

    fun downloadAndInstall(
        id: Int,
        downloadUrl: String,
        catalogTitle: String,
        regionTag: String,
        themesDir: String,
        cacheDir: String?,
        appendRegionTag: Boolean,
        conflictPolicy: String,
        previewUrl: String?,
    ): InstallOutcomeDto {
        val req = DownloadInstallRequest(
            id = id,
            downloadUrl = downloadUrl,
            catalogTitle = catalogTitle,
            regionTag = regionTag,
            themesDir = themesDir,
            cacheDir = cacheDir,
            appendRegionTag = appendRegionTag,
            conflictPolicy = conflictPolicy,
            previewUrl = previewUrl,
        )
        return unwrap(nativeDownloadAndInstall(json.encodeToString(req)))
    }

    fun getTaskProgress(): TaskProgress = runCatching {
        unwrap<TaskProgress>(nativeGetTaskProgress())
    }.getOrDefault(TaskProgress())

    fun cancelActiveTask(): Boolean = nativeCancelActiveTask()

    fun resolveConflict(
        themesDir: String,
        stagedDir: String,
        targetFolderName: String,
        resolution: String,
    ): InstallOutcomeDto? = unwrapNullable(
        nativeResolveConflict(themesDir, stagedDir, targetFolderName, resolution)
    )

    fun importLocalPackage(
        filePath: String,
        themesDir: String,
        appendRegionTag: Boolean,
        conflictPolicy: String,
    ): InstallOutcomeDto = unwrap(
        nativeImportLocalPackage(filePath, themesDir, appendRegionTag, conflictPolicy)
    )

    fun scanInstalled(themesDir: String): List<InstalledTheme> =
        unwrap(nativeScanInstalled(themesDir))

    fun deleteInstalled(themesDir: String, folderName: String): Boolean =
        unwrap(nativeDeleteInstalled(themesDir, folderName))

    fun renameInstalled(themesDir: String, oldName: String, newName: String): String =
        unwrap(nativeRenameInstalled(themesDir, oldName, newName))

    fun storageCandidates(): StorageCandidatesPayload = runCatching {
        unwrap<StorageCandidatesPayload>(nativeStorageCandidates())
    }.getOrDefault(StorageCandidatesPayload())
}
