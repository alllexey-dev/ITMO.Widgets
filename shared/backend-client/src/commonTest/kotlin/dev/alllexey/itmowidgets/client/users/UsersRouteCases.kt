package dev.alllexey.itmowidgets.client.users

import dev.alllexey.itmowidgets.client.support.RouteCase

/** One [RouteCase] per public function of [UsersApi], with synthetic arguments. */
object UsersRouteCases {
    val settings = UserPrivacySettings(SharingVisibility.ALL, SharingVisibility.NOBODY, SharingVisibility.FRIENDS)

    /** The same three audiences with the birthday audience chosen: the fourth key goes out only then. */
    val birthdaySettings = settings.copy(birthdayVisibility = SharingVisibility.FRIENDS)

    val userProfile = RouteCase("userProfile") { users.userProfile(SyntheticUsers.ISU) }
    val userFriends = RouteCase("userFriends") { users.userFriends(SyntheticUsers.OTHER_ISU) }
    val lookupUsers = RouteCase("lookupUsers") {
        users.lookupUsers(UserLookupRequest(listOf(SyntheticUsers.ISU, 999999, SyntheticUsers.ISU)))
    }
    val myPrivacySettings = RouteCase("myPrivacySettings") { users.myPrivacySettings() }
    val updateMyPrivacySettings = RouteCase("updateMyPrivacySettings") { users.updateMyPrivacySettings(settings) }
    val updateIdTokenData = RouteCase("updateIdTokenData") {
        users.updateIdTokenData(IdTokenRequest("synthetic.id.token"))
    }
    val myUserData = RouteCase("myUserData") { users.myUserData() }
    val updateConsent = RouteCase("updateConsent") { users.updateConsent(ConsentRequest(1)) }
    val deleteMe = RouteCase("deleteMe") { users.deleteMe(SyntheticUsers.FRESH_ACCESS_TOKEN) }

    val all: List<RouteCase> = listOf(
        userProfile,
        userFriends,
        lookupUsers,
        myPrivacySettings,
        updateMyPrivacySettings,
        updateIdTokenData,
        myUserData,
        updateConsent,
        deleteMe,
    )
}
