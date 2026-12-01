package com.nispax.lockd

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nispax.lockd.data.AppCatalogRepository
import com.nispax.lockd.data.LaunchableApp
import com.nispax.lockd.data.LockdSettings
import com.nispax.lockd.service.AccessibilityPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
    val settings: LockdSettings = LockdSettings(),
    val apps: List<LaunchableApp> = emptyList(),
    val accessibilityEnabled: Boolean = false,
    val loadingApps: Boolean = true
)

class LockdViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = application.lockdRepository
    private val catalog = AppCatalogRepository(application)
    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.settings.collect { settings -> _state.update { it.copy(settings = settings) } }
        }
        refreshApps()
        refreshPermissions()
    }

    fun refreshApps() {
        viewModelScope.launch {
            _state.update { it.copy(loadingApps = true) }
            val apps = withContext(Dispatchers.IO) { catalog.loadLaunchableApps() }
            _state.update { it.copy(apps = apps, loadingApps = false) }
        }
    }

    fun refreshPermissions() {
        _state.update { it.copy(accessibilityEnabled = AccessibilityPermission.isEnabled(getApplication<Application>())) }
    }

    fun setPin(pin: String) {
        viewModelScope.launch(Dispatchers.Default) { repository.setPin(pin.toCharArray()) }
    }

    fun setLocked(packageName: String, locked: Boolean) {
        viewModelScope.launch { repository.setLocked(packageName, locked) }
    }

    fun acceptDisclosure() {
        viewModelScope.launch { repository.setDisclosureAccepted(true) }
    }

    fun setProtection(enabled: Boolean) {
        viewModelScope.launch { repository.setProtectionEnabled(enabled) }
    }

    fun revokeMonitoringConsent() {
        viewModelScope.launch { repository.revokeMonitoringConsent() }
    }
}
