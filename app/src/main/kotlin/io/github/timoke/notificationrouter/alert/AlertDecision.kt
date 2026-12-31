package io.github.timoke.notificationrouter.alert

/** What Android knows about a posted notification, reduced to the facts that decide whether it makes a sound. */
data class PostedAlert(
    val hasSound: Boolean,
    val isSilent: Boolean,
    val allowedByDoNotDisturb: Boolean,
    val isUpdate: Boolean,
    val alertsOnlyOnce: Boolean,
    val group: GroupRole
)

enum class GroupRole {
    /** Not in a group, or a group in which every notification alerts. */
    ALERTS,

    /** Another notification of the same group makes the sound for this one. */
    MUTED_BY_GROUP
}

sealed interface AlertDecision {
    data object Play : AlertDecision

    data class Skip(val reason: SkipReason) : AlertDecision
}

enum class SkipReason { SILENT, NO_SOUND, DO_NOT_DISTURB, REPEATED_UPDATE, MUTED_BY_GROUP }

/** Follows Android's own rules, so routing never adds a sound the phone would not have made. */
fun decideAlert(alert: PostedAlert): AlertDecision = when {
    alert.isSilent -> AlertDecision.Skip(SkipReason.SILENT)
    !alert.hasSound -> AlertDecision.Skip(SkipReason.NO_SOUND)
    !alert.allowedByDoNotDisturb -> AlertDecision.Skip(SkipReason.DO_NOT_DISTURB)
    alert.isUpdate && alert.alertsOnlyOnce -> AlertDecision.Skip(SkipReason.REPEATED_UPDATE)
    alert.group == GroupRole.MUTED_BY_GROUP -> AlertDecision.Skip(SkipReason.MUTED_BY_GROUP)
    else -> AlertDecision.Play
}
