package com.momro.weltentdecker.ui

import android.Manifest
import android.content.Context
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
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.momro.weltentdecker.BuildConfig
import com.momro.weltentdecker.R
import com.momro.weltentdecker.data.LocationHelper
import com.momro.weltentdecker.data.NominatimRepository
import com.momro.weltentdecker.data.SearchResult
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.max

private const val START_LAT = 51.16
private const val START_LON = 10.45
private const val START_ZOOM = 2.2
private const val MAX_PITCH = 85.0

private fun loadStyleJson(context: Context): String =
    context.assets.open("map_style.json").bufferedReader().use { it.readText() }

@Composable
fun MapScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val repository = remember { NominatimRepository() }

    var mapView by remember { mutableStateOf<MapView?>(null) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var showInfo by remember { mutableStateOf(false) }
    var searchMarker by remember { mutableStateOf<Marker?>(null) }
    var hereMarker by remember { mutableStateOf<Marker?>(null) }

    val iconFactory = remember { IconFactory.getInstance(context) }
    val pinIcon = remember(iconFactory) { iconFactory.fromResource(R.drawable.ic_pin) }
    val hereIcon = remember(iconFactory) { iconFactory.fromResource(R.drawable.ic_you_are_here) }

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
        val m = map ?: return
        val mv = mapView ?: return
        searchMarker?.let { m.removeMarker(it) }
        val marker = m.addMarker(
            MarkerOptions()
                .position(LatLng(result.lat, result.lon))
                .title(result.name)
                .icon(pinIcon)
        )
        searchMarker = marker
        m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(result.lat, result.lon), 14.0))
        marker.showInfoWindow(m, mv)
    }

    fun showHere(location: Location) {
        val m = map ?: return
        val mv = mapView ?: return
        val point = LatLng(location.latitude, location.longitude)
        val marker = hereMarker ?: m.addMarker(
            MarkerOptions()
                .position(point)
                .title(context.getString(R.string.you_are_here))
                .icon(hereIcon)
        ).also { hereMarker = it }
        marker.position = point
        m.animateCamera(CameraUpdateFactory.newLatLngZoom(point, max(m.cameraPosition.zoom, 16.0)))
        marker.showInfoWindow(m, mv)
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
                val view = MapView(ctx)
                view.onCreate(null)
                view.getMapAsync { m ->
                    runCatching { m.setMaxPitchPreference(MAX_PITCH) }
                    m.uiSettings.apply {
                        isRotateGesturesEnabled = true
                        isTiltGesturesEnabled = true
                        isZoomGesturesEnabled = true
                        isScrollGesturesEnabled = true
                        isDoubleTapGesturesEnabled = true
                        isQuickZoomGesturesEnabled = true
                        isCompassEnabled = true
                    }
                    m.setStyle(Style.Builder().fromJson(loadStyleJson(ctx)))
                    m.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(START_LAT, START_LON))
                        .zoom(START_ZOOM)
                        .tilt(0.0)
                        .bearing(0.0)
                        .build()
                    m.setOnMarkerClickListener { marker ->
                        marker.showInfoWindow(m, view)
                        true
                    }
                    map = m
                }
                view.also { mapView = it }
            }
        )

        DisposableEffect(mapView) {
            mapView?.onStart()
            mapView?.onResume()
            onDispose {
                mapView?.onPause()
                mapView?.onStop()
                mapView?.onDestroy()
            }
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
            FloatingActionButton(onClick = { map?.animateCamera(CameraUpdateFactory.zoomIn()) }) {
                Icon(Icons.Default.ZoomIn, contentDescription = stringResource(R.string.zoom_in_cd))
            }
            Spacer(modifier = Modifier.height(12.dp))
            FloatingActionButton(onClick = { map?.animateCamera(CameraUpdateFactory.zoomOut()) }) {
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
