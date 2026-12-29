package com.personal.passwordsaver.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String? = null, val icon: ImageVector? = null) {
    object Vault : Screen("vault", "Vault", Icons.Default.Lock)
    object Settings : Screen("settings", "Settings", Icons.Default.Settings)
    
    object EntryDetail : Screen("entry_detail/{entryId}") {
        fun createRoute(entryId: String) = "entry_detail/$entryId"
    }
    
    object AddEditEntry : Screen("add_edit_entry?entryId={entryId}") {
        fun createRoute(entryId: String? = null) = if (entryId != null) "add_edit_entry?entryId=$entryId" else "add_edit_entry"
    }
    
    object Lock : Screen("lock", "Lock")

    companion object {
        val bottomNavItems = listOf(Vault, Settings)
    }
}
