package io.github.timoke.notificationrouter.alert

import org.junit.Assert.assertEquals
import org.junit.Test

class AlertDecisionTest {
    private val message = PostedAlert(
        hasSound = true,
        isSilent = false,
        allowedByDoNotDisturb = true,
        isUpdate = false,
        alertsOnlyOnce = false,
        group = GroupRole.ALERTS,
        phoneIsSilent = false,
        mutedByRouting = true
    )

    @Test
    fun `plays a normal message`() = assertPlays(message)

    @Test
    fun `skips a silent notification`() = assertSkips(SkipReason.SILENT, message.copy(isSilent = true))

    @Test
    fun `skips a channel without a sound`() = assertSkips(SkipReason.NO_SOUND, message.copy(hasSound = false))

    @Test
    fun `respects Do Not Disturb`() =
        assertSkips(SkipReason.DO_NOT_DISTURB, message.copy(allowedByDoNotDisturb = false))

    @Test
    fun `skips the group member that is muted by its group`() =
        assertSkips(SkipReason.MUTED_BY_GROUP, message.copy(group = GroupRole.MUTED_BY_GROUP))

    @Test
    fun `plays the first post of a notification that alerts only once`() =
        assertPlays(message.copy(alertsOnlyOnce = true))

    @Test
    fun `skips an update of a notification that alerts only once`() =
        assertSkips(SkipReason.REPEATED_UPDATE, message.copy(alertsOnlyOnce = true, isUpdate = true))

    @Test
    fun `plays an update that may alert again`() = assertPlays(message.copy(isUpdate = true))

    @Test
    fun `stays silent when the phone is on vibrate or silent`() =
        assertSkips(SkipReason.PHONE_SILENT, message.copy(phoneIsSilent = true))

    @Test
    fun `does not replay a sound that routing did not mute`() =
        assertSkips(SkipReason.NOT_MUTED, message.copy(mutedByRouting = false))

    @Test
    fun `a group is heard in full by default`() {
        assertEquals(GroupRole.ALERTS, groupRole(inGroup = true, isSummary = true, GroupAlerting.ALL))
        assertEquals(GroupRole.ALERTS, groupRole(inGroup = true, isSummary = false, GroupAlerting.ALL))
    }

    @Test
    fun `only the summary is heard when the app wants that`() {
        assertEquals(GroupRole.ALERTS, groupRole(inGroup = true, isSummary = true, GroupAlerting.SUMMARY))
        assertEquals(GroupRole.MUTED_BY_GROUP, groupRole(inGroup = true, isSummary = false, GroupAlerting.SUMMARY))
    }

    @Test
    fun `only the messages are heard when the app wants that`() {
        assertEquals(GroupRole.MUTED_BY_GROUP, groupRole(inGroup = true, isSummary = true, GroupAlerting.CHILDREN))
        assertEquals(GroupRole.ALERTS, groupRole(inGroup = true, isSummary = false, GroupAlerting.CHILDREN))
    }

    @Test
    fun `a notification without a group is always heard`() =
        assertEquals(GroupRole.ALERTS, groupRole(inGroup = false, isSummary = false, GroupAlerting.SUMMARY))

    private fun assertPlays(alert: PostedAlert) = assertEquals(AlertDecision.Play, decideAlert(alert))

    private fun assertSkips(reason: SkipReason, alert: PostedAlert) =
        assertEquals(AlertDecision.Skip(reason), decideAlert(alert))
}
