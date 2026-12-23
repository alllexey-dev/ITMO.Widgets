package dev.alllexey.itmowidgets.feature.map.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp

/** One of the plan's marks (`CampusMapStyle.IMAGES`) at [size], so a list and the plan show a place the same. */
@Composable
internal fun MapMark(name: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image = remember(name) { mark(context, name) }
    Image(image, contentDescription = null, modifier.size(size))
}

/**
 * Read in place, as `painterResource` reads a drawable: a 104 px PNG of a few KB from the APK's assets, once per
 * process, so the first frame (and every screenshot) has its mark.
 */
private fun mark(context: Context, name: String): ImageBitmap = cache.getOrPut(name) {
    context.assets.open(mapImagePath(name)).use(BitmapFactory::decodeStream).asImageBitmap()
}

/** The asset of one of `CampusMapStyle.IMAGES`; the iOS bundle has the same `map_marks` folder. */
internal fun mapImagePath(name: String): String = "map_marks/$name.png"

// A few dozen marks at most; read and written on the main thread only.
private val cache = HashMap<String, ImageBitmap>()
