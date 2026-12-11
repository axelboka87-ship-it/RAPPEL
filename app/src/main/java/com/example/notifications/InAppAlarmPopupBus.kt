package com.example.notifications

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class ActiveAlarmPopup(
    val taskId: Long,
    val slotIndex: Int,
    val slotMinute: Int,
    val taskTitle: String,
    val body: String,
    val isRelance: Boolean,
    val tagLabel: String?
)

/**
 * Bus léger permettant d'afficher une bannière pop-up non bloquante dans l'application
 * lorsqu'une alarme se déclenche alors que le téléphone est déverrouillé et l'app au premier plan.
 */
object InAppAlarmPopupBus {
    private val _activePopup = MutableStateFlow<ActiveAlarmPopup?>(null)
    val activePopup: StateFlow<ActiveAlarmPopup?> = _activePopup.asStateFlow()

    fun show(popup: ActiveAlarmPopup) {
        _activePopup.value = popup
    }

    fun dismissIfMatches(taskId: Long, slotMinute: Int = -1) {
        val current = _activePopup.value ?: return
        if (taskId <= 0L || (current.taskId == taskId && (slotMinute < 0 || current.slotMinute == slotMinute))) {
            _activePopup.value = null
        }
    }

    fun clear() {
        _activePopup.value = null
    }
}
