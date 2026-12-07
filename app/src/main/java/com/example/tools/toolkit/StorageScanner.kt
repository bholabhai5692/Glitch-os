package com.example.tools.toolkit

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

data class StorageFile(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long
)

data class StorageScanResult(
    val files: List<StorageFile>,
    val duplicateGroups: List<List<StorageFile>>,
    val visitedFileCount: Int,
    val truncated: Boolean
)

object StorageScanner {
    suspend fun scan(
        context: Context,
        treeUri: Uri,
        minSizeBytes: Long,
        includeHidden: Boolean,
        recursive: Boolean,
        findDuplicates: Boolean = false,
        maxEntries: Int = 5_000
    ): StorageScanResult = withContext(Dispatchers.IO) {
        require(minSizeBytes >= 0) { "Minimum file size cannot be negative." }
        require(maxEntries > 0) { "Maximum entries must be positive." }

        val resolver = context.contentResolver
        val pendingDirectories = ArrayDeque<String>()
        pendingDirectories.add(DocumentsContract.getTreeDocumentId(treeUri))
        val matchingFiles = mutableListOf<StorageFile>()
        val duplicateGroups = mutableListOf<List<StorageFile>>()
        var visitedFileCount = 0
        var visitedEntryCount = 0
        var truncated = false

        while (pendingDirectories.isNotEmpty()) {
            coroutineContext.ensureActive()
            val parentId = pendingDirectories.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            val cursor = resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE
                ),
                null,
                null,
                null
            ) ?: throw IOException("The selected folder could not be read.")

            cursor.use {
                val idColumn = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameColumn = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeColumn = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeColumn = it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)

                while (it.moveToNext()) {
                    coroutineContext.ensureActive()
                    visitedEntryCount++
                    if (visitedEntryCount > maxEntries) {
                        truncated = true
                        break
                    }

                    val documentId = it.getString(idColumn) ?: continue
                    val name = it.getString(nameColumn).orEmpty()
                    val isHidden = name.startsWith('.')
                    if (isHidden && !includeHidden) continue

                    val mimeType = it.getString(mimeColumn)
                    if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (recursive) pendingDirectories.add(documentId)
                        continue
                    }

                    visitedFileCount++
                    val size = if (it.isNull(sizeColumn)) {
                        queryDocumentSize(context, DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId))
                    } else {
                        it.getLong(sizeColumn)
                    }
                    if (size >= minSizeBytes) {
                        matchingFiles += StorageFile(
                            uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId),
                            name = name,
                            sizeBytes = size
                        )
                    }
                }
            }
            if (truncated) break
        }

        if (findDuplicates) {
            matchingFiles.groupBy(StorageFile::sizeBytes)
                .values
                .filter { it.size > 1 }
                .forEach { sameSizeFiles ->
                    val filesByHash = mutableMapOf<String, MutableList<StorageFile>>()
                    sameSizeFiles.forEach { file ->
                        coroutineContext.ensureActive()
                        val digest = sha256(context, file.uri)
                        filesByHash.getOrPut(digest) { mutableListOf() }.add(file)
                    }
                    duplicateGroups += filesByHash.values.filter { it.size > 1 }
                }
        }

        StorageScanResult(
            files = matchingFiles.sortedByDescending(StorageFile::sizeBytes),
            duplicateGroups = duplicateGroups,
            visitedFileCount = visitedFileCount,
            truncated = truncated
        )
    }

    private suspend fun sha256(context: Context, uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("A selected file could not be opened for duplicate checking.")
        val digest = MessageDigest.getInstance("SHA-256")
        input.use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                coroutineContext.ensureActive()
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte ->
            "%02x".format(java.util.Locale.ROOT, byte.toInt() and 0xff)
        }
    }

    private fun queryDocumentSize(context: Context, uri: Uri): Long {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst() && sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                return cursor.getLong(sizeColumn)
            }
        }
        return -1L
    }
}
