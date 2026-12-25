package dev.alllexey.itmowidgets.core.text

import dev.alllexey.itmowidgets.shared.core.CoreStrings

/** Short campus names for the buildings MyITMO spells out in full; unknown names stay as they are. */
fun buildingShortTitle(raw: String, maxLength: Int? = null): UiText {
    val normalizedName = raw.lowercase()
    val knownTitle = BUILDING_TITLES.entries.firstOrNull { (part, _) -> part in normalizedName }?.value
    return knownTitle?.let { UiText.Res(it) } ?: UiText.Dynamic(maxLength?.let(raw::take) ?: raw)
}

/** The [roomNumber] out of MyITMO's room text, "Акт. зал" for the assembly hall; anything else as it is. */
fun roomShortTitle(raw: String): UiText {
    if ("актовый" in raw.lowercase()) return UiText.Res(CoreStrings.schedule_room_assembly_hall)
    return UiText.Dynamic(roomNumber(raw) ?: raw)
}

/**
 * The room's whole number out of MyITMO's room text, as the door says it: "1506", "1122а", "2304/1", "1120б/3",
 * "1215-1"; null without a four-digit number. The letter and the part tell neighbouring rooms apart.
 */
fun roomNumber(raw: String): String? = ROOM_REGEX.find(raw)?.value

private val BUILDING_TITLES: Map<String, String> = mapOf(
    "кронв" to CoreStrings.schedule_building_kronva,
    "ломо" to CoreStrings.schedule_building_lomo,
    "гривц" to CoreStrings.schedule_building_griva,
    "бирж" to CoreStrings.schedule_building_birzha,
    "песоч" to CoreStrings.schedule_building_pesochka,
    "чайк" to CoreStrings.schedule_building_chaika,
    "вязем" to CoreStrings.schedule_building_vyazma
)

/** Four digits, one letter unless a word goes on ("1506ауд"), then a part of one or two digits ("1506-1508" has none). */
private val ROOM_REGEX = Regex("[0-9]{4}(?:[A-Za-zА-Яа-яЁё](?![A-Za-zА-Яа-яЁё]))?(?:[/-][0-9]{1,2}(?![0-9]))?")
