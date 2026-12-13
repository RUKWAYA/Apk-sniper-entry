package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles

data class RecommendedIbBroker(
    val id: String,
    val name: String,
    val platformBadge: String,
    val partnerTag: String,
    val url: String,
)

private val RECOMMENDED_IB_BROKERS = listOf(
    RecommendedIbBroker(
        id = "xm_partner",
        name = "XM / Partner Broker",
        platformBadge = "MT4 · MT5",
        partnerTag = "Partner IB · affs.click/t2wGW",
        url = "https://affs.click/t2wGW",
    ),
    RecommendedIbBroker(
        id = "exness",
        name = "Exness",
        platformBadge = "MT4 · MT5",
        partnerTag = "Partner IB · d1at2p0vjr",
        url = "https://one.toexness.com/a/d1at2p0vjr",
    ),
    RecommendedIbBroker(
        id = "weltrade",
        name = "Weltrade",
        platformBadge = "MT4 · MT5",
        partnerTag = "Partner IB · bta=95409",
        url = "https://track.gowt.me/visit/?bta=95409&brand=weltrade",
    ),
    RecommendedIbBroker(
        id = "headway",
        name = "Headway",
        platformBadge = "MT4 · MT5",
        partnerTag = "Partner IB · hwp=82dca5",
        url = "https://headway.partners/user/signup?hwp=82dca5",
    ),
    RecommendedIbBroker(
        id = "fbs",
        name = "FBS",
        platformBadge = "MT4 · MT5",
        partnerTag = "Partner IB · ibl=901058",
        url = "https://fbs.partners?ibl=901058&ibp=36010658",
    ),
    RecommendedIbBroker(
        id = "deriv",
        name = "Deriv",
        platformBadge = "MT5",
        partnerTag = "Partner IB · ZENQBF34T4YH",
        url = "https://t.deriv.link?t=ZENQBF34T4YH",
    ),
)

@Composable
fun RecommendedIbBrokersCard(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalMarketColors.current
    var feedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .testTag("recommended_ib_brokers_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.goldContainer)
                    .border(1.dp, colors.goldAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.VerifiedUser,
                    contentDescription = null,
                    tint = colors.onGoldContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.section_recommended_ib),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.recommended_ib_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            }
        }

        RECOMMENDED_IB_BROKERS.forEachIndexed { index, broker ->
            if (index > 0) {
                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.55f))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = broker.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        StatusChip(label = broker.platformBadge, accent = colors.goldAccent)
                    }
                    Text(
                        text = broker.partnerTag,
                        style = MarketTextStyles.monoSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = {
                            copyIbLink(context, broker.name, broker.url)
                            feedback = "Copied ${broker.name} IB link"
                        },
                        modifier = Modifier.testTag("ib_copy_${broker.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy ${broker.name} partner link",
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Button(
                        onClick = {
                            val opened = openExternalIbUrl(context, broker.url)
                            if (!opened) {
                                copyIbLink(context, broker.name, broker.url)
                                feedback = "No browser app found — copied ${broker.name} IB link"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.goldAccent,
                            contentColor = colors.onGoldContainer,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("ib_open_${broker.id}"),
                    ) {
                        Text(
                            text = stringResource(R.string.label_open_ib),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        feedback?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.labelMedium,
                color = colors.bullish,
            )
        }

        Text(
            text = stringResource(R.string.recommended_ib_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
    }
}

private fun openExternalIbUrl(context: Context, url: String): Boolean =
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

private fun copyIbLink(context: Context, label: String, url: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("$label IB Link", url))
}
