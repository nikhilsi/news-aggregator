package com.omspark.clearnews.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.Instant

/** The app's clock. Tests set their own. */
val LocalClock = staticCompositionLocalOf<() -> Instant> { Instant::now }

/** The time, read again every minute while the screen shows, so "5m ago" stays true. */
@Composable
fun rememberNow(): State<Instant> {
    val clock = LocalClock.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(clock(), clock, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = clock()
                delay(MINUTE - value.toEpochMilli() % MINUTE)
            }
        }
    }
}

private const val MINUTE = 60_000L
