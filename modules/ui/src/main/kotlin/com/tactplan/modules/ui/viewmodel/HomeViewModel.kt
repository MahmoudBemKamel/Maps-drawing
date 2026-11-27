package com.tactplan.modules.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tactplan.core.model.*
import com.tactplan.modules.database.SettingsRepository
import com.tactplan.modules.project.ProjectUseCases
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class HomeViewModel(
    private val projectUseCases: ProjectUseCases,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val projectSummaries: StateFlow<List<ProjectSummary>> = projectUseCases.observeSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val customSymbols: StateFlow<List<TacticalSymbol>> = projectUseCases.observeCustomSymbols()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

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
}
