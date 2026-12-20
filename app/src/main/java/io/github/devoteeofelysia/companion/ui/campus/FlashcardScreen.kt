package io.github.devoteeofelysia.companion.ui.campus

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.campus.FlashcardAiGenerator
import io.github.devoteeofelysia.companion.data.db.FlashcardEntity
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService
import io.github.devoteeofelysia.companion.pet.PetTrigger
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 爱莉抽背（Eternal v1.7.0 差异化 3D 叠卡视觉）：
 * - 居中立体堆叠闪卡 + 点击翻转显示/隐去爱莉参考要点；
 * - 间隔重复三档自评（没记住 10m / 有点模糊 明天 / 秒答 间隔翻倍 +5♥）；
 * - 支持 AI 课堂笔记一键批量生卡、手动建卡与全部卡库管理。
 */
@Composable
fun FlashcardScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val dao = app.container.db.flashcardDao()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalElysiaPalette.current
    val isDark = palette.isDark

    val allCards by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val now = System.currentTimeMillis()
    val dueCards = remember(allCards) {
        val ts = System.currentTimeMillis()
        allCards.filter { it.nextReviewAt <= ts + 60_000L }
    }
    var reviewAllMode by remember { mutableStateOf(false) }
    val deck = if (dueCards.isNotEmpty() && !reviewAllMode) dueCards else allCards
    var cardIndex by remember { mutableIntStateOf(0) }
    val currentCard = deck.getOrNull(cardIndex.coerceIn(0, (deck.size - 1).coerceAtLeast(0)))

    var answerRevealed by remember { mutableStateOf(false) }
    var streak by remember { mutableIntStateOf(0) }
    var reviewedToday by remember { mutableIntStateOf(0) }
    var showAiGen by remember { mutableStateOf(false) }
    var showManualAdd by remember { mutableStateOf(false) }
    var showDeckList by remember { mutableStateOf(false) }

    fun gradeCard(card: FlashcardEntity, quality: Int) {
        // quality: 0=没记住(10m), 1=有点模糊(1天), 2=秒答(间隔翻倍)
        val ts = System.currentTimeMillis()
        val (nextAt, nextInterval) = when (quality) {
            0 -> (ts + 10 * 60_000L) to 0
            1 -> (ts + 86_400_000L) to 1
            else -> {
                val days = (card.intervalDays * 2 + 2).coerceIn(2, 30)
                (ts + days * 86_400_000L) to days
            }
        }
        scope.launch {
            withContext(Dispatchers.IO) {
                dao.update(card.copy(nextReviewAt = nextAt, intervalDays = nextInterval))
            }
            answerRevealed = false
            reviewedToday++
            if (quality == 2) {
                streak++
                app.container.petStore.applyInteraction(affectionDelta = 5, moodDelta = 6)
                if (streak % 3 == 0) {
                    ElysiaPetOverlayService.notifyAppEvent(context, PetTrigger.STUDY_COMPLETE)
                }
            } else {
                streak = 0
            }
            if (reviewAllMode && deck.isNotEmpty()) {
                cardIndex = (cardIndex + 1) % deck.size
            } else {
                cardIndex = 0
            }
        }
    }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("←", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.iconChipTint)
                        }
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "爱莉抽背 ♪",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "遗忘曲线智能排期 · 待复习 ${dueCards.size} / 共 ${allCards.size} 张",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.subtitleColor,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { showAiGen = true },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Transparent,
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(Brush.linearGradient(listOf(Color(0xFFEB72A8), Color(0xFFB57AE6))))
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                            ) {
                                Text("+ AI 生卡", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        Surface(
                            modifier = Modifier.clip(CircleShape).clickable { showManualAdd = true },
                            shape = CircleShape,
                            color = palette.pillPurpleBg,
                        ) {
                            Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                                Text("+", color = palette.pillPurpleFg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // 顶部进度条 + 全部卡库入口
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val totalTarget = (dueCards.size + reviewedToday).coerceAtLeast(1)
                    val progress = (reviewedToday.toFloat() / totalTarget.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0x33D496C0)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceAtLeast(if (allCards.isNotEmpty()) 0.08f else 0f))
                                .height(7.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFFEC6DA6), Color(0xFFA976E8)))),
                        )
                    }
                    Text(
                        text = "已背 $reviewedToday · 管理卡库(${allCards.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.subtitleColor,
                        modifier = Modifier.clickable { showDeckList = true },
                    )
                }

                // 中央 3D 堆叠闪卡舞台
                if (allCards.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.2.dp, palette.cardBorder),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("✿ 复习卡匣还是空的哦", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    text = "1. 在聊天页拍题识图后，点「★ 一键收进复习卡」会自动出现在这里；\n2. 或者点右上角「+ AI 生卡」，贴一段笔记就能自动拆出考前闪卡♪",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 19.sp,
                                    textAlign = TextAlign.Center,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TextButton(onClick = { showAiGen = true }) { Text("✨ AI 笔记生卡") }
                                    TextButton(onClick = { showManualAdd = true }) { Text("+ 手动建一张") }
                                }
                            }
                        }
                    }
                } else if (dueCards.isEmpty() && !reviewAllMode) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.2.dp, palette.cardBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("✦ 今日待背闪卡全部通关啦 ♪", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    text = "这些知识点都已经按遗忘曲线排好下一次抽考时间了。想趁热再过一遍全部 ${allCards.size} 张吗？",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            reviewAllMode = true
                                            cardIndex = 0
                                            answerRevealed = false
                                        },
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.Transparent,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .background(Brush.linearGradient(listOf(Color(0xFFEB72A8), Color(0xFFB57AE6))))
                                            .padding(horizontal = 20.dp, vertical = 10.dp),
                                    ) {
                                        Text("自由再刷一轮 ♪", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else if (currentCard != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        // 底层两张景深卡，营造立体叠卡感
                        if (deck.size >= 3) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.84f)
                                    .height(370.dp)
                                    .offset(y = 22.dp)
                                    .scale(0.94f)
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(if (isDark) Color(0xFF281D3D) else Color(0xAAECD8F8))
                            )
                        }
                        if (deck.size >= 2) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .height(380.dp)
                                    .offset(y = 12.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(if (isDark) Color(0xFF32224A) else Color(0xCCFFEEF7))
                            )
                        }

                        // 主闪卡
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(392.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .clickable { answerRevealed = !answerRevealed },
                            shape = RoundedCornerShape(26.dp),
                            color = if (isDark) Color(0xFF251A38) else Color(0xFFFFFDFB),
                            border = BorderStroke(1.5.dp, Color(0x70EA7EAE)),
                            shadowElevation = 10.dp,
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // 顶部卡片彩带
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.horizontalGradient(
                                                if (isDark) listOf(Color(0xFF492448), Color(0xFF362254))
                                                else listOf(Color(0x77F8C4DE), Color(0x66DCC4F8))
                                            )
                                        )
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "✦ ${currentCard.tag}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFFFFCFE4) else Color(0xFF7B2A63),
                                    )
                                    Text(
                                        text = if (reviewAllMode) "自由模式 ${cardIndex + 1}/${deck.size}" else "待背剩余 ${deck.size} 张",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) Color(0xFFE0C2FA) else Color(0xFF8C497B),
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 18.dp, vertical = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = "QUESTION · 题目",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFB4528A),
                                    )
                                    Text(
                                        text = currentCard.front,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 23.sp,
                                    )

                                    HorizontalDivider(color = Color(0x38D482B0))

                                    AnimatedVisibility(visible = answerRevealed) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "ANSWER · 爱莉的参考要点",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isDark) Color(0xFFD5B0FA) else Color(0xFF7C46AD),
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isDark) Color(0xFF33234B) else Color(0xFFFBF3FA),
                                                border = BorderStroke(1.dp, Color(0x45C06CE0)),
                                            ) {
                                                Text(
                                                    text = currentCard.back,
                                                    modifier = Modifier.padding(13.dp),
                                                    fontSize = 13.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    lineHeight = 20.sp,
                                                )
                                            }
                                        }
                                    }

                                    if (!answerRevealed) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 34.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = palette.pillPinkBg,
                                            ) {
                                                Text(
                                                    text = "先在心里想想答案，轻点卡片翻面查看 ↻",
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = palette.pillPinkFg,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 底部三档 SRS 自评按钮
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SrsButton(
                            title = "没记住",
                            sub = "10 分钟后再考",
                            bg = Color(0x24EB5880),
                            fg = if (isDark) Color(0xFFFFB4C8) else Color(0xFFB82954),
                            modifier = Modifier.weight(1f),
                            onClick = { gradeCard(currentCard, 0) },
                        )
                        SrsButton(
                            title = "有点模糊",
                            sub = "明天复习",
                            bg = Color(0x28F0A248),
                            fg = if (isDark) Color(0xFFFFD8A8) else Color(0xFF9E5912),
                            modifier = Modifier.weight(1f),
                            onClick = { gradeCard(currentCard, 1) },
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { gradeCard(currentCard, 2) },
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Transparent,
                        ) {
                            Column(
                                modifier = Modifier
                                    .background(Brush.linearGradient(listOf(Color(0xFFEA70A7), Color(0xFFAD76E6))))
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("秒答 ✓", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                val nextDays = (currentCard.intervalDays * 2 + 2).coerceIn(2, 30)
                                Text("${nextDays}天后 · +5♥", fontSize = 10.sp, color = Color.White.copy(alpha = 0.88f))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // 底部爱莉鼓励轻语
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        ElysiaAvatar(size = 30.dp, ringWidth = 1.5.dp)
                        val cheer = when {
                            streak >= 5 -> "连续答对 $streak 张啦，你的记忆力真让人惊艳呢♪"
                            streak >= 2 -> "已经连对 $streak 张了哦，保持这个节奏继续推进吧♪"
                            else -> "慢慢来就好，把每一次卡壳都变成考试时的笃定哦♪"
                        }
                        Text(
                            text = cheer,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 16.sp,
                        )
                    }
                }
            }
        }
    }

    if (showAiGen) {
        AiFlashcardDialog(
            onDismiss = { showAiGen = false },
            onGenerate = { notes, tag ->
                FlashcardAiGenerator.generateFromNotes(app.container, notes, tag)
            },
            onDone = { count ->
                showAiGen = false
                reviewAllMode = false
                cardIndex = 0
                scope.launch { snackbar.showSnackbar("爱莉帮你从笔记里整理出了 $count 张复习闪卡 ♪") }
            },
        )
    }

    if (showManualAdd) {
        ManualFlashcardDialog(
            onDismiss = { showManualAdd = false },
            onSave = { front, back, tag ->
                showManualAdd = false
                scope.launch {
                    withContext(Dispatchers.IO) {
                        dao.insert(
                            FlashcardEntity(
                                front = front,
                                back = back,
                                tag = tag.ifBlank { "手动闪卡" },
                                nextReviewAt = System.currentTimeMillis(),
                            )
                        )
                    }
                    snackbar.showSnackbar("已新建复习闪卡 ♪")
                }
            },
        )
    }

    if (showDeckList) {
        var deckQuery by remember { mutableStateOf("") }
        val filteredDeck = remember(allCards, deckQuery) {
            val q = deckQuery.trim()
            if (q.isEmpty()) allCards
            else allCards.filter {
                it.front.contains(q, ignoreCase = true) ||
                    it.back.contains(q, ignoreCase = true) ||
                    it.tag.contains(q, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showDeckList = false },
            title = { Text("全部复习闪卡（${allCards.size}）", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (allCards.isNotEmpty()) {
                        OutlinedTextField(
                            value = deckQuery,
                            onValueChange = { deckQuery = it },
                            placeholder = { Text("搜索知识点、答案或课程标签…", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (filteredDeck.isEmpty()) {
                        Text(
                            if (allCards.isEmpty()) "暂无闪卡" else "没找到匹配「$deckQuery」的闪卡哦",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(filteredDeck, key = { it.id }) { c ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = palette.cardBg,
                                    border = BorderStroke(1.dp, palette.cardBorder),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                            Text(c.front, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text("${c.tag} · 间隔 ${c.intervalDays} 天", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = {
                                            scope.launch { withContext(Dispatchers.IO) { dao.deleteById(c.id) } }
                                        }) {
                                            Text("删", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDeckList = false }) { Text("关闭") }
            },
        )
    }
}

@Composable
private fun SrsButton(
    title: String,
    sub: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = fg)
            Text(sub, fontSize = 9.5.sp, color = fg.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun AiFlashcardDialog(
    onDismiss: () -> Unit,
    onGenerate: suspend (notes: String, tag: String) -> Result<Int>,
    onDone: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("✨ AI 课堂笔记一键生卡 ♪", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "贴一段课本重点、公式总结或复习提纲，爱莉会帮你自动拆成 3–6 张抽背闪卡：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("科目 / 标签（如：微积分 / 嵌入式）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; err = null },
                    label = { Text("粘贴你的学习笔记或重点内容") },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("爱莉正在提炼考点并制作闪卡…♪", fontSize = 12.sp)
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && notes.trim().length >= 10,
                onClick = {
                    busy = true
                    err = null
                    scope.launch {
                        onGenerate(notes, tag).fold(
                            onSuccess = { count ->
                                busy = false
                                onDone(count)
                            },
                            onFailure = { e ->
                                busy = false
                                err = e.message ?: "生成失败，请检查 DeepSeek Key 与网络"
                            },
                        )
                    }
                },
            ) { Text("开始生卡 ♪") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun ManualFlashcardDialog(
    onDismiss: () -> Unit,
    onSave: (front: String, back: String, tag: String) -> Unit,
) {
    var front by remember { mutableStateOf("") }
    var back by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建复习闪卡 ♪", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("科目标签（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = front,
                    onValueChange = { front = it },
                    label = { Text("正面 · 题目 / 考点") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = back,
                    onValueChange = { back = it },
                    label = { Text("背面 · 答案 / 记忆要点") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = front.isNotBlank() && back.isNotBlank(),
                onClick = { onSave(front.trim(), back.trim(), tag.trim()) },
            ) { Text("保存 ♪") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
