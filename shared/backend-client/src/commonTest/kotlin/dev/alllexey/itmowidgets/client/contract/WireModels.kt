package dev.alllexey.itmowidgets.client.contract

import dev.alllexey.itmowidgets.client.app.AppVersionInfo
import dev.alllexey.itmowidgets.client.common.GroupData
import dev.alllexey.itmowidgets.client.common.ModerationReportRequest
import dev.alllexey.itmowidgets.client.common.RelationshipState
import dev.alllexey.itmowidgets.client.common.RelationshipStateSerializer
import dev.alllexey.itmowidgets.client.common.ReportReason
import dev.alllexey.itmowidgets.client.common.ReportReasonSerializer
import dev.alllexey.itmowidgets.client.common.ResourceVoteRequest
import dev.alllexey.itmowidgets.client.common.UserCapabilities
import dev.alllexey.itmowidgets.client.common.UserData
import dev.alllexey.itmowidgets.client.common.UserProfile
import dev.alllexey.itmowidgets.client.connections.ApprovePairingRequest
import dev.alllexey.itmowidgets.client.connections.ApprovedPairing
import dev.alllexey.itmowidgets.client.connections.ClientAppInfo
import dev.alllexey.itmowidgets.client.connections.ClientDeployment
import dev.alllexey.itmowidgets.client.connections.ClientDeploymentSerializer
import dev.alllexey.itmowidgets.client.connections.CancelDeliveryRequest
import dev.alllexey.itmowidgets.client.connections.ConnectionClient
import dev.alllexey.itmowidgets.client.connections.ConnectionClientSerializer
import dev.alllexey.itmowidgets.client.connections.ConnectionInfo
import dev.alllexey.itmowidgets.client.connections.ConnectionScope
import dev.alllexey.itmowidgets.client.connections.ConnectionScopeSerializer
import dev.alllexey.itmowidgets.client.connections.DeliveryClosedRequest
import dev.alllexey.itmowidgets.client.connections.DeliveryOffer
import dev.alllexey.itmowidgets.client.connections.DeliveryPhase
import dev.alllexey.itmowidgets.client.connections.DeliveryPhaseSerializer
import dev.alllexey.itmowidgets.client.connections.DeliveryReceipt
import dev.alllexey.itmowidgets.client.connections.InstallInfo
import dev.alllexey.itmowidgets.client.connections.ItmoSession
import dev.alllexey.itmowidgets.client.connections.ItmoStatus
import dev.alllexey.itmowidgets.client.connections.ItmoStatusSerializer
import dev.alllexey.itmowidgets.client.connections.OwnerDelivery
import dev.alllexey.itmowidgets.client.connections.PairingKind
import dev.alllexey.itmowidgets.client.connections.PairingKindSerializer
import dev.alllexey.itmowidgets.client.connections.PairingGrant
import dev.alllexey.itmowidgets.client.connections.PairingPreview
import dev.alllexey.itmowidgets.client.connections.ScopeGrant
import dev.alllexey.itmowidgets.client.connections.ScopeInfo
import dev.alllexey.itmowidgets.client.connections.UpdateScopesRequest
import dev.alllexey.itmowidgets.client.connections.UserDevices
import dev.alllexey.itmowidgets.client.device.DevicePlatform
import dev.alllexey.itmowidgets.client.device.DevicePlatformSerializer
import dev.alllexey.itmowidgets.client.device.RegisterDeviceRequest
import dev.alllexey.itmowidgets.client.device.UnregisterDeviceRequest
import dev.alllexey.itmowidgets.client.json.WireEnumSerializer
import dev.alllexey.itmowidgets.client.links.LinkAudience
import dev.alllexey.itmowidgets.client.links.LinkCategory
import dev.alllexey.itmowidgets.client.links.LinkCategorySerializer
import dev.alllexey.itmowidgets.client.links.LinkMatchLevel
import dev.alllexey.itmowidgets.client.links.LinkMatchLevelSerializer
import dev.alllexey.itmowidgets.client.links.LinkMatchOption
import dev.alllexey.itmowidgets.client.links.LinkMatchRequest
import dev.alllexey.itmowidgets.client.links.LinkVisibility
import dev.alllexey.itmowidgets.client.links.LinkVisibilitySerializer
import dev.alllexey.itmowidgets.client.links.PinSubjectLinkRequest
import dev.alllexey.itmowidgets.client.links.RestrictionCapability
import dev.alllexey.itmowidgets.client.links.RestrictionCapabilitySerializer
import dev.alllexey.itmowidgets.client.links.SaveSubjectLinkRequest
import dev.alllexey.itmowidgets.client.links.SubjectLink
import dev.alllexey.itmowidgets.client.links.SubjectLinkStatus
import dev.alllexey.itmowidgets.client.links.SubjectLinkStatusSerializer
import dev.alllexey.itmowidgets.client.links.SubjectLinksResponse
import dev.alllexey.itmowidgets.client.links.UserRestriction
import dev.alllexey.itmowidgets.client.push.FriendshipEvent
import dev.alllexey.itmowidgets.client.push.FriendshipEventSerializer
import dev.alllexey.itmowidgets.client.recap.Recap
import dev.alllexey.itmowidgets.client.recap.RecapFriend
import dev.alllexey.itmowidgets.client.recap.RecapMe
import dev.alllexey.itmowidgets.client.recap.RecapSection
import dev.alllexey.itmowidgets.client.recap.RecapTotals
import dev.alllexey.itmowidgets.client.reviews.OwnTeacherReview
import dev.alllexey.itmowidgets.client.reviews.SaveTeacherReviewRequest
import dev.alllexey.itmowidgets.client.reviews.SummaryConfidence
import dev.alllexey.itmowidgets.client.reviews.SummaryConfidenceSerializer
import dev.alllexey.itmowidgets.client.reviews.SummaryLevel
import dev.alllexey.itmowidgets.client.reviews.SummaryLevelSerializer
import dev.alllexey.itmowidgets.client.reviews.SummaryScaleKind
import dev.alllexey.itmowidgets.client.reviews.SummaryScaleKindSerializer
import dev.alllexey.itmowidgets.client.reviews.SummaryScaleValue
import dev.alllexey.itmowidgets.client.reviews.SummaryScaleValueSerializer
import dev.alllexey.itmowidgets.client.reviews.TeacherReview
import dev.alllexey.itmowidgets.client.reviews.TeacherReviewHints
import dev.alllexey.itmowidgets.client.reviews.TeacherReviewKind
import dev.alllexey.itmowidgets.client.reviews.TeacherReviewKindSerializer
import dev.alllexey.itmowidgets.client.reviews.TeacherReviewStatus
import dev.alllexey.itmowidgets.client.reviews.TeacherReviewStatusSerializer
import dev.alllexey.itmowidgets.client.reviews.TeacherReviewsResponse
import dev.alllexey.itmowidgets.client.reviews.TeacherSummary
import dev.alllexey.itmowidgets.client.reviews.TeacherSummaryLevel
import dev.alllexey.itmowidgets.client.reviews.TeacherSummaryScale
import dev.alllexey.itmowidgets.client.schedule.LessonDto
import dev.alllexey.itmowidgets.client.schedule.LessonSyncRequest
import dev.alllexey.itmowidgets.client.sheets.PutSheetConnectionRequest
import dev.alllexey.itmowidgets.client.sheets.SheetConnection
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionChoice
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionChoiceSerializer
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionEntry
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionFormula
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionNode
import dev.alllexey.itmowidgets.client.sheets.SheetConnections
import dev.alllexey.itmowidgets.client.sheets.SheetRuleResponse
import dev.alllexey.itmowidgets.client.sheets.SheetRuleStatus
import dev.alllexey.itmowidgets.client.sheets.SheetRuleStatusSerializer
import dev.alllexey.itmowidgets.client.sport.model.FriendSportBooking
import dev.alllexey.itmowidgets.client.sport.model.FriendsSportBookingsResponse
import dev.alllexey.itmowidgets.client.sport.model.MySportSection
import dev.alllexey.itmowidgets.client.sport.model.PushPriority
import dev.alllexey.itmowidgets.client.sport.model.PushPrioritySerializer
import dev.alllexey.itmowidgets.client.sport.model.QueueEntryStatus
import dev.alllexey.itmowidgets.client.sport.model.QueueEntryStatusSerializer
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptOutcome
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptOutcomeSerializer
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReportRequest
import dev.alllexey.itmowidgets.client.sport.model.SportAutoSignEntry
import dev.alllexey.itmowidgets.client.sport.model.SportAutoSignLimits
import dev.alllexey.itmowidgets.client.sport.model.SportAutoSignQueue
import dev.alllexey.itmowidgets.client.sport.model.SportAutoSignRequest
import dev.alllexey.itmowidgets.client.sport.model.SportForecastLesson
import dev.alllexey.itmowidgets.client.sport.model.SportFreeSignEntry
import dev.alllexey.itmowidgets.client.sport.model.SportFreeSignQueue
import dev.alllexey.itmowidgets.client.sport.model.SportFreeSignRequest
import dev.alllexey.itmowidgets.client.sport.model.SportLessonDto
import dev.alllexey.itmowidgets.client.sport.model.SportQueue
import dev.alllexey.itmowidgets.client.sport.model.SportQueueEntry
import dev.alllexey.itmowidgets.client.sport.model.SportSectionDate
import dev.alllexey.itmowidgets.client.sport.model.SportSectionOccurrenceRequest
import dev.alllexey.itmowidgets.client.sport.model.SportSectionOccurrenceState
import dev.alllexey.itmowidgets.client.sport.model.SportSectionOccurrenceStateSerializer
import dev.alllexey.itmowidgets.client.sport.model.SportSectionRequest
import dev.alllexey.itmowidgets.client.sport.model.SportSectionSlot
import dev.alllexey.itmowidgets.client.sport.model.UserSportBookingsResponse
import dev.alllexey.itmowidgets.client.users.ConsentRequest
import dev.alllexey.itmowidgets.client.users.IdTokenRequest
import dev.alllexey.itmowidgets.client.users.SharingVisibility
import dev.alllexey.itmowidgets.client.users.SharingVisibilitySerializer
import dev.alllexey.itmowidgets.client.users.UserLookupRequest
import dev.alllexey.itmowidgets.client.users.UserLookupResponse
import dev.alllexey.itmowidgets.client.users.UserPrivacySettings
import kotlin.enums.EnumEntries
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer

