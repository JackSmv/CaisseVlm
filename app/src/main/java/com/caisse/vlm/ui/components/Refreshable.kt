package com.caisse.vlm.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.caisse.vlm.CaisseApplication
import com.caisse.vlm.R
import com.caisse.vlm.i18n.L10n
import com.caisse.vlm.sync.SyncResult
import kotlinx.coroutines.launch

/** Pull down at the top of a page: syncs with the Google Sheet; screens then update by themselves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            if (refreshing) return@PullToRefreshBox
            refreshing = true
            scope.launch {
                val repo = (context.applicationContext as CaisseApplication).repository
                val message = when (val r = repo.sync.sync()) {
                    is SyncResult.Success ->
                        if (r.sent == 0 && r.received == 0) L10n.string(R.string.data_up_to_date)
                        else L10n.string(R.string.refresh_done, r.sent, r.received)
                    is SyncResult.Failure -> L10n.string(R.string.refresh_failed, r.message)
                    SyncResult.NotConfigured -> L10n.string(R.string.data_up_to_date_no_sync)
                }
                refreshing = false
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        },
        modifier = modifier.fillMaxSize(),
    ) { content() }
}
