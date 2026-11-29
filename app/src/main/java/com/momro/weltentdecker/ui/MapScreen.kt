package com.momro.weltentdecker.ui

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.momro.weltentdecker.BuildConfig
import com.momro.weltentdecker.R
import com.momro.weltentdecker.data.LocationHelper
import com.momro.weltentdecker.data.NominatimRepository
import com.momro.weltentdecker.data.SearchResult
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import kotlin.math.pow

private const val ESRI_BASE = "https://server.arcgisonline.com/ArcGIS/rest/services/"

private fun esriTile(z0: Int, x0: Int, y0: Int, service: String, maxServiceZoom: Int): String {
    val z = minOf(z0, maxServiceZoom)
    val dz = z0 - z
    return "${ESRI_BASE}$service/MapServer/tile/$z/${y0 shr dz}/${x0 shr dz}"
}

private val terrainTileSource = object : OnlineTileSourceBase(
    "Esri Physical/Terrain", 0, 18, 256, "",
    arrayOf(ESRI_BASE)
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z0 = MapTileIndex.getZoom(pMapTileIndex)
        val service = if (z0 <= 8) "World_Physical_Map" else "World_Imagery"
        val maxZ = if (z0 <= 8) 13 else 19
        return esriTile(z0, MapTileIndex.getX(pMapTileIndex), MapTileIndex.getY(pMapTileIndex), service, maxZ)
    }
}

private val bordersPlacesSource = object : OnlineTileSourceBase(
    "Esri Boundaries & Places", 0, 18, 256, "",
    arrayOf(ESRI_BASE)
) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        esriTile(
            MapTileIndex.getZoom(pMapTileIndex),
            MapTileIndex.getX(pMapTileIndex),
            MapTileIndex.getY(pMapTileIndex),
            "Reference/World_Boundaries_and_Places",
            23
        )
}

