package com.jksalcedo.tend.domain.usecase

import com.jksalcedo.tend.domain.repository.BackupRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream

class ExportDataUseCase(private val repository: BackupRepository) {
    suspend operator fun invoke(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        outputStream.bufferedWriter().use { repository.exportBackup(it) }
    }
}
