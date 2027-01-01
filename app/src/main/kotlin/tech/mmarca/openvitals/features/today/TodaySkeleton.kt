package tech.mmarca.openvitals.features.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.theme.DayTone
import tech.mmarca.openvitals.ui.theme.Spacing

private val LineWidth = 200.dp
private val LineHeight = 32.dp
private val CardHeight = 128.dp

/** The home screen's shape while the first day is read: the coloured top with a line and three rings, then cards. */
@Composable
internal fun TodaySkeleton(tone: DayTone, modifier: Modifier = Modifier) {
    val loading = stringResource(R.string.loading)
    Column(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        HeroGround(tone) {
            Box(Modifier.padding(top = Spacing.xxl).size(LineWidth, LineHeight).background(HeroShade, MaterialTheme.shapes.medium))
            Row(modifier = Modifier.padding(vertical = Spacing.xl), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                repeat(3) { Box(Modifier.weight(1f).aspectRatio(1f).background(HeroShade, CircleShape)) }
            }
        }
        Row(modifier = Modifier.padding(horizontal = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            repeat(2) { Block(CardHeight, Modifier.weight(1f)) }
        }
        repeat(2) { Block(CardHeight, Modifier.padding(horizontal = Spacing.lg).fillMaxWidth()) }
    }
}

@Composable
private fun Block(height: Dp, modifier: Modifier) {
    Box(modifier.height(height).background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium))
}
