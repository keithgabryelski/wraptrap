package com.gabryelski.wraptrap.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gabryelski.wraptrap.GameViewModel
import com.gabryelski.wraptrap.R
import com.gabryelski.wraptrap.Screen

@Composable
fun AboutScreen(vm: GameViewModel) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    Column(
        Modifier.fillMaxSize().tvSafe(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Image(
            painterResource(R.drawable.splash),
            contentDescription = "WrapTrap",
            modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Fit,
        )
        Text(
            "Dedicated to Al Rogers of Tiffany Elementary circa 1976.\nThank you for being my first computer science teacher.",
            style = MaterialTheme.typography.titleMedium,
            fontStyle = FontStyle.Italic,
            textAlign = TextAlign.Center,
            color = WrapColors.OnSurface,
        )
        TvButton("Back", { vm.show(Screen.HELP) }, Modifier.width(240.dp), autoFocus = true)
        Text("Version $version", style = MaterialTheme.typography.bodyMedium, color = WrapColors.OnSurfaceDim)
    }
}
