package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.data.local.PhotoDao
import com.example.data.local.PhotoEntity
import com.example.data.model.EditRecipe
import com.example.data.model.ExifMetadata
import com.example.data.model.formatFilmDateStamp
import com.example.filmlab.FilmLabProcessor
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class PhotoRecord(
    val id: Long,
    val originalPath: String,
    val rawPath: String?,
    val thumbnailPath: String,
    val createdAtMillis: Long,
    val exif: ExifMetadata,
    val recipe: EditRecipe,
    val aspectRatio: String,
    val aiLabel: String?
)

class PhotoRepository(
    private val context: Context,
    private val photoDao: PhotoDao
) {
    private val moshi: Moshi = Moshi.Builder().build()
    private val recipeAdapter = moshi.adapter(EditRecipe::class.java)
    private val exifAdapter = moshi.adapter(ExifMetadata::class.java)

    private val originalsDir: File by lazy {
        File(context.filesDir, "originals").apply { mkdirs() }
    }
    private val thumbsDir: File by lazy {
        File(context.filesDir, "thumbs").apply { mkdirs() }
    }
    private val sharedDir: File by lazy {
        File(context.cacheDir, "shared").apply { mkdirs() }
    }

    val allPhotos: Flow<List<PhotoRecord>> = photoDao.observeAll().map { entities ->
        entities.map { entity -> entity.toRecord() }
    }

    fun createCaptureOutputFile(): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return File(originalsDir, "FRAMED_$stamp.jpg")
    }

    suspend fun saveCapturedPhoto(
        jpegFile: File,
        rawFile: File?,
        fallbackExif: ExifMetadata,
        aspectRatio: String,
        aiLabel: String?
    ): PhotoRecord = withContext(Dispatchers.IO) {
        val exif = extractExifFromFile(jpegFile, fallbackExif)
        val initialRecipe = EditRecipe(
            lookId = "Original",
            dateStampText = formatFilmDateStamp(exif.dateTakenMillis)
        )
        val thumbFile = File(thumbsDir, "thumb_${jpegFile.nameWithoutExtension}_${System.currentTimeMillis()}.jpg")
        generateThumbnail(jpegFile, thumbFile, initialRecipe, exif)

        val entity = PhotoEntity(
            originalPath = jpegFile.absolutePath,
            rawPath = rawFile?.absolutePath,
            thumbnailPath = thumbFile.absolutePath,
            createdAtMillis = exif.dateTakenMillis,
            exifJson = exifAdapter.toJson(exif),
            recipeJson = recipeAdapter.toJson(initialRecipe),
            aspectRatio = aspectRatio,
            aiLabel = aiLabel
        )
        val id = photoDao.insert(entity)
        entity.copy(id = id).toRecord()
    }

    suspend fun importFromGalleryUri(uri: Uri): PhotoRecord = withContext(Dispatchers.IO) {
        val destFile = createCaptureOutputFile()
        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Could not read selected gallery image.")

        // Normalize orientation into app-private original while preserving EXIF fields
        val exif = extractExifFromFile(destFile, ExifMetadata(dateTakenMillis = System.currentTimeMillis()))
        normalizeOrientationInPlace(destFile)

        val recipe = EditRecipe(
            lookId = "Original",
            dateStampText = formatFilmDateStamp(exif.dateTakenMillis)
        )
        val thumbFile = File(thumbsDir, "thumb_${destFile.nameWithoutExtension}.jpg")
        generateThumbnail(destFile, thumbFile, recipe, exif)

        val entity = PhotoEntity(
            originalPath = destFile.absolutePath,
            rawPath = null,
            thumbnailPath = thumbFile.absolutePath,
            createdAtMillis = exif.dateTakenMillis,
            exifJson = exifAdapter.toJson(exif),
            recipeJson = recipeAdapter.toJson(recipe),
            aspectRatio = "3:4",
            aiLabel = null
        )
        val id = photoDao.insert(entity)
        entity.copy(id = id).toRecord()
    }

    suspend fun getPhotoById(id: Long): PhotoRecord? = withContext(Dispatchers.IO) {
        photoDao.getById(id)?.toRecord()
    }

    suspend fun saveNonDestructiveRecipe(photo: PhotoRecord, recipe: EditRecipe): PhotoRecord =
        withContext(Dispatchers.IO) {
            val origFile = File(photo.originalPath)
            val newThumb = File(thumbsDir, "thumb_${photo.id}_${System.currentTimeMillis()}.jpg")
            if (origFile.exists()) {
                generateThumbnail(origFile, newThumb, recipe, photo.exif)
                // Clean up old thumbnail file
                File(photo.thumbnailPath).takeIf { it.exists() && it.absolutePath != newThumb.absolutePath }?.delete()
            }
            val recipeJson = recipeAdapter.toJson(recipe)
            photoDao.updateRecipeAndThumbnail(photo.id, recipeJson, newThumb.absolutePath)
            photo.copy(recipe = recipe, thumbnailPath = newThumb.absolutePath)
        }

    suspend fun deletePhoto(photo: PhotoRecord) = withContext(Dispatchers.IO) {
        photoDao.deleteById(photo.id)
        File(photo.originalPath).takeIf { it.exists() }?.delete()
        photo.rawPath?.let { File(it).takeIf { f -> f.exists() }?.delete() }
        File(photo.thumbnailPath).takeIf { it.exists() }?.delete()
    }

    suspend fun loadPreviewBitmap(photoPath: String, maxDimension: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            decodeSampledBitmap(photoPath, maxDimension)
        }

    suspend fun exportToCameraRoll(photo: PhotoRecord, recipe: EditRecipe): Uri =
        withContext(Dispatchers.IO) {
            val source = decodeSampledBitmap(photo.originalPath, 2400)
                ?: throw IllegalStateException("Original image file missing.")
            val rendered = FilmLabProcessor.renderFullOutput(source, recipe, photo.exif, includeFrame = true)
            if (rendered !== source) source.recycle()

            val fileName = "FRAMED_${recipe.lookId}_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Framed")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Failed to create MediaStore entry.")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    rendered.compress(Bitmap.CompressFormat.JPEG, 95, out)
                } ?: throw IllegalStateException("Failed to open MediaStore output stream.")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                }
            } finally {
                rendered.recycle()
            }
            uri
        }

    suspend fun renderShareFileUri(photo: PhotoRecord, recipe: EditRecipe): Uri =
        withContext(Dispatchers.IO) {
            val source = decodeSampledBitmap(photo.originalPath, 2048)
                ?: throw IllegalStateException("Original image file missing.")
            val rendered = FilmLabProcessor.renderFullOutput(source, recipe, photo.exif, includeFrame = true)
            if (rendered !== source) source.recycle()

            val shareFile = File(sharedDir, "framed_share_${System.currentTimeMillis()}.jpg")
            try {
                shareFile.outputStream().use { out ->
                    rendered.compress(Bitmap.CompressFormat.JPEG, 94, out)
                }
            } finally {
                rendered.recycle()
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
        }

    private fun generateThumbnail(sourceFile: File, destThumb: File, recipe: EditRecipe, exif: ExifMetadata) {
        val small = decodeSampledBitmap(sourceFile.absolutePath, 420) ?: return
        val developed = FilmLabProcessor.renderFullOutput(small, recipe, exif, includeFrame = true)
        if (developed !== small) small.recycle()
        destThumb.parentFile?.mkdirs()
        destThumb.outputStream().use { out ->
            developed.compress(Bitmap.CompressFormat.JPEG, 86, out)
        }
        developed.recycle()
    }

    private fun decodeSampledBitmap(path: String, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        var sample = 1
        while (maxOf(opts.outWidth / sample, opts.outHeight / sample) > maxDim * 2) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: return null

        val maxSide = maxOf(decoded.width, decoded.height)
        if (maxSide <= maxDim) return decoded
        val scale = maxDim.toFloat() / maxSide.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).roundToInt().coerceAtLeast(1),
            (decoded.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun normalizeOrientationInPlace(file: File) {
        try {
            val exif = ExifInterface(file.absolutePath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val rotation = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (rotation == 0f) return
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return
            val m = Matrix().apply { postRotate(rotation) }
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (rotated !== bmp) bmp.recycle()
            file.outputStream().use { out -> rotated.compress(Bitmap.CompressFormat.JPEG, 96, out) }
            rotated.recycle()
        } catch (_: Exception) {
            // Leave file intact if orientation normalization fails
        }
    }

    private fun extractExifFromFile(file: File, fallback: ExifMetadata): ExifMetadata {
        return try {
            val exif = ExifInterface(file.absolutePath)
            val focal35 = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0)
            val focalRaw = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
            val focalStr = when {
                focal35 > 0 -> "${focal35}mm"
                focalRaw > 0.0 -> "${(focalRaw * 5.2).roundToInt().coerceIn(13, 200)}mm"
                else -> fallback.focalLengthMm
            }
            val fNum = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
            val apertureStr = if (fNum > 0.0) String.format(Locale.US, "f/%.1f", fNum) else fallback.aperture

            val expSec = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
            val shutterStr = when {
                expSec >= 0.5 -> String.format(Locale.US, "%.1fs", expSec)
                expSec > 0.0 -> "1/${(1.0 / expSec).roundToInt().coerceAtLeast(1)}s"
                else -> fallback.shutterSpeed
            }

            val isoVal = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0)
            val isoStr = if (isoVal > 0) "ISO $isoVal" else fallback.iso

            val make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty().trim()
            val model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty().trim()
            val deviceStr = listOf(make, model).filter { it.isNotEmpty() }.joinToString(" ")
                .uppercase(Locale.US)
                .ifEmpty { fallback.deviceModel }

            val dateStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            val parsedMillis = dateStr?.let {
                try {
                    SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(it)?.time
                } catch (_: Exception) {
                    null
                }
            } ?: fallback.dateTakenMillis

            val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, fallback.width)
            val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, fallback.height)

            fallback.copy(
                focalLengthMm = focalStr,
                aperture = apertureStr,
                shutterSpeed = shutterStr,
                iso = isoStr,
                deviceModel = deviceStr,
                dateTakenMillis = parsedMillis,
                width = w,
                height = h
            )
        } catch (_: Exception) {
            fallback
        }
    }

    private fun PhotoEntity.toRecord(): PhotoRecord {
        val parsedRecipe = try {
            recipeAdapter.fromJson(recipeJson)
        } catch (_: Exception) {
            null
        } ?: EditRecipe(dateStampText = formatFilmDateStamp(createdAtMillis))

        val parsedExif = try {
            exifAdapter.fromJson(exifJson)
        } catch (_: Exception) {
            null
        } ?: ExifMetadata(dateTakenMillis = createdAtMillis)

        return PhotoRecord(
            id = id,
            originalPath = originalPath,
            rawPath = rawPath,
            thumbnailPath = thumbnailPath,
            createdAtMillis = createdAtMillis,
            exif = parsedExif,
            recipe = parsedRecipe,
            aspectRatio = aspectRatio,
            aiLabel = aiLabel
        )
    }
}
