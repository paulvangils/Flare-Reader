package dev.dimension.flare.ui.presenter.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import dev.dimension.flare.data.datasource.microblog.AuthenticatedMicroblogDataSource
import dev.dimension.flare.data.datasource.microblog.paging.PagingRequest
import dev.dimension.flare.data.datasource.microblog.paging.RemoteLoader
import dev.dimension.flare.data.repository.AccountRepository
import dev.dimension.flare.data.repository.accountServiceFlow
import dev.dimension.flare.di.koinInject
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.model.UiState
import dev.dimension.flare.ui.model.collectAsUiState
import dev.dimension.flare.ui.presenter.PresenterBase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

/**
 * A bounded intersection, not an unrestricted follower-count claim. A category
 * can be partial for large accounts or unavailable for private/rate-limited lists.
 */
@Immutable
public data class SharedConnectionCategory(
    val profiles: ImmutableList<UiProfile> = persistentListOf(),
    val complete: Boolean = false,
    val unavailable: Boolean = false,
    val scannedViewer: Int = 0,
    val scannedProfile: Int = 0,
)

@Immutable
public data class ProfileSharedConnections(
    val supported: Boolean,
    val commonFollowing: SharedConnectionCategory = SharedConnectionCategory(),
    val commonFollowers: SharedConnectionCategory = SharedConnectionCategory(),
)

/**
 * Runs separately from the profile and timeline presenters: network failures
 * must not prevent the opened user's profile from displaying.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public class ProfileSharedConnectionsPresenter(
    private val accountType: AccountType,
    private val targetUser: MicroBlogKey,
) : PresenterBase<UiState<ProfileSharedConnections>>() {
    private val accountRepository: AccountRepository by koinInject()

    private val connectionsFlow by lazy {
        accountServiceFlow(accountType, accountRepository).flatMapLatest { service ->
            flow {
                val viewer = (service as? AuthenticatedMicroblogDataSource)?.accountKey
                val platform = accountRepository.allAccounts.firstOrNull()
                    ?.firstOrNull { it.accountKey == viewer }?.platformId
                if (viewer == null || viewer == targetUser ||
                    platform !in setOf("xQt", "Bluesky")
                ) {
                    emit(ProfileSharedConnections(supported = false))
                } else {
                    val result = coroutineScope {
                        val following = async {
                            compareSafely(
                                viewerLoader = service.following(viewer),
                                profileLoader = service.following(targetUser),
                            )
                        }
                        val followers = async {
                            compareSafely(
                                viewerLoader = service.fans(viewer),
                                profileLoader = service.fans(targetUser),
                            )
                        }
                        ProfileSharedConnections(
                            supported = true,
                            commonFollowing = following.await(),
                            commonFollowers = followers.await(),
                        )
                    }
                    emit(result)
                }
            }
        }
    }

    @Composable
    override fun body(): UiState<ProfileSharedConnections> {
        val state by connectionsFlow.collectAsUiState()
        return state
    }
}

private data class ScannedProfiles(
    val profiles: List<UiProfile>,
    val complete: Boolean,
)

private const val PAGE_SIZE = 100
private const val MAX_PAGES_PER_LIST = 2

private suspend fun scanProfiles(loader: RemoteLoader<UiProfile>): ScannedProfiles {
    val result = ArrayList<UiProfile>()
    var request: PagingRequest = PagingRequest.Refresh
    var previousCursor: String? = null
    repeat(MAX_PAGES_PER_LIST) {
        val page = loader.load(PAGE_SIZE, request)
        result.addAll(page.data)
        val next = page.nextKey
        if (next == null) {
            return ScannedProfiles(result.distinctBy { it.key }, complete = true)
        }
        // A broken or looping cursor must never trap the profile screen.
        if (next == previousCursor || page.data.isEmpty()) {
            return ScannedProfiles(result.distinctBy { it.key }, complete = false)
        }
        previousCursor = next
        request = PagingRequest.Append(next)
    }
    return ScannedProfiles(result.distinctBy { it.key }, complete = false)
}

private suspend fun compareSafely(
    viewerLoader: RemoteLoader<UiProfile>,
    profileLoader: RemoteLoader<UiProfile>,
): SharedConnectionCategory =
    try {
        coroutineScope {
            val viewer = async { scanProfiles(viewerLoader) }
            val profile = async { scanProfiles(profileLoader) }
            val a = viewer.await()
            val b = profile.await()
            SharedConnectionCategory(
                profiles = findCommonProfiles(a.profiles, b.profiles),
                complete = a.complete && b.complete,
                scannedViewer = a.profiles.size,
                scannedProfile = b.profiles.size,
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        SharedConnectionCategory(unavailable = true)
    }

/** Match identity, not display name; preserve target's order and remove duplicates. */
internal fun findCommonProfiles(
    viewerProfiles: List<UiProfile>,
    otherProfiles: List<UiProfile>,
): ImmutableList<UiProfile> {
    val ownIds = viewerProfiles.mapTo(hashSetOf()) { it.key }
    return otherProfiles
        .filter { it.key in ownIds }
        .distinctBy { it.key }
        .toImmutableList()
}
