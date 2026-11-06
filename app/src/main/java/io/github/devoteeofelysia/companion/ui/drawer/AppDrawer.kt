package io.github.devoteeofelysia.companion.ui.drawer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.devoteeofelysia.companion.R

object Screens {
    const val CHAT = "chat"
    const val MEMORY = "memory"
    const val DIARY = "diary"
    const val REMINDER = "reminder"
    const val COST = "cost"
    const val API_KEY = "api"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
}

@Composable
fun AppDrawerContent(
    current: String,
    onSelect: (String) -> Unit,
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    ModalDrawerSheet(
        modifier = Modifier.width(screenWidth * 0.62f),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
    ) {
        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.avatar),
                contentDescription = null,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "爱莉希雅 · 陪伴",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "同人二创 · 非官方",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        HorizontalDivider(Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(10.dp))

        DrawerEntry("聊天", current == Screens.CHAT) { onSelect(Screens.CHAT) }
        DrawerEntry("记忆", current == Screens.MEMORY) { onSelect(Screens.MEMORY) }
        DrawerEntry("日记", current == Screens.DIARY) { onSelect(Screens.DIARY) }
        DrawerEntry("提醒", current == Screens.REMINDER) { onSelect(Screens.REMINDER) }
        DrawerEntry("开销", current == Screens.COST) { onSelect(Screens.COST) }
        DrawerEntry("API 设置", current == Screens.API_KEY) { onSelect(Screens.API_KEY) }
        DrawerEntry("设置", current == Screens.SETTINGS) { onSelect(Screens.SETTINGS) }

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(6.dp))

        DrawerEntry("关于", current == Screens.ABOUT) { onSelect(Screens.ABOUT) }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "v1.0.0 · MIT",
            modifier = Modifier.padding(horizontal = 28.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun DrawerEntry(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NavigationDrawerItem(
        label = { Text(label) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
            unselectedContainerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}
