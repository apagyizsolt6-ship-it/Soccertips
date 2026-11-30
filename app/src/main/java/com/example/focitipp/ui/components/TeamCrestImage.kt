package com.example.focitipp.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.focitipp.StatPalService
import com.example.focitipp.ui.theme.AccentCyan
import com.example.focitipp.ui.theme.LocalAppDark
import com.example.focitipp.ui.theme.appHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL

private val memoryCache = mutableMapOf<String, Bitmap>()

@Composable
fun TeamCrestImage(
    teamId: String,
    apiKey: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalAppDark.current
    var bitmap by remember(teamId, apiKey) {
        mutableStateOf(memoryCache[teamId])
    }

    LaunchedEffect(teamId, apiKey) {
        if (teamId.isBlank() || apiKey.isBlank()) {
            bitmap = null
            return@LaunchedEffect
        }

        // Memory cache hit
        memoryCache[teamId]?.let {
            bitmap = it
            return@LaunchedEffect
        }

        // Disk cache
        val cacheFile = File(context.cacheDir, "crest_$teamId.png")
        if (cacheFile.exists()) {
            try {
                val cached = BitmapFactory.decodeFile(cacheFile.absolutePath)
                if (cached != null) {
                    memoryCache[teamId] = cached
                    bitmap = cached
                    return@LaunchedEffect
                }
            } catch (_: Exception) {}
        }

        // Network
        val loaded = withContext(Dispatchers.IO) {
            try {
                URL(StatPalService.buildTeamImageUrl(teamId, apiKey)).openStream().use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    if (bmp != null) {
                        try {
                            FileOutputStream(cacheFile).use { out ->
                                bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                            }
                        } catch (_: Exception) {}
                        memoryCache[teamId] = bmp
                    }
                    bmp
                }
            } catch (_: Exception) {
                null
            }
        }
        bitmap = loaded
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = "Csapatlogó",
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(appHeader(isDark))
                .padding(4.dp)
        )
    } else {
        Box(
            modifier = modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(appHeader(isDark)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "⚽",
                style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                color = AccentCyan
            )
        }
    }
}
