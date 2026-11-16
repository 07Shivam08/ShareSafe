package com.sharesafe.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sharesafe.app.ui.components.AppIcons
import com.sharesafe.app.ui.components.rememberWindowInfo
import kotlinx.coroutines.launch

private data class Page(val icon: ImageVector, val title: String, val body: String)

private val pages = listOf(
    Page(
        AppIcons.Shield, "Share screenshots without oversharing",
        "ShareSafe finds card and account numbers, IDs, one-time codes, phone numbers, addresses, faces and payment QR codes, and covers them with solid boxes.",
    ),
    Page(
        AppIcons.Share, "It lives in your share menu",
        "Screenshot → Share → \"Redact with ShareSafe\" → check the boxes → Share safely. It goes on to WhatsApp or wherever you were sending it.",
    ),
    Page(
        AppIcons.VisibilityOff, "Nothing leaves your phone",
        "All detection runs on the device. No accounts, no analytics, no uploads. Location and other hidden photo data are removed, and originals are never kept.",
    ),
)

/** PRD Phase 9: three screens — what it does, how to share to it, the privacy promise. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val window = rememberWindowInfo()
    // Centred, at most 560dp wide: one readable column on tablets, edge to edge on phones.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding(), contentAlignment = Alignment.Center) {
    Column(Modifier.fillMaxHeight().widthIn(max = 560.dp).padding(horizontal = 24.dp, vertical = if (window.short) 8.dp else 24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDone) { Text("Skip") }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val p = pages[i]
            val badge: @Composable (Int) -> Unit = { size ->
                Box(
                    Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.31f).dp)).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) { Icon(p.icon, null, Modifier.size((size * 0.46f).dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
            }
            if (window.short) {
                // Landscape phone: icon beside the text so nothing is pushed off the screen.
                Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    badge(88)
                    Spacer(Modifier.width(24.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(8.dp))
                        Text(p.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    badge(if (window.heightDp < 640) 104 else 140)
                    Spacer(Modifier.height(if (window.heightDp < 640) 24.dp else 40.dp))
                    Text(p.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Text(p.body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = if (window.short) 8.dp else 16.dp), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                Box(
                    Modifier.padding(4.dp).height(8.dp).width(if (i == pager.currentPage) 24.dp else 8.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
        Button(
            onClick = { if (pager.currentPage == pages.lastIndex) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) { Text(if (pager.currentPage == pages.lastIndex) "Get started" else "Next") }
    }
    }
}
