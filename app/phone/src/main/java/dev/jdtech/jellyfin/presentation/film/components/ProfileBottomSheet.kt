package dev.jdtech.jellyfin.presentation.film.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.memory.MemoryCache
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUser
import dev.jdtech.jellyfin.core.presentation.dummy.randomUserId
import dev.jdtech.jellyfin.core.presentation.session.LocalServerSession
import dev.jdtech.jellyfin.domain.common.model.UserId
import dev.jdtech.jellyfin.domain.common.model.toServerId
import dev.jdtech.jellyfin.domain.server.model.User
import dev.jdtech.jellyfin.presentation.components.UserAvatar
import dev.jdtech.jellyfin.presentation.setup.pin.SwitchPinDialog
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.setup.R as SetupR
import dev.jdtech.jellyfin.setup.presentation.quickconnect.QuickConnectApproveAction
import dev.jdtech.jellyfin.setup.presentation.quickconnect.QuickConnectApproveViewModel
import dev.jdtech.jellyfin.setup.presentation.users.UsersAction
import dev.jdtech.jellyfin.setup.presentation.users.UsersEvent
import dev.jdtech.jellyfin.setup.presentation.users.UsersState
import dev.jdtech.jellyfin.setup.presentation.users.UsersViewModel
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The profile sheet (#245): who is signed in, one tap to another user, add user, settings. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoilApi::class)
@Composable
fun ProfileBottomSheet(
    onSwitchServer: () -> Unit,
    onPublicUserClick: (username: String) -> Unit,
    onAddUser: () -> Unit,
    onSettings: () -> Unit,
    onUserSwitched: () -> Unit,
    onDismissRequest: () -> Unit,
    onUserImageUpdated: (UserId, String?) -> Unit = { _, _ -> },
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    viewModel: UsersViewModel = hiltViewModel(),
    quickConnectViewModel: QuickConnectApproveViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val quickConnectState by quickConnectViewModel.state.collectAsStateWithLifecycle()
    var approvingQuickConnect by rememberSaveable { mutableStateOf(false) }
    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val context = LocalContext.current
    val session = LocalServerSession.current
    val scope = rememberCoroutineScope()

    val photoPickerLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val decoded = decodeBitmapForCrop(context, uri)
                if (decoded != null) {
                    pendingCropBitmap?.recycle()
                    pendingCropBitmap = decoded
                } else {
                    Toast.makeText(context, "Could not open image", Toast.LENGTH_SHORT).show()
                }
            }
        }

    LaunchedEffect(true) {
        viewModel.loadUsers()
        quickConnectViewModel.load()
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is UsersEvent.NavigateToHome -> onUserSwitched()
            is UsersEvent.AvatarUpdated -> {
                val urls =
                    listOfNotNull(
                        event.oldImageTag?.let { session.userImageUrl(event.userId, it) },
                        event.newImageTag?.let { session.userImageUrl(event.userId, it) },
                    )
                if (urls.isNotEmpty()) {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            val loader = SingletonImageLoader.get(context)
                            for (url in urls) {
                                loader.memoryCache?.remove(MemoryCache.Key(url))
                                loader.diskCache?.remove(url)
                            }
                        }
                    }
                }
                onUserImageUpdated(event.userId, event.newImageTag)
            }
            is UsersEvent.AvatarUploadFailed -> {
                Toast.makeText(
                        context,
                        "Could not update profile photo",
                        Toast.LENGTH_SHORT,
                    )
                    .show()
            }
        }
    }

    ProfileBottomSheetLayout(
        state = state,
        onSwitchServer = onSwitchServer,
        onPublicUserClick = onPublicUserClick,
        onAddUser = onAddUser,
        onSettings = onSettings,
        onUserClick = { userId -> viewModel.onAction(UsersAction.OnUserClick(userId)) },
        onEditPhotoClick = { photoPickerLauncher.launch(arrayOf("image/*")) },
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        quickConnectAvailable = quickConnectState.available,
        onApproveQuickConnect = {
            quickConnectViewModel.onAction(QuickConnectApproveAction.OnReset)
            approvingQuickConnect = true
        },
    )

    pendingCropBitmap?.let { bitmap ->
        AvatarCropDialog(
            bitmap = bitmap,
            onConfirm = { cropRect ->
                pendingCropBitmap = null
                scope.launch {
                    val bytes =
                        try {
                            cropAndEncodeAvatar(bitmap, cropRect)
                        } finally {
                            bitmap.recycle()
                        }
                    viewModel.onAction(UsersAction.OnUploadUserImage(bytes, "image/jpeg"))
                }
            },
            onDismiss = {
                pendingCropBitmap = null
                bitmap.recycle()
            },
        )
    }

    // CE (#299)
    SwitchPinDialog(state = state, onAction = viewModel::onAction)

    // CE (#855)
    if (approvingQuickConnect) {
        QuickConnectApproveDialog(
            state = quickConnectState,
            onAction = quickConnectViewModel::onAction,
            onDismiss = {
                approvingQuickConnect = false
                quickConnectViewModel.onAction(QuickConnectApproveAction.OnReset)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileBottomSheetLayout(
    state: UsersState,
    onSwitchServer: () -> Unit,
    onPublicUserClick: (String) -> Unit,
    onAddUser: () -> Unit,
    onSettings: () -> Unit,
    onUserClick: (UserId) -> Unit,
    onDismissRequest: () -> Unit,
    onEditPhotoClick: () -> Unit = {},
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    /** CE (#855): the server has Quick Connect on, so the sheet offers to approve a code. */
    quickConnectAvailable: Boolean = false,
    onApproveQuickConnect: () -> Unit = {},
) {
    val currentUser = state.users.firstOrNull { it.id == state.currentUserId }
    val otherUsers = state.users.filter { it.id != state.currentUserId }

    ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = sheetState) {
        // #440: in a window too short for all of it, the sheet scrolls to Settings.
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = MaterialTheme.spacings.medium,
                        end = MaterialTheme.spacings.medium,
                        bottom = MaterialTheme.spacings.default,
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
        ) {
            if (currentUser != null) {
                Box(modifier = Modifier.size(96.dp)) {
                    UserAvatar(user = currentUser, size = 96.dp, current = false)
                    val badgeSize = 28.dp
                    val ring = 2.dp
                    Box(
                        modifier =
                            Modifier.align(Alignment.BottomEnd)
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    enabled = !state.isUploadingAvatar,
                                    onClickLabel = "Change profile photo",
                                    onClick = onEditPhotoClick,
                                ),
                        contentAlignment = Alignment.BottomEnd,
                    ) {
                        Box(
                            modifier =
                                Modifier.size(badgeSize + ring * 2)
                                    .background(MaterialTheme.colorScheme.surface, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier =
                                    Modifier.size(badgeSize)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.isUploadingAvatar) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(CoreR.drawable.ic_camera),
                                        contentDescription = "Change profile photo",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = currentUser.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.serverName ?: "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier.clip(MaterialTheme.shapes.small)
                            .clickable(onClick = onSwitchServer)
                            .padding(
                                horizontal = MaterialTheme.spacings.small,
                                vertical = MaterialTheme.spacings.extraSmall,
                            ),
                )
            }

            if (otherUsers.isNotEmpty() || state.publicUsers.isNotEmpty()) {
                Text(
                    text = stringResource(SetupR.string.ce_users_switch_user),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().padding(top = MaterialTheme.spacings.small),
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = MaterialTheme.spacings.small),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
                ) {
                    items(items = otherUsers, key = { "u-" + it.id }) { user ->
                        ProfileSheetUser(user = user, onClick = { onUserClick(user.id) })
                    }
                    if (otherUsers.isNotEmpty() && state.publicUsers.isNotEmpty()) {
                        item(key = "divider") { VerticalDivider(modifier = Modifier.height(48.dp)) }
                    }
                    items(items = state.publicUsers, key = { "p-" + it.id }) { user ->
                        ProfileSheetUser(
                            user = user,
                            subtitle = stringResource(SetupR.string.ce_users_sign_in),
                            onClick = { onPublicUserClick(user.name) },
                        )
                    }
                }
            }

            OutlinedButton(onClick = onAddUser, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(SetupR.string.users_btn_add_user))
            }
            if (quickConnectAvailable) {
                OutlinedButton(
                    onClick = onApproveQuickConnect,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(SetupR.string.ce_quick_connect_approve))
                }
            }
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(CoreR.string.title_settings))
            }
        }
    }
}

@Composable
private fun ProfileSheetUser(user: User, onClick: () -> Unit, subtitle: String? = null) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier.width(72.dp)
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onClick)
                .padding(vertical = MaterialTheme.spacings.extraSmall),
    ) {
        UserAvatar(user = user, size = 48.dp)
        Text(
            text = user.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = MaterialTheme.spacings.extraSmall),
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Preview
private fun ProfileBottomSheetPreview() {
    val other = User(id = randomUserId(), name = "Alice", serverId = "".toServerId())
    FindroidTheme {
        ProfileBottomSheetLayout(
            state =
                UsersState(
                    users = listOf(dummyUser, other),
                    publicUsers =
                        listOf(User(id = randomUserId(), name = "Bob", serverId = "".toServerId())),
                    serverName = "Jellyfin",
                    currentUserId = dummyUser.id,
                ),
            onSwitchServer = {},
            onPublicUserClick = {},
            onAddUser = {},
            onSettings = {},
            onUserClick = {},
            onDismissRequest = {},
            sheetState = rememberStandardBottomSheetState(initialValue = SheetValue.Expanded),
            quickConnectAvailable = true,
        )
    }
}
