package dev.alllexey.itmowidgets.testkit.screenshot

import dev.alllexey.itmowidgets.designsystem.preview.PreviewAppearance

/**
 * Optional settings of a [PreviewScreenshotTest] subclass; without it the subclass's package tree is scanned in light
 * and dark at [CaptureSize]'s phone size, with accessibility checks.
 *
 * - [packageTree]: where the previews live, when the subclass sits elsewhere.
 * - [allAppearances]: always all three phone appearances (the kit), not only with `-Pshots.appearance=full`.
 * - [widthDp], [heightDp], [density]: the capture window ([CaptureSize]); a preview's own `widthDp`/`heightDp`
 *   override them.
 * - [accessibilityChecks]: ATF (Roborazzi accessibility check, error level) on every capture.
 * - [narrowTouchTargetExemptions]: base-name prefixes of previews whose captures narrower than the phone (320 dp, and
 *   the flip phone's 360 dp windows) run ATF without its 48 dp `TouchTargetSizeCheck`; every other check stays. Only
 *   for an accepted exemption listed in `docs/design.md`; a prefix that matches no preview fails the run.
 * - [denseTouchTargetExemptions]: the same for previews whose captures at every width run ATF without that check: a
 *   screen with lines that are targets below 48 dp on purpose. The same rules apply.
 * - [foldables]: base names of previews also captured in the foldable windows ([PreviewAppearance.Foldables]) in
 *   every run: a tab root or another screen a foldable change is checked on (docs/testing.md "Foldable windows").
 *   One name per screen; a name that is no preview fails the run.
 * - [wide]: base names of previews also captured in the `unfolded` window alone ([PreviewAppearance.Unfolded]) in
 *   every run: a screen whose content column is capped on a wide window, where the flip phone's 360 dp windows would
 *   only repeat the phone (docs/testing.md "Foldable windows"). A name in both lists or no preview fails the run.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class PreviewScreenshots(
    val packageTree: String = "",
    val allAppearances: Boolean = false,
    val widthDp: Int = CaptureSize.PHONE_WIDTH_DP,
    val heightDp: Int = CaptureSize.PHONE_HEIGHT_DP,
    val density: String = CaptureSize.DENSITY,
    val accessibilityChecks: Boolean = true,
    val narrowTouchTargetExemptions: Array<String> = [],
    val denseTouchTargetExemptions: Array<String> = [],
    val foldables: Array<String> = [],
    val wide: Array<String> = [],
)
