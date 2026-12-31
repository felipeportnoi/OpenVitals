package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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

private val HeroWidth = 160.dp
private val HeroHeight = 88.dp
private val FigureHeight = 64.dp
private val RowHeight = 56.dp

/** The home screen's shape while the first day is read: the big figure, the three under it, and rows. */
@Composable
internal fun TodaySkeleton(modifier: Modifier = Modifier) {
    val loading = stringResource(R.string.loading)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xxl)
            .clearAndSetSemantics { contentDescription = loading },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        Block(HeroHeight, Modifier.width(HeroWidth))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            repeat(3) { Block(FigureHeight, Modifier.weight(1f)) }
        }
        repeat(3) { Block(RowHeight, Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun Block(height: Dp, modifier: Modifier) {
    Box(modifier.height(height).background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium))
}
