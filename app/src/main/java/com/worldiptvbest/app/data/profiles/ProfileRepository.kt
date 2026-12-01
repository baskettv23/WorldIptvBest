package com.worldiptvbest.app.data.profiles

import androidx.room.withTransaction
import com.worldiptvbest.app.data.db.AppDatabase
import com.worldiptvbest.app.data.db.ProfileEntity
import com.worldiptvbest.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn

object ProfileStyle {
    /** Paquetes de emojis para los avatares, por categoría. */
    val categories: List<Pair<String, List<String>>> = listOf(
        "🔥 Épicos" to listOf(
            "😎", "🔥", "⚡", "👑", "💎", "🏆", "🎯", "🌟", "💥", "🌋", "🌊", "❄️", "🌈", "🌪️",
            "🥷", "🦸", "🦹", "🧙", "🧛", "🧟", "💀", "👻", "😈", "👹", "🤠", "🤯", "🥶", "🤑"
        ),
        "⚽ Deportes" to listOf(
            "⚽", "🏀", "🏈", "⚾", "🥎", "🎾", "🏐", "🏉", "🥏", "🎱", "🏓", "🏸", "🏒", "🏏",
            "⛳", "🥊", "🥋", "🤼", "🏋️", "🚴", "🏄", "🏊", "⛷️", "🏂", "🛹", "🏁", "🏎️", "🥇"
        ),
        "🚀 Galaxia" to listOf(
            "🚀", "🛸", "👽", "👾", "🤖", "🪐", "🌌", "🌠", "☄️", "🌑", "🌕", "⭐", "💫", "🔭",
            "🛰️", "🧑‍🚀", "⚔️", "🗡️", "🛡️", "🦾", "🌀", "🔮", "🧿", "🕳️"
        ),
        "🦁 Animales" to listOf(
            "🦁", "🐯", "🐺", "🦊", "🐻", "🐼", "🐨", "🐸", "🐵", "🦍", "🦅", "🦉", "🦈", "🐬",
            "🐙", "🦂", "🐍", "🐊", "🦖", "🦕", "🐉", "🐲", "🦄", "🐆", "🦏", "🐘", "🐝", "🦋"
        ),
        "🎮 Gaming" to listOf(
            "🎮", "🕹️", "👾", "🎲", "🧩", "🎰", "🃏", "🎬", "🍿", "🎧", "🎸", "🥁", "🎤", "📺",
            "🤡", "🎃", "🥳", "🤩", "😜", "🫡", "🤓", "😤", "👊", "✌️", "🤘", "👏", "💪", "🙌"
        ),
        "🍕 Comida" to listOf(
            "🍕", "🍔", "🌮", "🌯", "🍟", "🌭", "🍩", "🍪", "🍦", "🥑", "🌶️", "🍓", "🍉", "🥥",
            "☕", "🧃", "🍣", "🍜", "🥐", "🧁"
        ),
        "🇵🇷 Banderas" to listOf(
            "🇵🇷", "🇺🇸", "🇩🇴", "🇲🇽", "🇪🇸", "🇨🇴", "🇻🇪", "🇦🇷", "🇧🇷", "🇨🇺", "🇵🇪", "🇨🇱",
            "🇯🇵", "🇰🇷", "🇮🇹", "🇫🇷", "🇬🇧", "🏴‍☠️", "🏳️‍🌈"
        )
    )

    val emojis: List<String> = categories.flatMap { it.second }

    /** Colores de fondo para los avatares (ARGB). */
    val colors = listOf(
        0xFF1E90FFL, 0xFF7B2FF7L, 0xFFFF3B5CL, 0xFFFF8A00L, 0xFF00C853L,
        0xFF00BFA5L, 0xFFFF4FA3L, 0xFFFFC400L, 0xFF5C6BC0L, 0xFF263238L
    )
}

class ProfileRepository(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    scope: CoroutineScope
) {
    val profiles: Flow<List<ProfileEntity>> = db.profiles().observeAll()

    /** Id del perfil activo; si el guardado ya no existe se usa el primero. */
    val activeId: StateFlow<Long> = combine(settings.activeProfileId, profiles) { id, list ->
        if (list.isEmpty() || list.any { it.id == id }) id else list.first().id
    }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, 1L)

    val active: Flow<ProfileEntity?> = combine(activeId, profiles) { id, list -> list.firstOrNull { it.id == id } }

    suspend fun currentId(): Long {
        val list = db.profiles().getAll()
        val saved = settings.activeProfileId.first()
        return if (list.isEmpty() || list.any { it.id == saved }) saved else list.first().id
    }

    /** Crea el perfil «Principal» si no hay ninguno (instalación nueva). */
    suspend fun ensureDefault() {
        if (db.profiles().count() == 0) {
            val id = db.profiles().insert(ProfileEntity(name = "Principal", emoji = "😎", color = AppDatabase.DEFAULT_PROFILE_COLOR))
            settings.setActiveProfile(id)
        }
    }

    suspend fun select(id: Long) = settings.setActiveProfile(id)

    suspend fun create(name: String, emoji: String, color: Long): Long =
        db.profiles().insert(ProfileEntity(name = name.trim().ifBlank { "Perfil" }.take(20), emoji = emoji, color = color))

    suspend fun update(p: ProfileEntity) = db.profiles().update(p.copy(name = p.name.trim().ifBlank { "Perfil" }.take(20)))

    /** Borra un perfil con sus favoritos e historial. Nunca borra el último. */
    suspend fun delete(id: Long): Boolean {
        if (db.profiles().count() <= 1) return false
        db.withTransaction {
            db.favorites().deleteForProfile(id)
            db.history().clear(id)
            db.profiles().delete(id)
        }
        if (currentId() == id) db.profiles().getAll().firstOrNull()?.let { select(it.id) }
        return true
    }

    suspend fun getAll() = db.profiles().getAll()
}
