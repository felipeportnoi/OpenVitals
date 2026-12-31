package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.theme.Spacing

private val LineWidth = 200.dp
private val LineHeight = 24.dp
private val CardHeight = 104.dp

/** The home screen's shape while the first day is read: the three rings, a line, the two monitors and cards. */
@Composable
internal fun TodaySkeleton(modifier: Modifier = Modifier) {
    val loading = stringResource(R.string.loading)
    Column(
        modifier = modifier
            .fillMaxSize()
            .homeBackdrop()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xxl)
            .clearAndSetSemantics { contentDescription = loading },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            repeat(3) { Box(Modifier.weight(1f).aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)) }
        }
        Block(LineHeight, Modifier.width(LineWidth))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            repeat(2) { Block(CardHeight, Modifier.weight(1f)) }
        }
        repeat(2) { Block(CardHeight, Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun Block(height: Dp, modifier: Modifier) {
    Box(modifier.height(height).background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium))
}
