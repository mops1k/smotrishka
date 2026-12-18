package com.mops1k.smotrishka.tv.di

import javax.inject.Qualifier

/**
 * Квалификатор диспетчера файлового ввода-вывода.
 *
 * Чтение и запись документов через `ContentResolver`, а также операции с бэкапом уходят с
 * главного потока на IO; в тестах диспетчер подменяется, чтобы проверить это без реальных
 * задержек.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.VALUE_PARAMETER)
annotation class IoDispatcher
