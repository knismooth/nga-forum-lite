package com.nga.forumlite.core.common

/** 全局 UI 状态（feature 层统一约定，架构说明 ViewModel(StateFlow<UiState>)） */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>

    data class Data<T>(
        val value: T,
    ) : UiState<T>

    data class Error(
        val message: String,
    ) : UiState<Nothing>

    companion object {
        fun <T> loading(): UiState<T> = Loading

        fun <T> data(value: T): UiState<T> = Data(value)

        fun <T> error(message: String): UiState<T> = Error(message)
    }
}
