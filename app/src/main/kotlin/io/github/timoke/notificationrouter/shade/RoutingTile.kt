package io.github.timoke.notificationrouter.shade

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.edit
import io.github.timoke.notificationrouter.MainActivity
import io.github.timoke.notificationrouter.Permission
import io.github.timoke.notificationrouter.R
import io.github.timoke.notificationrouter.missingPermissions
import io.github.timoke.notificationrouter.routing.RoutingService
import io.github.timoke.notificationrouter.routing.routingControl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** The main switch in Android's Quick Settings. */
class RoutingTile : TileService() {
    private val scope = CoroutineScope(Dispatchers.Main)
    private var updates: Job? = null

    override fun onTileAdded() = tileWasAdded(this, true)

    override fun onTileRemoved() = tileWasAdded(this, false)

    override fun onStartListening() {
        updates = scope.launch {
            combine(routingControl.state, RoutingService.status) { _, _ -> currentState() }.collect(::show)
        }
    }

    override fun onStopListening() {
        updates?.cancel()
    }

    override fun onClick() {
        when (currentState()) {
            TileState.OFF -> routingControl.setEnabled(true)

            TileState.PAUSED -> routingControl.setPaused(false)

            TileState.ACTIVE, TileState.READY -> routingControl.setEnabled(false)

            TileState.NEEDS_APP -> startActivityAndCollapse(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE
                )
            )
        }
    }

    private fun currentState() = tileState(
        routingControl.state.value,
        RoutingService.status.value,
        permissionsMissing = (missingPermissions(this) - Permission.NOTIFICATIONS).isNotEmpty()
    )

    private fun show(state: TileState) {
        val tile = qsTile ?: return
        tile.state = when (state) {
            TileState.ACTIVE, TileState.READY -> Tile.STATE_ACTIVE
            TileState.OFF, TileState.PAUSED, TileState.NEEDS_APP -> Tile.STATE_INACTIVE
        }
        tile.subtitle = getString(
            when (state) {
                TileState.OFF -> R.string.tile_off
                TileState.PAUSED -> R.string.tile_paused
                TileState.ACTIVE -> R.string.tile_active
                TileState.READY -> R.string.tile_ready
                TileState.NEEDS_APP -> R.string.tile_needs_app
            }
        )
        tile.updateTile()
    }

    companion object {
        private const val ADDED = "tileAdded"
        private var added: MutableStateFlow<Boolean>? = null

        /** Whether the tile is in Quick Settings, so the app does not have to offer it. */
        fun isAdded(context: Context): StateFlow<Boolean> = addedFlow(context).asStateFlow()

        /** Android asks the user to confirm. */
        fun offer(context: Context) = context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(context, RoutingTile::class.java),
            context.getString(R.string.tile_label),
            Icon.createWithResource(context, R.drawable.ic_bell),
            context.mainExecutor
        ) { result ->
            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            ) {
                tileWasAdded(context, true)
            }
        }

        private fun tileWasAdded(context: Context, value: Boolean) {
            prefs(context).edit { putBoolean(ADDED, value) }
            addedFlow(context).value = value
        }

        private fun addedFlow(context: Context) =
            added ?: MutableStateFlow(prefs(context).getBoolean(ADDED, false)).also { added = it }

        private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    }
}
