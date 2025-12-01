package io.github.xororz.localdream.utils

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Utility class for model conversion operations.
 * Provides functionality to export model files to a zip archive.
 */
object ModelConverter {
    
    private const val BUFFER_SIZE = 65536 // 64KB buffer for better performance with large files
    
    /**
     * Export model files from a model directory to a zip file.
     * 
     * @param context The Android context
     * @param modelId The ID of the model to export
     * @param outputFileName The name for the output zip file (without extension)
     * @param onProgress Callback for progress updates
     * @return The URI of the created zip file, or null if export failed
     */
    suspend fun exportModelToZip(
        context: Context,
        modelId: String,
        outputFileName: String,
        onProgress: (String) -> Unit
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val modelsDir = File(context.filesDir, "models")
            val modelDir = File(modelsDir, modelId)
            
            if (!modelDir.exists() || !modelDir.isDirectory) {
                onProgress("Model directory not found")
                return@withContext null
            }
            
            val files = modelDir.listFiles() ?: run {
                onProgress("No files found in model directory")
                return@withContext null
            }
            
            // Filter files to include in the zip
            val filesToZip = files.filter { file ->
                file.isFile && isModelFile(file.name)
            }
            
            if (filesToZip.isEmpty()) {
                onProgress("No model files found to export")
                return@withContext null
            }
            
            // Create output directory in app's external files directory
            // This is accessible without special permissions and survives app uninstall
            val externalFilesDir = context.getExternalFilesDir(null)
            if (externalFilesDir == null) {
                onProgress("External storage not available")
                return@withContext null
            }
            
            val localDreamDir = File(externalFilesDir, "exports")
            if (!localDreamDir.exists() && !localDreamDir.mkdirs()) {
                onProgress("Failed to create export directory")
                return@withContext null
            }
            
            val zipFile = File(localDreamDir, "${outputFileName}.zip")
            
            onProgress("Creating zip file...")
            
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zipOut ->
                filesToZip.forEachIndexed { index, file ->
                    onProgress("Adding ${file.name} (${index + 1}/${filesToZip.size})")
                    
                    val entry = ZipEntry(file.name)
                    zipOut.putNextEntry(entry)
                    
                    FileInputStream(file).use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            zipOut.write(buffer, 0, bytesRead)
                        }
                    }
                    
                    zipOut.closeEntry()
                }
            }
            
            onProgress("Export complete!")
            return@withContext Uri.fromFile(zipFile)
            
        } catch (e: Exception) {
            android.util.Log.e("ModelConverter", "Export failed", e)
            onProgress("Export failed: ${e.message}")
            return@withContext null
        }
    }
    
    /**
     * Check if a file is a model file that should be included in export.
     */
    private fun isModelFile(fileName: String): Boolean {
        val modelExtensions = listOf(".mnn", ".bin", ".json", ".patch")
        val modelPrefixes = listOf(
            "unet", "vae_decoder", "vae_encoder", "clip", "tokenizer",
            "pos_emb", "token_emb"
        )
        
        // Check by extension
        if (modelExtensions.any { fileName.endsWith(it, ignoreCase = true) }) {
            return true
        }
        
        // Check by prefix for common model files
        if (modelPrefixes.any { fileName.startsWith(it, ignoreCase = true) }) {
            return true
        }
        
        return false
    }
    
    /**
     * Get a list of exportable model files from a model directory.
     */
    suspend fun getExportableFiles(
        context: Context,
        modelId: String
    ): List<File> = withContext(Dispatchers.IO) {
        val modelsDir = File(context.filesDir, "models")
        val modelDir = File(modelsDir, modelId)
        
        if (!modelDir.exists() || !modelDir.isDirectory) {
            return@withContext emptyList()
        }
        
        val files = modelDir.listFiles() ?: return@withContext emptyList()
        
        files.filter { file ->
            file.isFile && isModelFile(file.name)
        }
    }
}
