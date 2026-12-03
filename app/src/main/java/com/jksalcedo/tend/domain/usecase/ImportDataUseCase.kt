package com.jksalcedo.tend.domain.usecase

import com.jksalcedo.tend.domain.repository.BackupRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

class ImportDataUseCase(private val repository: BackupRepository) {
    suspend operator fun invoke(inputStream: InputStream) = withContext(Dispatchers.IO) {
        inputStream.bufferedReader().use { repository.importBackup(it) }
    }
}
