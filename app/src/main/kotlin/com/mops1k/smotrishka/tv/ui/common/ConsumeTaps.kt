package com.mops1k.smotrishka.tv.ui.common

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Поглощает касания на контейнере, чтобы они не доходили до кликабельной подложки диалога.
 *
 * Нужен содержимому диалога: без него нажатие на сам диалог (не на кнопку или поле)
 * всплывает к scrim и закрывает окно.
 */
fun Modifier.consumeTaps(): Modifier = pointerInput(Unit) { detectTapGestures { } }
