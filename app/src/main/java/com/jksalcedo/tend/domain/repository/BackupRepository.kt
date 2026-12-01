package com.jksalcedo.tend.domain.repository

import java.io.Reader
import java.io.Writer

interface BackupRepository {
    suspend fun exportBackup(writer: Writer)
    suspend fun importBackup(reader: Reader)
}