/** A client wire model and the Backend schema it mirrors; [name] is the Kotlin class name, equal to Backend's. */
class WireModel(val name: String, val serializer: KSerializer<*>) {
    override fun toString(): String = name
}

/** A wire enum: its serializer (whose descriptor is a string) and its constants, `UNKNOWN` included. */
class WireEnum(val serializer: KSerializer<*>, val constants: List<String>) {
    val name: String get() = serializer.descriptor.serialName.substringAfterLast('.')
}

/**
 * Every HTTP wire model of the client, sealed subtypes included, and every wire enum. The model check fails when a
 * listed model reaches an unlisted one, so a nested type cannot be forgotten; a new top-level request or answer
 * type joins here. The FCM payloads are not here: OpenAPI does not describe them, their fixtures do.
 */
object WireModels {
    val all: List<WireModel> = listOf(
        model<AppVersionInfo>(),
        model<RegisterDeviceRequest>(),
        model<UnregisterDeviceRequest>(),
        model<UserData>(),
        model<GroupData>(),
        model<UserCapabilities>(),
        model<UserProfile>(),
        model<IdTokenRequest>(),
        model<UserLookupRequest>(),
        model<UserLookupResponse>(),
        model<UserPrivacySettings>(),
        model<ConsentRequest>(),
        model<PairingPreview>(),
        model<PairingGrant>(),
        model<ClientAppInfo>(),
        model<ApprovePairingRequest>(),
        model<ApprovedPairing>(),
        model<ItmoSession>(),
        model<ScopeInfo>(),
        model<ScopeGrant>(),
        model<ConnectionInfo>(),
        model<InstallInfo>(),
        model<UserDevices>(),
        model<UpdateScopesRequest>(),
        model<OwnerDelivery>(),
        model<DeliveryOffer>(),
        model<DeliveryReceipt>(),
        model<CancelDeliveryRequest>(),
        model<DeliveryClosedRequest>(),
        model<ResourceVoteRequest>(),
        model<ModerationReportRequest>(),
        model<SubjectLink>(),
        model<LinkMatchOption>(),
        model<LinkMatchRequest>(),
        model<SubjectLinksResponse>(),
        model<LinkAudience>(),
        model<SaveSubjectLinkRequest>(),
        model<PinSubjectLinkRequest>(),
        model<UserRestriction>(),
        model<SheetRuleResponse>(),
        model<SheetConnections>(),
        model<SheetConnectionEntry>(),
        model<PutSheetConnectionRequest>(),
        model<SheetConnection>(),
        model<SheetConnectionFormula>(),
        model<SheetConnectionNode>(),
        model<TeacherReviewsResponse>(),
        model<TeacherReview>(),
        model<OwnTeacherReview>(),
        model<TeacherSummary>(),
        model<TeacherSummaryScale>(),
        model<TeacherSummaryLevel>(),
        model<TeacherReviewHints>(),
        model<SaveTeacherReviewRequest>(),
        model<LessonSyncRequest>(),
        model<LessonDto>(),
        model<SportLessonDto>(),
        model<SportQueueEntry>(),
        model<SportFreeSignEntry>(),
        model<SportAutoSignEntry>(),
        model<SportQueue>(),
        model<SportFreeSignQueue>(),
        model<SportAutoSignQueue>(),
        model<SportFreeSignRequest>(),
        model<SportAutoSignRequest>(),
        model<SportAutoSignLimits>(),
        model<SportForecastLesson>(),
        model<FriendSportBooking>(),
        model<MySportSection>(),
        model<SportSectionDate>(),
        model<SportSectionSlot>(),
        model<SportSectionRequest>(),
        model<SportSectionOccurrenceRequest>(),
        model<FriendsSportBookingsResponse>(),
        model<UserSportBookingsResponse>(),
        model<SportAttemptReportRequest>(),
        model<Recap>(),
        model<RecapMe>(),
        model<RecapSection>(),
        model<RecapFriend>(),
        model<RecapTotals>(),
    )

