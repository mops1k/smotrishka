package com.mops1k.smotrishka.tv.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * Текущий размер шрифта интерфейса (решение Александра 09.11.2026).
 *
 * Значение задаётся в настройках и раздаётся от корня приложения, а применяется экранами
 * через [WithAppFontScale]: так меню плеера можно оставить обычного размера.
 */
val LocalFontScale = compositionLocalOf { 1f }

/**
 * Системный масштаб шрифта Android до применения настройки приложения.
 *
 * `null` — значение ещё не передано корнем: берётся из текущей [LocalDensity].
 */
val LocalSystemFontScale = compositionLocalOf<Float?> { null }

/**
 * Итоговый масштаб текста: системная настройка Android умножается на выбранный в приложении.
 *
 * @param systemScale системный масштаб шрифта;
 * @param appScale выбранный в приложении масштаб.
 */
internal fun effectiveFontScale(systemScale: Float, appScale: Float): Float = systemScale * appScale

/**
 * Масштабирует все тексты внутри на выбранный размер шрифта, сохраняя системный масштаб.
 *
 * @param content содержимое, тексты которого нужно масштабировать.
 */
@Composable
fun WithAppFontScale(content: @Composable () -> Unit) {
    val scale = LocalFontScale.current
    val density = LocalDensity.current
    val systemScale = LocalSystemFontScale.current ?: density.fontScale
    CompositionLocalProvider(
        LocalDensity provides Density(
            density.density,
            effectiveFontScale(systemScale, scale),
        ),
        content = content,
    )
}

/**
 * Возвращает обычный размер текста внутри: так меню плеера не зависит от настройки шрифта,
 * но системный масштаб Android продолжает учитываться.
 *
 * @param content содержимое, которое не масштабируется настройкой приложения.
 */
@Composable
fun WithoutFontScale(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val systemScale = LocalSystemFontScale.current ?: density.fontScale
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, systemScale),
        content = content,
    )
}
