package com.mops1k.smotrishka.tv.core.data.di

import javax.inject.Qualifier

/**
 * Квалификатор отдельного HTTP-клиента портала медиатеки.
 *
 * Запросы медиатеки интерактивные и должны быстро завершаться по таймауту, поэтому им нельзя
 * общий клиент с длинными таймаутами загрузки программы передач.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.VALUE_PARAMETER)
annotation class VodHttpClient
