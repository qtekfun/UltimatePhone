package com.alforjadigital.ultimatephone.favorites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import com.alforjadigital.ultimatephone.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject

/** The round picture of a favorite: its photo or its initial. */
class FavoritePictures @Inject constructor(@ApplicationContext private val context: Context) {
    fun of(favorite: Favorite): Bitmap {
        val picture = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val photo = favorite.photoThumbUri?.let(::photo)
        if (photo != null) drawPhoto(canvas, photo) else drawInitial(canvas, initialOf(favorite.name))
        return picture
    }

    private fun drawPhoto(canvas: Canvas, photo: Bitmap) {
        val scale = SIDE.toFloat() / minOf(photo.width, photo.height)
        val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate((SIDE - photo.width * scale) / 2, (SIDE - photo.height * scale) / 2)
            }
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = shader
        canvas.drawCircle(CENTRE, CENTRE, CENTRE, paint)
    }

    private fun drawInitial(canvas: Canvas, initial: String) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = context.getColor(R.color.widget_avatar)
        canvas.drawCircle(CENTRE, CENTRE, CENTRE, paint)
        paint.color = context.getColor(R.color.widget_avatar_text)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = SIDE / 2f
        canvas.drawText(initial, CENTRE, CENTRE - (paint.ascent() + paint.descent()) / 2, paint)
    }

    private fun photo(uri: String): Bitmap? = try {
        context.contentResolver.openInputStream(Uri.parse(uri))?.use(BitmapFactory::decodeStream)
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private companion object {
        /** The size contact thumbnails have. */
        const val SIDE = 96
        const val CENTRE = SIDE / 2f
    }
}
