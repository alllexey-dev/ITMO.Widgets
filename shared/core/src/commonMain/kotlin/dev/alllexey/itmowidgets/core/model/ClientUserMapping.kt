package dev.alllexey.itmowidgets.core.model

import dev.alllexey.itmowidgets.client.common.UserData

/**
 * Core 2.0's Backend identity to the app's viewer-scoped summary; shared by every feature that lists people.
 */
fun UserData.toUserSummary(): UserSummary = UserSummary(
    isu = isu,
    name = name.trim(),
    pictureUrl = pictureUrl?.trim()?.takeIf(String::isNotEmpty),
    groups = groups.map { group ->
        UserGroup(
            name = group.name.trim(),
            course = group.course,
            facultyShortName = group.facultyShortName.trim()
        )
    },
    sharing = UserSharing(
        sport = capabilities.canViewSport,
        schedule = capabilities.canViewSchedule,
        friends = capabilities.canViewFriends
    ),
    familyName = familyName,
    givenName = givenName,
    gender = Gender.fromWire(gender),
    birthday = Birthday.fromWire(birthday),
)
