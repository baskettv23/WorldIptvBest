package com.worldiptvbest.app.core.util

import com.worldiptvbest.app.core.net.ErrorMapper

/** Estado de carga genérico para la UI. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data object Idle : Load<Nothing>
    data class Success<T>(val data: T) : Load<T>
    data class Error(val message: String, val needsConfig: Boolean = false) : Load<Nothing>
}

fun <T> Result<T>.toLoad(): Load<T> = fold(
    onSuccess = { Load.Success(it) },
    onFailure = {
        Load.Error(
            ErrorMapper.message(it),
            needsConfig = it is com.worldiptvbest.app.core.net.MissingConfigException
        )
    }
)
