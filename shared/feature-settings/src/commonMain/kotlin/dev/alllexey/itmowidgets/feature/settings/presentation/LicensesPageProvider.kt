package dev.alllexey.itmowidgets.feature.settings.presentation

import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.shared.feature.settings.SettingsStrings

/**
 * `Лицензии`: the source of the campus plans, which the map no longer captions, the source of the city of the year
 * recap (OpenStreetMap, ODbL), which the recap does not caption either, and the licence texts the bundled
 * MapLibre Native (BSD 2-Clause) and the map's Noto Sans labels (SIL OFL 1.1) ask to reproduce.
 */
class LicensesPageProvider : SettingsPageProvider {

    override val pages = setOf(SettingsPage.LICENSES)

    override val rows = setOf(
        SettingRowId.LICENSE_PLANS,
        SettingRowId.LICENSE_OSM,
        SettingRowId.LICENSE_MAPLIBRE,
        SettingRowId.LICENSE_NOTO,
        SettingRowId.LICENSE_LUCIDE,
    )

    override fun sections(page: SettingsPage, state: SettingsPageState) = listOf(
        SettingSection(
            title = UiText.Res(SettingsStrings.settings_licenses_data_title),
            items = listOf(
                SettingItem.Info(
                    id = SettingRowId.LICENSE_PLANS,
                    title = UiText.Res(SettingsStrings.settings_licenses_plans_title),
                    value = UiText.Res(SettingsStrings.settings_licenses_plans_value),
                ),
            ),
            footer = UiText.Res(SettingsStrings.settings_licenses_plans_note),
        ),
        SettingSection(
            title = UiText.Dynamic(OSM),
            items = listOf(
                SettingItem.Info(
                    id = SettingRowId.LICENSE_OSM,
                    title = UiText.Res(SettingsStrings.settings_licenses_license),
                    value = UiText.Dynamic(ODBL),
                ),
            ),
            footer = UiText.Res(SettingsStrings.settings_licenses_osm_text),
        ),
        SettingSection(
            title = UiText.Dynamic(MAPLIBRE),
            items = listOf(
                SettingItem.Info(
                    id = SettingRowId.LICENSE_MAPLIBRE,
                    title = UiText.Res(SettingsStrings.settings_licenses_license),
                    value = UiText.Dynamic(BSD_2),
                ),
            ),
            footer = UiText.Res(SettingsStrings.settings_licenses_maplibre_text),
        ),
        SettingSection(
            title = UiText.Dynamic(NOTO),
            items = listOf(
                SettingItem.Info(
                    id = SettingRowId.LICENSE_NOTO,
                    title = UiText.Res(SettingsStrings.settings_licenses_license),
                    value = UiText.Dynamic(OFL),
                ),
            ),
            footer = UiText.Res(SettingsStrings.settings_licenses_noto_text),
        ),
        SettingSection(
            title = UiText.Dynamic(LUCIDE),
            items = listOf(
                SettingItem.Info(
                    id = SettingRowId.LICENSE_LUCIDE,
                    title = UiText.Res(SettingsStrings.settings_licenses_license),
                    value = UiText.Dynamic(ISC),
                ),
            ),
            footer = UiText.Res(SettingsStrings.settings_licenses_lucide_text),
        ),
    )

    override fun onAction(scope: SettingsPageScope, id: SettingRowId) = Unit

    private companion object {
        const val OSM = "OpenStreetMap"
        const val ODBL = "ODbL 1.0"
        const val MAPLIBRE = "MapLibre Native"
        const val BSD_2 = "BSD 2-Clause"
        const val NOTO = "Noto Sans"
        const val OFL = "SIL OFL 1.1"
        const val LUCIDE = "Lucide"
        const val ISC = "ISC"
    }
}
