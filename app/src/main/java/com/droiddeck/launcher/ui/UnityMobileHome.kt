package com.droiddeck.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droiddeck.launcher.R
import com.droiddeck.launcher.frontend.Library
import com.droiddeck.launcher.frontend.UnityZipImporter
import com.droiddeck.launcher.session.GameEnvironmentStore

@Composable
internal fun UnityMobileHome(s: FrontEndState, a: FrontEndActions, page: (@Composable () -> Unit)? = null) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val games = s.steamGames.filter { it.library == Library.ADDED && UnityZipImporter.isManaged(context, it.gameFiles) }
    Box(Modifier.fillMaxSize().background(colors.background)) {
        Column(
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.unity_home_title), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = colors.onBackground)
                    Text(stringResource(R.string.unity_home_subtitle), fontSize = 13.sp, color = colors.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                Button(onClick = a.onImportUnityZip, enabled = !s.busy) {
                    Text(stringResource(R.string.unity_home_import_zip))
                }
            }
            Spacer(Modifier.height(16.dp))
            if (s.sessionRunning) {
                SessionBanner(s, a)
                Spacer(Modifier.height(12.dp))
            }
            RuntimeCard(s, a)
            if (games.isEmpty()) {
                EmptyGames(a, s, Modifier.weight(1f).fillMaxWidth())
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(top = 14.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(games, key = { it.gameIdString }) { game -> UnityGameCard(game, s, a) }
                    item {
                        Text(
                            stringResource(R.string.unity_home_zip_hint),
                            fontSize = 12.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RuntimeCard(s: FrontEndState, a: FrontEndActions) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(18.dp), color = colors.surfaceVariant.copy(alpha = 0.65f)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            when {
                s.busy -> {
                    Text(s.stage.ifBlank { stringResource(R.string.unity_home_runtime_preparing) }, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                    Spacer(Modifier.height(8.dp))
                    if (s.percent >= 0) {
                        LinearProgressIndicator(progress = { s.percent.coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth().height(6.dp))
                        Spacer(Modifier.height(6.dp))
                        Text("${s.percent}%", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp))
                    }
                }
                s.ready -> {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.unity_home_runtime_ready), fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                            s.installed?.takeIf { it.isNotBlank() }?.let {
                                Text(stringResource(R.string.unity_home_runtime_version, it), fontSize = 12.sp, color = colors.onSurfaceVariant)
                            }
                        }
                        TextButton(onClick = a.onRuntime, enabled = !s.runtimeActionsBlocked) {
                            Text(stringResource(R.string.unity_home_runtime_manage))
                        }
                    }
                }
                else -> {
                    Text(stringResource(R.string.unity_home_runtime_prepare), fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                    Text(stringResource(R.string.unity_home_runtime_prepare_hint), fontSize = 13.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = a.onRuntime, enabled = !s.runtimeActionsBlocked) {
                        Text(stringResource(if (s.available == null) R.string.unity_home_runtime_check else R.string.unity_home_runtime_install))
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionBanner(s: FrontEndState, a: FrontEndActions) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(18.dp), color = colors.primary.copy(alpha = 0.16f)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.unity_home_running), fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                s.running?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, color = colors.onSurfaceVariant) }
            }
            Button(onClick = a.onResume) { Text(stringResource(R.string.unity_home_resume)) }
        }
    }
}

@Composable
private fun EmptyGames(a: FrontEndActions, s: FrontEndState, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.unity_home_empty_title), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
            Text(
                stringResource(R.string.unity_home_empty_hint),
                fontSize = 14.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )
            OutlinedButton(onClick = a.onImportUnityZip, enabled = !s.busy) {
                Text(stringResource(R.string.unity_home_empty_action))
            }
        }
    }
}

@Composable
private fun UnityGameCard(game: Library.SteamGame, s: FrontEndState, a: FrontEndActions) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val preparing = game.launchKey in s.preparingGames
    val canStart = s.ready && !s.busy && !s.sessionRunning && !preparing
    Surface(shape = RoundedCornerShape(18.dp), color = colors.surface) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(game.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                game.gameFiles?.name?.takeIf { it.isNotBlank() }?.let {
                    Text(it, fontSize = 12.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = {
                    GameEnvironmentStore.setGameNoSteam(context.applicationContext, game.profileKey, true)
                    a.onSteamGame(game)
                },
                enabled = canStart,
            ) {
                Text(stringResource(when { preparing -> R.string.unity_home_starting; !s.ready -> R.string.unity_home_need_runtime; else -> R.string.unity_home_start }))
            }
        }
    }
}
