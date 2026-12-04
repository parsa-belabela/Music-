package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.audio.AmbientPalette
import com.example.data.model.AppLanguage
import com.example.monetization.AchievementItem
import com.example.monetization.AchievementManager
import com.example.ui.theme.GlassThickness
import com.example.ui.theme.LiquidMotion
import com.example.ui.theme.iosTouchFlex
import com.example.ui.theme.liquidGlass

@Composable
fun AchievementsDialog(
    achievements: List<AchievementItem>,
    palette: AmbientPalette,
    lang: AppLanguage,
    onDismiss: () -> Unit,
    onRewardClaimed: (Int) -> Unit
) {
    val context = LocalContext.current
    val gold = Color(0xFFFBBF24)
    val isFa = lang == AppLanguage.PERSIAN

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(30.dp),
                    thickness = GlassThickness.THICK,
                    tintColor = Color(0xFF14151B),
                    tintAlpha = 0.42f,
                    borderWidth = 1.dp,
                    accentColor = Color.White.copy(alpha = 0.30f)
                )
                .padding(20.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(gold.copy(alpha = 0.16f))
                        .border(1.dp, gold.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = gold,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (isFa) "دستاوردها و هدایای وفاداری" else "Achievements & Loyalty Gifts",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (isFa)
                        "با گوش دادن مستمر به موسیقی، دستاورد کسب کنید و اشتراک ویژه هدیه بگیرید."
                    else
                        "Earn milestones by listening to music and unlock loyalty passes.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color(0xFFB4B4C4),
                        fontSize = 12.sp
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(achievements) { item ->
                        AchievementRow(
                            item = item,
                            lang = lang,
                            onClaim = {
                                val hours = AchievementManager.claimReward(context, item.id)
                                if (hours > 0) {
                                    Toast.makeText(
                                        context,
                                        if (isFa) "هدیه $hours ساعته VIP با موفقیت فعال شد"
                                        else "$hours hours of VIP pass unlocked",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    onRewardClaimed(hours)
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .iosTouchFlex(pressedScale = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (isFa) "بستن" else "Close",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun AchievementRow(
    item: AchievementItem,
    lang: AppLanguage,
    onClaim: () -> Unit
) {
    val gold = Color(0xFFFBBF24)
    val mint = Color(0xFF34D399)
    val isFa = lang == AppLanguage.PERSIAN
    val targetProgress = if (item.target > 0) (item.current.toFloat() / item.target.toFloat()).coerceIn(0f, 1f) else 1f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = LiquidMotion.iosSheet(),
        label = "achievementProgress_${item.id}"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(
                0.9.dp,
                if (item.isUnlocked) gold.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(18.dp)
            )
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) item.titleFa else item.titleEn,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isFa) item.descFa else item.descEn,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFFA8A8B8),
                            fontSize = 11.5.sp
                        )
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (item.isUnlocked) {
                    if (item.isRewardClaimed) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(mint.copy(alpha = 0.18f))
                                .border(0.6.dp, mint.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = mint,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isFa) "دریافت شده" else "Claimed",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = mint,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    } else if (item.vipRewardHours > 0) {
                        Button(
                            onClick = onClaim,
                            colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color.Black),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.iosTouchFlex(pressedScale = 0.94f)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isFa) "دریافت VIP" else "Claim VIP",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.38f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Smooth Animated Liquid Progress Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedProgress)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                Brush.horizontalGradient(
                                    if (item.isUnlocked) listOf(gold, Color(0xFFFDE68A))
                                    else listOf(mint, Color(0xFF5EEAD4))
                                )
                            )
                    )
                }

                Text(
                    text = "${item.current} / ${item.target}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFFB8B8C8),
                        fontSize = 10.5.sp,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}