@Composable
fun MapScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val repository = remember { NominatimRepository() }

    var mapView by remember { mutableStateOf<MapView?>(null) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var showInfo by remember { mutableStateOf(false) }
    var searchMarker by remember { mutableStateOf<Marker?>(null) }
    var hereMarker by remember { mutableStateOf<Marker?>(null) }
    var globeAlpha by remember { mutableStateOf(1f) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showBorders by remember { mutableStateOf(true) }
    var showPlaces by remember { mutableStateOf(false) }
    val earthTexture = remember {
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val src = BitmapFactory.decodeResource(context.resources, R.drawable.earth, opts) ?: return@remember null
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val gamma = 1f / 1.7f
        for (i in px.indices) {
            val c = px[i]
            var r = ((c shr 16 and 0xFF) / 255f).pow(gamma)
            var g = ((c shr 8 and 0xFF) / 255f).pow(gamma)
            var b = ((c and 0xFF) / 255f).pow(gamma)
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            r = (lum + (r - lum) * 1.3f).coerceIn(0f, 1f)
            g = (lum + (g - lum) * 1.3f).coerceIn(0f, 1f)
            b = (lum + (b - lum) * 1.3f).coerceIn(0f, 1f)
            px[i] = (c and 0xFF000000.toInt()) or ((r * 255f).toInt() shl 16) or ((g * 255f).toInt() shl 8) or (b * 255f).toInt()
        }
        Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
    val bordersOverlay = remember {
        TilesOverlay(MapTileProviderBasic(context, bordersPlacesSource), context)
    }

    fun doSearch(term: String = query) {
        val q = term.trim()
        if (q.isEmpty()) return
        keyboard?.hide()
        scope.launch {
            loading = true
            val found = repository.search(q)
            loading = false
            if (found.isEmpty()) {
                Toast.makeText(context, R.string.nothing_found, Toast.LENGTH_SHORT).show()
            } else {
                results = found
            }
        }
    }

    fun showOnMap(result: SearchResult) {
        val mv = mapView ?: return
        searchMarker?.let { mv.overlays.remove(it) }
        val marker = Marker(mv).apply {
            position = GeoPoint(result.lat, result.lon)
            title = result.name
            icon = ContextCompat.getDrawable(context, R.drawable.ic_pin)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }
        mv.overlays.add(marker)
        searchMarker = marker
        mv.controller.animateTo(GeoPoint(result.lat, result.lon))
        mv.controller.setZoom(14.0)
        marker.showInfoWindow()
        mv.invalidate()
    }

    fun showHere(location: Location) {
        val mv = mapView ?: return
        if (hereMarker == null) {
            hereMarker = Marker(mv).apply {
                icon = ContextCompat.getDrawable(context, R.drawable.ic_you_are_here)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                title = context.getString(R.string.you_are_here)
            }
            mv.overlays.add(hereMarker)
        }
        val point = GeoPoint(location.latitude, location.longitude)
        hereMarker?.position = point
        mv.controller.animateTo(point)
        if (mv.zoomLevelDouble < 15.0) mv.controller.setZoom(16.0)
        hereMarker?.showInfoWindow()
        mv.invalidate()
    }

    fun doLocate() {
        scope.launch {
            loading = true
            val location = withTimeoutOrNull(20000) { LocationHelper.awaitLocation(context) }
            loading = false
            if (location == null) {
                Toast.makeText(context, R.string.no_gps, Toast.LENGTH_SHORT).show()
            } else {
                showHere(location)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.any { it }) {
            doLocate()
        } else {
            Toast.makeText(context, R.string.permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    fun onLocateClick() {
        if (LocationHelper.hasPermission(context)) {
            doLocate()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(terrainTileSource)
                    setMultiTouchControls(true)
                    setBuiltInZoomControls(false)
                    minZoomLevel = 3.0
                    maxZoomLevel = 18.0
                    controller.setZoom(4.5)
                    controller.setCenter(GeoPoint(51.1657, 10.4515))
                    addMapListener(object : MapListener {
                        override fun onZoom(event: ZoomEvent?): Boolean {
                            globeAlpha = ((7.0 - zoomLevelDouble) / 1.0).coerceIn(0.0, 1.0).toFloat()
                            val z = zoomLevelDouble
                            bordersOverlay.setEnabled((showBorders && z < 10.0) || (showPlaces && z >= 10.0))
                            return false
                        }

                        override fun onScroll(event: ScrollEvent?): Boolean = false
                    })
                }.also { mapView = it }
            },
            update = { mapView = it }
        )

        DisposableEffect(mapView) {
            mapView?.onResume()
            onDispose { mapView?.onPause() }
        }

        LaunchedEffect(mapView, showBorders, showPlaces) {
            val mv = mapView ?: return@LaunchedEffect
            if (showBorders || showPlaces) {
                if (!mv.overlays.contains(bordersOverlay)) mv.overlays.add(0, bordersOverlay)
            } else {
                mv.overlays.remove(bordersOverlay)
            }
            mv.invalidate()
        }

        if (globeAlpha > 0f && earthTexture != null) {
            GlobeOverlay(
                texture = earthTexture,
                onTap = { mapView?.controller?.zoomIn() },
                onPinchZoom = { factor ->
                    mapView?.let { mv ->
                        mv.controller.setZoom(
                            (mv.zoomLevelDouble * factor).coerceIn(mv.minZoomLevel, mv.maxZoomLevel)
                        )
                    }
                },
                alpha = globeAlpha,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(28.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.search_hint), fontSize = 18.sp) },
                            textStyle = TextStyle(fontSize = 18.sp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent
                            )
                        )
                        IconButton(onClick = { doSearch() }) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = stringResource(R.string.search_cd)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { menuExpanded = true },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.White,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.options_cd))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.borders_label)) },
                        onClick = { showBorders = !showBorders },
                        trailingIcon = {
                            Switch(checked = showBorders, onCheckedChange = null)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.places_label)) },
                        onClick = { showPlaces = !showPlaces },
                        trailingIcon = {
                            Switch(checked = showPlaces, onCheckedChange = null)
                        }
                    )
                }
                IconButton(
                    onClick = { showInfo = true },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.White,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.Info, contentDescription = stringResource(R.string.info_cd))
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            horizontalAlignment = Alignment.End
        ) {
            FloatingActionButton(onClick = { mapView?.controller?.zoomIn() }) {
                Icon(Icons.Default.ZoomIn, contentDescription = stringResource(R.string.zoom_in_cd))
            }
            Spacer(modifier = Modifier.height(12.dp))
            FloatingActionButton(onClick = { mapView?.controller?.zoomOut() }) {
                Icon(Icons.Default.ZoomOut, contentDescription = stringResource(R.string.zoom_out_cd))
            }
        }

        FloatingActionButton(
            onClick = { onLocateClick() },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
            containerColor = Color(0xFF66BB6A)
        ) {
            Icon(Icons.Default.MyLocation, contentDescription = stringResource(R.string.locate_cd))
        }

        if (loading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }
    }

    if (results.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { results = emptyList() },
            title = { Text(stringResource(R.string.results_title)) },
            text = {
                LazyColumn {
                    items(results) { result ->
                        TextButton(
                            onClick = {
                                showOnMap(result)
                                results = emptyList()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(result.name, maxLines = 2)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { results = emptyList() }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(stringResource(R.string.info_title)) },
            text = {
                Text(
                    stringResource(R.string.info_message) + "\n\n" +
                        stringResource(R.string.info_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                )
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}
