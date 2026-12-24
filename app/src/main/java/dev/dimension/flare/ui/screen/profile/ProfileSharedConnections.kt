package dev.dimension.flare.ui.screen.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.component.AvatarComponent
import dev.dimension.flare.ui.component.status.AdaptiveCard
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.model.UiState
import dev.dimension.flare.ui.presenter.invoke
import dev.dimension.flare.ui.presenter.profile.ProfileSharedConnectionsPresenter
import dev.dimension.flare.ui.presenter.profile.SharedConnectionCategory
import dev.dimension.flare.ui.theme.screenHorizontalPadding
import moe.tlaster.precompose.molecule.producePresenter

/** Shown directly beneath the profile header, on both compact and wide layouts. */
@Composable
internal fun ProfileSharedConnections(
    accountType: AccountType,
    targetUser: MicroBlogKey,
    onUserClick: (MicroBlogKey) -> Unit,
) {
    if (accountType !is AccountType.Specific || accountType.accountKey == targetUser) return

    val result by producePresenter("profile_shared_${accountType}_${targetUser}") {
        remember(accountType, targetUser) {
            ProfileSharedConnectionsPresenter(accountType, targetUser)
        }.invoke()
    }

    val visibleState = result
    if (visibleState is UiState.Success && !visibleState.data.supported) return

    AdaptiveCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = screenHorizontalPadding, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Gemeenschappelijk", style = MaterialTheme.typography.titleMedium)
            when (val state = result) {
                is UiState.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                        Text("Volgers en gevolgde accounts vergelijken…")
                    }
                }
                is UiState.Error -> {
                    Text("Gemeenschappelijke accounts kunnen nu niet worden opgehaald.")
                }
                is UiState.Success -> {
                    SharedAccountsLine(
                        title = "Jullie volgen allebei",
                        category = state.data.commonFollowing,
                        onUserClick = onUserClick,
                    )
                    SharedAccountsLine(
                        title = "Volgen jullie allebei",
                        category = state.data.commonFollowers,
                        onUserClick = onUserClick,
                    )
                    if (!state.data.commonFollowing.complete ||
                        !state.data.commonFollowers.complete
                    ) {
                        Text(
                            "Bij grote of afgeschermde accounts ziet Flare mogelijk niet alle overeenkomsten. Er worden maximaal 200 accounts per lijst gecontroleerd.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedAccountsLine(
    title: String,
    category: SharedConnectionCategory,
    onUserClick: (MicroBlogKey) -> Unit,
) {
    var showList by remember(title, category) { mutableStateOf(false) }
    val total = category.profiles.size
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        category.unavailable -> "Lijst niet toegankelijk"
                        total == 0 && category.complete -> "Geen gemeenschappelijke accounts"
                        total == 0 -> "Nog geen overeenkomsten in gecontroleerde lijsten"
                        category.complete -> "$total gemeenschappelijke accounts"
                        else -> "$total gevonden in gecontroleerde lijsten"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (total > 0) {
                TextButton(onClick = { showList = true }) { Text("Bekijk ($total)") }
            }
        }
        if (total > 0) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                category.profiles.take(3).forEach { profile ->
                    Row(
                        modifier = Modifier.clickable { onUserClick(profile.key) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AvatarComponent(data = profile.avatar, size = 25.dp)
                        Text(
                            profile.handle.canonical,
                            maxLines = 1,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
    if (showList) {
        AlertDialog(
            onDismissRequest = { showList = false },
            title = { Text(title) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!category.complete) {
                        Text(
                            "Alleen aangetroffen overeenkomsten in de gecontroleerde lijsten.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    category.profiles.forEach { profile ->
                        SharedAccountItem(profile) {
                            showList = false
                            onUserClick(profile.key)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showList = false }) { Text("Sluiten") }
            },
        )
    }
}

@Composable
private fun SharedAccountItem(profile: UiProfile, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AvatarComponent(data = profile.avatar, size = 36.dp)
        Text(profile.handle.canonical, style = MaterialTheme.typography.bodyMedium)
    }
}
