package com.vbm.money.tracker.feature.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vbm.money.tracker.core.designsystem.icon.DrawInScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleGlyph
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object OnboardingRoute

fun NavGraphBuilder.onboardingScreen(onFinished: () -> Unit) {
    composable<OnboardingRoute> { OnboardingScreen(onFinished) }
}

private data class Page(val glyph: ScribbleGlyph, val title: Int, val body: Int)

private val pages = listOf(
    Page(ScribbleIcons.Wallet, R.string.feature_onboarding_1_title, R.string.feature_onboarding_1_body),
    Page(ScribbleIcons.Shield, R.string.feature_onboarding_2_title, R.string.feature_onboarding_2_body),
    Page(ScribbleIcons.Reports, R.string.feature_onboarding_3_title, R.string.feature_onboarding_3_body),
)

@Composable
fun OnboardingScreen(onFinished: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val cashName = stringResource(R.string.feature_onboarding_cash)
    OnboardingContent(onStart = { viewModel.startAsGuest(cashName, onFinished) })
}

@Composable
internal fun OnboardingContent(onStart: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == pages.lastIndex
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(Spacing.lg)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (!last) TextButton(onClick = onStart) { Text(stringResource(R.string.feature_onboarding_skip)) }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { index ->
                val page = pages[index]
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(160.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        DrawInScribbleIcon(
                            page.glyph, contentDescription = null, trigger = pager.currentPage == index,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer, size = 88.dp, strokeWidth = 2.6.dp,
                        )
                    }
                    Text(
                        stringResource(page.title),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = Spacing.xl),
                    )
                    Text(
                        stringResource(page.body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = Spacing.md),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = Spacing.lg), horizontalArrangement = Arrangement.Center) {
                repeat(pages.size) { i ->
                    val selected = pager.currentPage == i
                    val width by animateDpAsState(if (selected) 24.dp else 8.dp, label = "dot")
                    val color by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        label = "dot colour",
                    )
                    Box(Modifier.padding(4.dp).height(8.dp).width(width).background(color, CircleShape))
                }
            }
            Button(
                onClick = { if (last) onStart() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(stringResource(if (last) R.string.feature_onboarding_start else R.string.feature_onboarding_next))
            }
            Text(
                stringResource(R.string.feature_onboarding_sign_in_later),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            )
        }
    }
}
