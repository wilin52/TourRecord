package com.wilin.tourrecord.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wilin.tourrecord.ui.home.HomeScreen
import com.wilin.tourrecord.ui.journals.JournalEditorScreen
import com.wilin.tourrecord.ui.journals.JournalListScreen
import com.wilin.tourrecord.ui.journals.JournalPreviewScreen
import com.wilin.tourrecord.ui.period.PeriodPhotosScreen

private const val ROUTE_OVERLAY = "overlay_blank"
private const val ROUTE_PERIOD = "period"
private const val ROUTE_JOURNALS = "journals"
private const val ROUTE_JOURNAL_EDIT = "journal/edit/{journalId}"
private const val ROUTE_JOURNAL_PREVIEW = "journal/preview/{journalId}"

@Composable
fun TourRecordNavHost(viewModel: MainViewModel) {
    val navController = rememberNavController()

    // 首页始终保持在组合中；其它页面作为覆盖层压在上面。
    // 这样从时间段、游记列表、编辑页返回时，高德 MapView 不会被销毁重建。
    Box(Modifier.fillMaxSize()) {
        HomeScreen(
            viewModel = viewModel,
            onOpenJournals = { navController.navigate(ROUTE_JOURNALS) },
            onOpenPeriod = { navController.navigate(ROUTE_PERIOD) },
        )

        NavHost(
            navController = navController,
            startDestination = ROUTE_OVERLAY,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(ROUTE_OVERLAY) {
                // 透明占位；所有二级页面都从这里导航出去。
            }

            composable(ROUTE_PERIOD) {
                PeriodPhotosScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenJournal = { journalId ->
                        if (journalId == null) {
                            navController.navigate("journal/edit/new")
                        } else {
                            navController.navigate("journal/edit/$journalId")
                        }
                    },
                )
            }

            composable(ROUTE_JOURNALS) {
                JournalListScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenJournal = { journalId ->
                        navController.navigate("journal/preview/$journalId")
                    },
                    onCreateJournal = {
                        viewModel.clearJournalDraft()
                        navController.navigate("journal/edit/new")
                    },
                )
            }

            composable(
                route = ROUTE_JOURNAL_EDIT,
                arguments = listOf(navArgument("journalId") { type = NavType.StringType }),
            ) { entry ->
                val rawId = entry.arguments?.getString("journalId")
                JournalEditorScreen(
                    viewModel = viewModel,
                    journalId = rawId?.takeUnless { it == "new" },
                    onBack = { navController.popBackStack() },
                    onSaved = { savedId ->
                        val previousRoute = navController.previousBackStackEntry?.destination?.route
                        if (previousRoute?.startsWith("journal/preview/") == true) {
                            navController.popBackStack()
                        } else {
                            val editorDestinationId = navController.currentBackStackEntry?.destination?.id
                            navController.navigate("journal/preview/$savedId") {
                                if (editorDestinationId != null) {
                                    popUpTo(editorDestinationId) { inclusive = true }
                                }
                            }
                        }
                    },
                )
            }

            composable(
                route = ROUTE_JOURNAL_PREVIEW,
                arguments = listOf(navArgument("journalId") { type = NavType.StringType }),
            ) { entry ->
                val journalId = entry.arguments?.getString("journalId")
                if (journalId != null) {
                    JournalPreviewScreen(
                        viewModel = viewModel,
                        journalId = journalId,
                        onBack = { navController.popBackStack() },
                        onEdit = { id -> navController.navigate("journal/edit/$id") },
                    )
                }
            }
        }
    }
}
