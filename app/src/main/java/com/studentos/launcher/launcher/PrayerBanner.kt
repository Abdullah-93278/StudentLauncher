package com.studentos.launcher.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.R
import com.studentos.launcher.tools.prayer.Prayer

/** Subtle in-launcher prayer-time banner (shown instead of a system notification while the launcher is visible). */
@Composable
fun PrayerBanner(prayer: Prayer, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    PopupSurface(modifier.widthIn(max = 320.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("🕌", fontSize = 20.sp)
            Text(
                stringResource(R.string.adhan_notification_text, stringResource(prayer.nameRes)),
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.adhan_banner_ok)) }
        }
    }
}
