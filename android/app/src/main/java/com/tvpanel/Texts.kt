package com.tvpanel

import android.content.Context

/** Ekran dışı sınıfların da dil dosyasındaki metinlere erişebilmesi için. */
object Texts {
    lateinit var context: Context
}

fun str(id: Int, vararg args: Any): String = Texts.context.getString(id, *args)
