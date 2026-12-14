package com.messenger.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class CaduceiTab(val label: String, val icon: ImageVector) {
    Chats("Главная", Icons.Filled.Home),
    Calls("Звонки", Icons.Filled.Call),
    Contacts("Контакты", Icons.Filled.Person),
    Settings("Настройки", Icons.Filled.Settings)
}

@Composable
fun CaduceiBottomNav(current: CaduceiTab, onSelect: (CaduceiTab) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 9.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CaduceiTab.values().forEach { tab ->
            val selected = tab == current
            Column(
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onSelect(tab) }.padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(tab.icon, contentDescription = tab.label, tint = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF9A95A0), modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.height(2.dp))
                Text(tab.label, fontSize = 9.sp, color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF9A95A0), fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}
