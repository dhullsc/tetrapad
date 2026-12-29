package io.github.tetrapad.web

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes

private var current: Toast? = null

/** Shows a short message in place of the previous one, so that repeated ones don't queue up. */
internal fun Context.toast(@StringRes text: Int) {
    current?.cancel()
    current = Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).also(Toast::show)
}