    val enums: List<WireEnum> = listOf(
        wireEnum(RelationshipStateSerializer, RelationshipState.entries),
        wireEnum(SharingVisibilitySerializer, SharingVisibility.entries),
        wireEnum(LinkVisibilitySerializer, LinkVisibility.entries),
        wireEnum(FriendshipEventSerializer, FriendshipEvent.entries),
        wireEnum(ReportReasonSerializer, ReportReason.entries),
        wireEnum(DevicePlatformSerializer, DevicePlatform.entries),
        wireEnum(RestrictionCapabilitySerializer, RestrictionCapability.entries),
        wireEnum(QueueEntryStatusSerializer, QueueEntryStatus.entries),
        wireEnum(SportSectionOccurrenceStateSerializer, SportSectionOccurrenceState.entries),
        wireEnum(LinkCategorySerializer, LinkCategory.entries),
        wireEnum(LinkMatchLevelSerializer, LinkMatchLevel.entries),
        wireEnum(SubjectLinkStatusSerializer, SubjectLinkStatus.entries),
        wireEnum(SheetRuleStatusSerializer, SheetRuleStatus.entries),
        wireEnum(SheetConnectionChoiceSerializer, SheetConnectionChoice.entries),
        wireEnum(TeacherReviewKindSerializer, TeacherReviewKind.entries),
        wireEnum(TeacherReviewStatusSerializer, TeacherReviewStatus.entries),
        wireEnum(SummaryLevelSerializer, SummaryLevel.entries),
        wireEnum(SummaryConfidenceSerializer, SummaryConfidence.entries),
        wireEnum(SummaryScaleKindSerializer, SummaryScaleKind.entries),
        wireEnum(SummaryScaleValueSerializer, SummaryScaleValue.entries),
        wireEnum(PairingKindSerializer, PairingKind.entries),
        wireEnum(ConnectionClientSerializer, ConnectionClient.entries),
        wireEnum(ConnectionScopeSerializer, ConnectionScope.entries),
        wireEnum(DeliveryPhaseSerializer, DeliveryPhase.entries),
        wireEnum(ItmoStatusSerializer, ItmoStatus.entries),
        wireEnum(ClientDeploymentSerializer, ClientDeployment.entries),
        wireEnum(SportAttemptOutcomeSerializer, SportAttemptOutcome.entries),
        wireEnum(PushPrioritySerializer, PushPriority.entries),
    )

    private inline fun <reified T : Any> model(): WireModel = WireModel(T::class.simpleName!!, serializer<T>())

    private fun <E : Enum<E>> wireEnum(serializer: WireEnumSerializer<E>, entries: EnumEntries<E>): WireEnum =
        WireEnum(serializer, entries.map { serializer.wireName(it) })
}
