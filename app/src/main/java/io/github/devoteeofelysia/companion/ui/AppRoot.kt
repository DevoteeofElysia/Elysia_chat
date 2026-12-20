package io.github.devoteeofelysia.companion.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.BuildConfig
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.ui.campus.DdlScreen
import io.github.devoteeofelysia.companion.ui.campus.ExpenseLedgerScreen
import io.github.devoteeofelysia.companion.ui.campus.FlashcardScreen
import io.github.devoteeofelysia.companion.ui.campus.GpaReportScreen
import io.github.devoteeofelysia.companion.ui.campus.TimetableScreen
import io.github.devoteeofelysia.companion.ui.chat.ChatScreen
import io.github.devoteeofelysia.companion.ui.cost.CostScreen
import io.github.devoteeofelysia.companion.ui.drawer.AppDrawerContent
import io.github.devoteeofelysia.companion.ui.drawer.Screens
import io.github.devoteeofelysia.companion.ui.memory.MemoryDiaryScreen
import io.github.devoteeofelysia.companion.ui.onboarding.OnboardingScreen
import io.github.devoteeofelysia.companion.ui.persona.LoreBookScreen
import io.github.devoteeofelysia.companion.ui.settings.ApiKeyScreen
import io.github.devoteeofelysia.companion.ui.settings.PlaceholderScreen
import io.github.devoteeofelysia.companion.ui.settings.SettingsScreen
import io.github.devoteeofelysia.companion.ui.splash.SplashScreen
import io.github.devoteeofelysia.companion.ui.study.StudyScreen
import kotlinx.coroutines.launch

@Composable
fun AppRoot() {
    var ready by rememberSaveable { mutableStateOf(false) }
    var screen by rememberSaveable { mutableStateOf(Screens.CHAT) }
    var chatDraft by remember { mutableStateOf<String?>(null) }
    var showExit by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val chatListState = rememberLazyListState()
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp

    val onboarded by app.container.settings.onboardingDone
        .collectAsStateWithLifecycle(initialValue = null)

    // 主界面按返回：抽屉开着先关抽屉，否则弹二次确认；子界面由各自的 BackHandler 接管
    BackHandler(enabled = ready && onboarded == true && screen == Screens.CHAT) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            showExit = true
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = ready && onboarded == true,
        drawerContent = {
            AppDrawerContent(current = screen) { target ->
                screen = target
                scope.launch { drawerState.close() }
            }
        },
    ) {
        Crossfade(
            targetState = ready,
            animationSpec = tween(durationMillis = 450),
            label = "root",
        ) { isReady ->
            when {
                !isReady -> SplashScreen(onFinished = { ready = true })
                onboarded == null -> Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                )

                onboarded == false -> OnboardingScreen(onDone = { })
                screen == Screens.MEMORY || screen == Screens.DIARY -> MemoryDiaryScreen(
                    onBack = { screen = Screens.CHAT },
                )
                screen == Screens.DDL -> DdlScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.TIMETABLE -> TimetableScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.FLASHCARD -> FlashcardScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.EXPENSE -> ExpenseLedgerScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.GPA_REPORT -> GpaReportScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.LORE_BOOK -> LoreBookScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.STUDY -> StudyScreen(
                    onBack = { screen = Screens.CHAT },
                    onFeynmanReview = { prompt ->
                        chatDraft = prompt
                        screen = Screens.CHAT
                    },
                )
                screen == Screens.REMINDER -> DdlScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.COST -> CostScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.API_KEY -> ApiKeyScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.SETTINGS -> SettingsScreen(onBack = { screen = Screens.CHAT })
                screen == Screens.ABOUT -> PlaceholderScreen(
                    title = "关于 Eternal",
                    body = "Eternal（爱莉希雅陪伴）v${BuildConfig.VERSION_NAME}\n\n" +
                        "非官方同人作品，与米哈游无任何关联。角色与相关美术素材版权归米哈游所有，" +
                        "仅个人非商业使用。\n\n开源协议：MIT",
                    onBack = { screen = Screens.CHAT },
                )

                else -> ChatScreen(
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    listState = chatListState,
                    initialDraft = chatDraft,
                    onDraftConsumed = { chatDraft = null },
                )
            }
        }
    }

    if (showExit) {
        AlertDialog(
            onDismissRequest = { showExit = false },
            title = { Text("要走了吗？") },
            text = { Text("爱莉希雅会在这儿等你的♪") },
            confirmButton = {
                TextButton(onClick = {
                    showExit = false
                    (context as? Activity)?.finish()
                }) { Text("退出") }
            },
            dismissButton = {
                TextButton(onClick = { showExit = false }) { Text("再聊会儿") }
            },
        )
    }
}
