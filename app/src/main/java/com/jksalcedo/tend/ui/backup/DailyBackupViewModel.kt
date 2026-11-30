package com.jksalcedo.tend.ui.backup

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jksalcedo.tend.data.backup.DailyBackupManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

class DailyBackupViewModel(private val backup: DailyBackupManager) : ViewModel() {
    enum class SaveState { Idle, Saving, Saved, Failed }

    private val _saveState = MutableStateFlow(SaveState.Idle)
    val saveState = _saveState.asStateFlow()

    val settings = backup.settings.map { Result.success(it) }.catch { error ->
        if (error !is IOException) throw error
        Log.w("DailyBackupViewModel", "Could not read backup settings", error)
        emit(Result.failure(error))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), null)

    fun save(enabled: Boolean, folder: Uri?, keepCount: Int) {
        if (_saveState.value == SaveState.Saving) return
        _saveState.value = SaveState.Saving
        viewModelScope.launch {
            try {
                backup.saveSettings(enabled, folder, keepCount)
                _saveState.value = SaveState.Saved
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("DailyBackupViewModel", "Could not save backup settings", e)
                _saveState.value = SaveState.Failed
            }
        }
    }

    fun clearSaveResult() {
        _saveState.value = SaveState.Idle
    }
}
