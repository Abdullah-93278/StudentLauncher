package com.studentos.launcher.launcher

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.R

private val BoyBlue = Color(0xFF4C8DFF)
private val GirlRose = Color(0xFFF77FB0)

/**
 * First-run welcome. The greeting switches between "نورت/ي" / "نورت" / "نورتي" as soon as a card
 * is picked; "متابعة" saves the choice and the caller fades this overlay out.
 */
@Composable
fun WelcomeScreen(onDone: (isFemale: Boolean) -> Unit, modifier: Modifier = Modifier) {
    var choice by remember { mutableStateOf<Boolean?>(null) } // true = girl, false = boy

    Box(modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        Image(
            painterResource(R.drawable.default_wallpaper), null,
            Modifier.fillMaxSize().blur(14.dp), contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(Color(0xB3101420)))

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Crossfade(targetState = choice, animationSpec = tween(250), label = "greeting") { c ->
                Text(
                    stringResource(
                        when (c) {
                            null -> R.string.welcome_greeting
                            true -> R.string.welcome_greeting_female
                            false -> R.string.welcome_greeting_male
                        }
                    ),
                    color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(28.dp))

            Row(
                Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ChoiceCard("👦", stringResource(R.string.gender_boy), BoyBlue, choice == false, { choice = false }, Modifier.weight(1f))
                ChoiceCard("👧", stringResource(R.string.gender_girl), GirlRose, choice == true, { choice = true }, Modifier.weight(1f))
            }

            Spacer(Modifier.height(28.dp))
            Button(onClick = { choice?.let(onDone) }, enabled = choice != null) {
                Text(stringResource(R.string.welcome_continue), fontSize = 18.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun ChoiceCard(
    emoji: String,
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(accent.copy(alpha = if (selected) 0.38f else 0.14f), tween(200), label = "bg")
    val border by animateColorAsState(if (selected) accent else accent.copy(alpha = 0.4f), tween(200), label = "border")
    val scale by animateFloatAsState(
        if (selected) 1.05f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "scale",
    )
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(20.dp))
            .background(background)
            .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, fontSize = 40.sp)
        Text(label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}
