package dev.dimension.flare.ui.presenter.profile

import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.model.createSampleUser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProfileSharedConnectionsTest {
    private fun user(id: String): UiProfile =
        createSampleUser().copy(key = MicroBlogKey(id, "bsky.social"))

    @Test
    fun returnsOnlyAccountsPresentInBothFollowingLists() {
        val result = findCommonProfiles(
            viewerProfiles = listOf(user("a"), user("b"), user("c")),
            otherProfiles = listOf(user("d"), user("b"), user("a")),
        )
        assertEquals(listOf("b", "a"), result.map { it.key.id })
    }

    @Test
    fun removesDuplicateAccountsAndDoesNotCompareDisplayNames() {
        val result = findCommonProfiles(
            viewerProfiles = listOf(user("same-name"), user("shared")),
            otherProfiles = listOf(
                user("shared"), user("shared"),
                user("other-name").copy(key = MicroBlogKey("different", "bsky.social")),
            ),
        )
        assertEquals(listOf("shared"), result.map { it.key.id })
    }

    @Test
    fun emptyIntersectionDoesNotFabricateMatches() {
        assertTrue(findCommonProfiles(listOf(user("a")), listOf(user("b"))).isEmpty())
    }

    @Test
    fun sameIdOnDifferentPlatformDoesNotCountAsOverlap() {
        val result = findCommonProfiles(
            viewerProfiles = listOf(user("id")),
            otherProfiles = listOf(user("id").copy(key = MicroBlogKey("id", "x.com"))),
        )
        assertTrue(result.isEmpty())
    }
}
