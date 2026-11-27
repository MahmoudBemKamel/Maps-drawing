package com.tactplan.modules.ui.viewmodel

import android.app.Activity
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tactplan.core.model.*
import com.tactplan.modules.database.SettingsRepository
import com.tactplan.modules.drive.*
import com.tactplan.modules.project.ProjectUseCases
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class PendingDriveOverwrite(
    val existingFile: DriveFileItem,
    val fileName: String,
    val mimeType: String,
    val contentBytes: ByteArray
)

data class DriveBrowserUiState(
    val isLoading: Boolean = false,
    val files: List<DriveFileItem> = emptyList(),
    val searchQuery: String = "",
    val onlyTacticalFiles: Boolean = true,
    val pendingDeleteFile: DriveFileItem? = null,
    val pendingOverwrite: PendingDriveOverwrite? = null
)

class HomeViewModel(
    private val projectUseCases: ProjectUseCases,
    private val settingsRepository: SettingsRepository,
    private val driveAuthManager: GoogleDriveAuthManager
) : ViewModel() {

    val projectSummaries: StateFlow<List<ProjectSummary>> = projectUseCases.observeSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customSymbols: StateFlow<List<TacticalSymbol>> = projectUseCases.observeCustomSymbols()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val driveAuthState: StateFlow<GoogleDriveAuthState> = driveAuthManager.authState

    private val _driveUiState = MutableStateFlow(DriveBrowserUiState())
    val driveUiState: StateFlow<DriveBrowserUiState> = _driveUiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            projectUseCases.ensureStarterSampleIfEmpty()
        }
    }

    fun updateSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun createProject(name: String, lat: Double, lng: Double, mapType: MapType, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val created = projectUseCases.createNewProject(
                name = name,
                locationLabel = String.format("%.4f, %.4f", lat, lng),
                centerLat = lat,
                centerLng = lng,
                mapType = mapType
            )
            onCreated(created.id)
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            projectUseCases.renameProject(projectId, newName)
            _statusMessage.value = "تمت إعادة تسمية المشروع"
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            projectUseCases.duplicateProject(projectId)
            _statusMessage.value = "تم نسخ المشروع محليًا"
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            projectUseCases.deleteProject(projectId)
            _statusMessage.value = "تم حذف المشروع"
        }
    }

    fun importProjectBytes(fileName: String, bytes: ByteArray, onImported: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                projectUseCases.importFromFileContent(fileName, bytes)
            }.onSuccess { imported ->
                _statusMessage.value = "تم استيراد: ${imported.name}"
                onImported(imported.id)
            }.onFailure { err ->
                _statusMessage.value = "تعذر الاستيراد: ${err.localizedMessage ?: "صيغة غير صالحة"}"
            }
        }
    }

    fun saveCustomSymbol(symbol: TacticalSymbol) {
        viewModelScope.launch {
            projectUseCases.saveCustomSymbol(symbol)
            _statusMessage.value = "تم حفظ الرمز في رموزي (My Symbols)"
        }
    }

    fun deleteCustomSymbol(symbolId: String) {
        viewModelScope.launch {
            projectUseCases.deleteCustomSymbol(symbolId)
            _statusMessage.value = "تم حذف الرمز المخصص"
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    // --- Google Drive Integration ---

    fun startGoogleDriveSignIn(
        activity: Activity,
        onNeedsResolution: (android.content.IntentSender) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = driveAuthManager.requestAuthorization(activity)) {
                is DriveAuthorizationOutcome.Authorized -> {
                    _statusMessage.value = "تم تسجيل الدخول إلى Google Drive بنجاح"
                    refreshDriveFiles()
                }
                is DriveAuthorizationOutcome.NeedsResolution -> {
                    onNeedsResolution(outcome.intentSender)
                }
                is DriveAuthorizationOutcome.Failed -> {
                    _statusMessage.value = outcome.message
                }
            }
        }
    }

    fun handleGoogleDriveSignInResult(activity: Activity, data: Intent?) {
        viewModelScope.launch {
            val ok = driveAuthManager.handleResolutionResult(activity, data)
            if (ok) {
                _statusMessage.value = "تم الاتصال بـ Google Drive"
                refreshDriveFiles()
            }
        }
    }

    fun signOutGoogleDrive() {
        viewModelScope.launch {
            driveAuthManager.signOut()
            _driveUiState.value = DriveBrowserUiState()
            _statusMessage.value = "تم تسجيل الخروج من Google Drive"
        }
    }

    fun updateDriveSearch(query: String) {
        _driveUiState.update { it.copy(searchQuery = query) }
    }

    fun toggleDriveOnlyTactical(onlyTactical: Boolean) {
        _driveUiState.update { it.copy(onlyTacticalFiles = onlyTactical) }
        refreshDriveFiles()
    }

    fun refreshDriveFiles() {
        val token = driveAuthManager.getAccessToken() ?: return
        val current = _driveUiState.value
        viewModelScope.launch {
            _driveUiState.update { it.copy(isLoading = true) }
            runCatching {
                GoogleDriveClient.listFiles(
                    accessToken = token,
                    searchQuery = current.searchQuery,
                    onlyTacticalFiles = current.onlyTacticalFiles
                )
            }.onSuccess { files ->
                _driveUiState.update { it.copy(isLoading = false, files = files) }
            }.onFailure { err ->
                handleDriveError(err)
            }
        }
    }

    fun importFileFromDrive(file: DriveFileItem, onImported: (String) -> Unit) {
        val token = driveAuthManager.getAccessToken()
        if (token == null) {
            _statusMessage.value = "يرجى تسجيل الدخول بحساب Google أولاً"
            return
        }
        viewModelScope.launch {
            _driveUiState.update { it.copy(isLoading = true) }
            runCatching {
                val bytes = GoogleDriveClient.downloadFileBytes(token, file.id)
                projectUseCases.importFromFileContent(file.name, bytes)
            }.onSuccess { imported ->
                _driveUiState.update { it.copy(isLoading = false) }
                _statusMessage.value = "تم استيراد ${imported.name} من Google Drive"
                onImported(imported.id)
            }.onFailure { err ->
                handleDriveError(err)
            }
        }
    }

    fun requestUploadProjectToDrive(projectId: String) {
        val token = driveAuthManager.getAccessToken()
        if (token == null) {
            _statusMessage.value = "يرجى تسجيل الدخول بحساب Google أولاً"
            return
        }
        viewModelScope.launch {
            _driveUiState.update { it.copy(isLoading = true) }
            runCatching {
                val exported = projectUseCases.exportProjectBundleJsonBytes(projectId)
                    ?: error("تعذر العثور على المشروع")
                val (fileName, bytes) = exported
                val existing = GoogleDriveClient.findExistingFileByName(token, fileName)
                if (existing != null) {
                    _driveUiState.update {
                        it.copy(
                            isLoading = false,
                            pendingOverwrite = PendingDriveOverwrite(
                                existingFile = existing,
                                fileName = fileName,
                                mimeType = "application/json",
                                contentBytes = bytes
                            )
                        )
                    }
                } else {
                    GoogleDriveClient.createFile(
                        accessToken = token,
                        name = fileName,
                        mimeType = "application/json",
                        contentBytes = bytes,
                        description = "TactPlan Tactical Map Project"
                    )
                    _driveUiState.update { it.copy(isLoading = false) }
                    _statusMessage.value = "تم رفع $fileName إلى Google Drive"
                    refreshDriveFiles()
                }
            }.onFailure { err ->
                handleDriveError(err)
            }
        }
    }

    fun confirmOverwriteOnDrive() {
        val pending = _driveUiState.value.pendingOverwrite ?: return
        val token = driveAuthManager.getAccessToken() ?: return
        _driveUiState.update { it.copy(pendingOverwrite = null, isLoading = true) }
        viewModelScope.launch {
            runCatching {
                GoogleDriveClient.updateFileContent(
                    accessToken = token,
                    fileId = pending.existingFile.id,
                    name = pending.fileName,
                    mimeType = pending.mimeType,
                    contentBytes = pending.contentBytes
                )
            }.onSuccess {
                _driveUiState.update { it.copy(isLoading = false) }
                _statusMessage.value = "تم تحديث ${pending.fileName} على Google Drive"
                refreshDriveFiles()
            }.onFailure { err ->
                handleDriveError(err)
            }
        }
    }

    fun dismissOverwriteOnDrive() {
        _driveUiState.update { it.copy(pendingOverwrite = null) }
    }

    fun requestDeleteFromDrive(file: DriveFileItem) {
        _driveUiState.update { it.copy(pendingDeleteFile = file) }
    }

    fun confirmDeleteFromDrive() {
        val file = _driveUiState.value.pendingDeleteFile ?: return
        val token = driveAuthManager.getAccessToken() ?: return
        _driveUiState.update { it.copy(pendingDeleteFile = null, isLoading = true) }
        viewModelScope.launch {
            runCatching {
                GoogleDriveClient.deleteFile(token, file.id)
            }.onSuccess {
                _driveUiState.update {
                    it.copy(
                        isLoading = false,
                        files = it.files.filterNot { f -> f.id == file.id }
                    )
                }
                _statusMessage.value = "تم حذف ${file.name} من Google Drive"
            }.onFailure { err ->
                handleDriveError(err)
            }
        }
    }

    fun dismissDeleteFromDrive() {
        _driveUiState.update { it.copy(pendingDeleteFile = null) }
    }

    private fun handleDriveError(err: Throwable) {
        _driveUiState.update { it.copy(isLoading = false) }
        if (err is GoogleDriveApiException && err.statusCode == 401) {
            driveAuthManager.markTokenExpired(err.message)
        }
        _statusMessage.value = err.localizedMessage ?: "تعذر تنفيذ عملية Google Drive"
    }
}
