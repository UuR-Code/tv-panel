package com.tvpanel.data

import com.tvpanel.str
import com.tvpanel.R
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/** Görüntüyü telefona kaydeder ve nereye kaydedildiğini döner. */
object Gallery {
    fun save(context: Context, image: File): String {
        val name = "tv-${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // Android 8-9: galeri izni istememek için uygulamanın kendi klasörü.
            val target = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), name)
            image.copyTo(target)
            return target.path
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TvPanel")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException(str(R.string.gallery_failed))
        val output = resolver.openOutputStream(uri) ?: throw IllegalStateException(str(R.string.gallery_failed))
        output.use { out -> image.inputStream().use { it.copyTo(out) } }
        return str(R.string.gallery_place)
    }
}
