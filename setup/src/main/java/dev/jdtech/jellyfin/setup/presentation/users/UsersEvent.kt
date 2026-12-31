package dev.jdtech.jellyfin.setup.presentation.users

import dev.jdtech.jellyfin.domain.common.model.UserId

sealed interface UsersEvent {
    data object NavigateToHome : UsersEvent

    data class AvatarUpdated(
        val userId: UserId,
        val oldImageTag: String?,
        val newImageTag: String?,
    ) : UsersEvent

    data object AvatarUploadFailed : UsersEvent
}
