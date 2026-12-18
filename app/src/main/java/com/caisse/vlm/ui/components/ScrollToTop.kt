package com.caisse.vlm.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardDoubleArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.caisse.vlm.R
import kotlinx.coroutines.launch

/** Round button shown once the top of [state]'s list has scrolled out of sight: goes back to the top. */
@Composable
fun ScrollToTopButton(state: LazyListState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val visible by remember { derivedStateOf { state.firstVisibleItemIndex > 0 } }
    AnimatedVisibility(visible, modifier, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
        SmallFloatingActionButton(
            onClick = {
                scope.launch {
                    // From far down, jump close to the top first: a long animated scroll would be slow.
                    if (state.firstVisibleItemIndex > 15) state.scrollToItem(5)
                    state.animateScrollToItem(0)
                }
            },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) { Icon(Icons.Outlined.KeyboardDoubleArrowUp, stringResource(R.string.back_to_top)) }
    }
}
