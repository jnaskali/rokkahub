package me.rerere.rikkahub.ui.pages.setting

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.LocationAdd01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Place
import me.rerere.rikkahub.service.workflow.WorkflowManager
import me.rerere.rikkahub.service.workflow.fetchCurrentLocation
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.permission.PermissionInfo
import me.rerere.rikkahub.ui.components.ui.permission.PermissionManager
import me.rerere.rikkahub.ui.components.ui.permission.rememberPermissionState
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.ui.toast.ToastType
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import me.rerere.rikkahub.utils.plus
import kotlinx.coroutines.launch
import me.rerere.rikkahub.ui.components.ui.CardGroupScope

// Rokka (downstream feature): Workflows

/** Edits one place: name, coordinates (typed or taken from the current location) and radius. */
@Composable
fun SettingPlaceDetailPage(id: String, vm: PlacesVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val place = settings.places.find { it.id.toString() == id }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(place?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.place_page_title)) },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        if (place != null) {
            PlaceEditorContent(innerPadding = innerPadding, place = place, onUpdate = vm::updatePlace)
        }
    }
}

@Composable
private fun PlaceEditorContent(
    innerPadding: PaddingValues,
    place: Place,
    onUpdate: (Place) -> Unit,
) {
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val workflowManager: WorkflowManager = koinInject()
    val scope = rememberCoroutineScope()
    var locating by remember { mutableStateOf(false) }
    // Bumped on resume so permission changes made in the system settings are noticed
    var permissionVersion by remember { mutableIntStateOf(0) }

    val locationPermission = rememberPermissionState(
        permissions = setOf(
            PermissionInfo(
                permission = Manifest.permission.ACCESS_FINE_LOCATION,
                displayName = { Text(stringResource(R.string.permission_location)) },
                usage = { Text(stringResource(R.string.permission_location_desc)) },
                required = true,
            ),
            PermissionInfo(
                permission = Manifest.permission.ACCESS_COARSE_LOCATION,
                displayName = { Text(stringResource(R.string.permission_location)) },
                usage = { Text(stringResource(R.string.permission_location_desc)) },
                required = false,
            ),
        )
    )
    PermissionManager(permissionState = locationPermission)

    fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    // Android asks for background access separately, and only after the foreground grant
    val canAskForBackground = remember(permissionVersion) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            isGranted(Manifest.permission.ACCESS_FINE_LOCATION) &&
            !isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }
    var backgroundRequest by remember { mutableStateOf<(() -> Unit)?>(null) }
    if (canAskForBackground) {
        val backgroundPermission = rememberPermissionState(
            permissions = setOf(
                PermissionInfo(
                    permission = Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                    displayName = { Text(stringResource(R.string.permission_background_location)) },
                    usage = { Text(stringResource(R.string.permission_background_location_desc)) },
                    required = false,
                ),
            )
        )
        PermissionManager(permissionState = backgroundPermission)
        backgroundRequest = backgroundPermission::requestPermissions
    } else {
        backgroundRequest = null
    }

    // Geofences follow the permission state, which can change outside this page
    LifecycleResumeEffect(place.id) {
        permissionVersion++
        scope.launch { runCatching { workflowManager.refresh() } }
        onPauseOrDispose {}
    }

    val locationUnavailable = stringResource(R.string.place_page_location_unavailable)
    val noMapApp = stringResource(R.string.place_page_show_in_maps)
    val latitudeLabel = stringResource(R.string.place_page_latitude)
    val longitudeLabel = stringResource(R.string.place_page_longitude)

    fun useCurrentLocation() {
        if (!locationPermission.allRequiredPermissionsGranted) {
            locationPermission.requestPermissions()
            return
        }
        if (locating) return
        locating = true
        scope.launch {
            try {
                val location = context.fetchCurrentLocation()
                if (location != null) {
                    onUpdate(place.copy(latitude = location.latitude, longitude = location.longitude))
                } else {
                    toaster.show(locationUnavailable, ToastType.Error)
                }
            } finally {
                locating = false
            }
        }
    }

    fun showInMaps() {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:${place.latitude},${place.longitude}?z=17"))
            )
        }.onFailure { error ->
            if (error is ActivityNotFoundException) toaster.show(noMapApp, ToastType.Error)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = innerPadding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            CardGroup {
                formItem {
                    OutlinedTextField(
                        value = place.name,
                        onValueChange = { onUpdate(place.copy(name = it)) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.place_page_name)) },
                        singleLine = true,
                    )
                }
                coordinateField(
                    label = latitudeLabel,
                    value = place.latitude,
                    onChange = { onUpdate(place.copy(latitude = it)) },
                )
                coordinateField(
                    label = longitudeLabel,
                    value = place.longitude,
                    onChange = { onUpdate(place.copy(longitude = it)) },
                )
            }
        }

        item {
            CardGroup {
                formItem(
                    headlineContent = { Text(stringResource(R.string.place_page_radius)) },
                    supportingContent = { Text(stringResource(R.string.place_page_radius_value, place.radiusMeters)) },
                ) {
                    Slider(
                        value = place.radiusMeters.toFloat(),
                        onValueChange = { onUpdate(place.copy(radiusMeters = it.toInt())) },
                        valueRange = Place.MIN_RADIUS_METERS.toFloat()..Place.MAX_RADIUS_METERS.toFloat(),
                        steps = (Place.MAX_RADIUS_METERS - Place.MIN_RADIUS_METERS) / 50 - 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item(
                    onClick = ::showInMaps,
                    headlineContent = { Text(stringResource(R.string.place_page_show_in_maps)) },
                )
            }
        }

        item {
            FilledTonalButton(onClick = ::useCurrentLocation, enabled = !locating) {
                Icon(HugeIcons.LocationAdd01, contentDescription = null)
                Text(stringResource(R.string.place_page_use_current_location))
            }
        }

        // Only while background access is missing and can still be asked for
        backgroundRequest?.let { request ->
            item {
                CardGroup {
                    item(
                        headlineContent = { Text(stringResource(R.string.place_page_background_location)) },
                        supportingContent = { Text(stringResource(R.string.place_page_background_location_desc)) },
                        trailingContent = {
                            TextButton(onClick = request) { Text(stringResource(R.string.place_page_allow)) }
                        },
                    )
                }
            }
        }
    }
}

/** A decimal field that keeps what is typed, so "52." isn't rewritten to "52.0" mid-edit. */
private fun CardGroupScope.coordinateField(
    label: String,
    value: Double,
    onChange: (Double) -> Unit,
) {
    formItem {
        CoordinateFieldContent(label = label, value = value, onChange = onChange)
    }
}

@Composable
private fun CoordinateFieldContent(
    label: String,
    value: Double,
    onChange: (Double) -> Unit,
) {
    var text by remember(label) { mutableStateOf(value.toString()) }
    LaunchedEffect(value) {
        if (text.toDoubleOrNull() != value) text = value.toString()
    }
    OutlinedTextField(
        value = text,
        onValueChange = { next ->
            text = next
            next.toDoubleOrNull()?.let(onChange)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
    )
}
