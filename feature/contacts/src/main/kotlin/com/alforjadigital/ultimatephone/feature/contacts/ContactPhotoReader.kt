package com.alforjadigital.ultimatephone.feature.contacts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import com.alforjadigital.ultimatephone.core.contacts.VCardPhoto
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How a picture of some size becomes a square: scaled to [width] x [height], and from there the square at [left], [top]. */
internal data class SquareCrop(val width: Int, val height: Int, val left: Int, val top: Int, val side: Int)

/** The centre square of a picture, at most [max] wide and never enlarged. */
internal fun squareCrop(width: Int, height: Int, max: Int): SquareCrop {
    val shortest = minOf(width, height)
    val side = minOf(shortest, max)
    val scale = side.toFloat() / shortest
    val scaledWidth = maxOf(side, Math.round(width * scale))
    val scaledHeight = maxOf(side, Math.round(height * scale))
    return SquareCrop(scaledWidth, scaledHeight, (scaledWidth - side) / 2, (scaledHeight - side) / 2, side)
}

/** Reads the picture the user chose and makes it a contact photo: a square of a size the contacts database accepts. */
class ContactPhotoReader @Inject constructor(@ApplicationContext context: Context) {
    private val resolver = context.applicationContext.contentResolver

    /** Null when [uri] is not a picture that can be read. */
    suspend fun read(uri: Uri): VCardPhoto? = withContext(Dispatchers.IO) {
        try {
            val picture = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val crop = squareCrop(info.size.width, info.size.height, MAX_SIDE)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSize(crop.width, crop.height)
                decoder.crop = Rect(crop.left, crop.top, crop.left + crop.side, crop.top + crop.side)
            }
            val out = ByteArrayOutputStream()
            picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            VCardPhoto(out.toByteArray())
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private companion object {
        const val MAX_SIDE = 720
        const val QUALITY = 90
    }
}
