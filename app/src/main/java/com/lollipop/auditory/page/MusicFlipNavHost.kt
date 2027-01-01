package com.lollipop.auditory.page

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.lollipop.auditory.page.detail.AboutDetail
import com.lollipop.auditory.page.detail.CollectionDetail
import com.lollipop.auditory.page.detail.AlbumDetail
import com.lollipop.auditory.page.detail.ArtistsDetail
import com.lollipop.auditory.page.detail.PlaylistDetail
import com.lollipop.auditory.page.detail.PlaylistsDetail
import com.lollipop.auditory.page.detail.FavoritesDetail
import com.lollipop.auditory.page.detail.HistoryDetail
import com.lollipop.auditory.page.detail.HomeManageDetail
import com.lollipop.auditory.page.detail.SearchDetail
import com.lollipop.auditory.page.detail.SettingsDetail
import com.lollipop.auditory.page.detail.SimilarDetail
import com.lollipop.auditory.page.detail.CastDetail
import com.lollipop.auditory.page.detail.CoverArtGuideDetail
import com.lollipop.auditory.page.detail.OutputInfoDetail
import com.lollipop.auditory.page.PermissionPage
import com.lollipop.auditory.page.detail.SongsDetail
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.ui.PaperPage

@Composable
fun MusicFlipNavHost(
    navController: NavHostController,
    innerPadding: PaddingValues,
) {
    NavHost(
        navController = navController,
        startDestination = AppRoute.HOME,
        // 纸张从右侧滑入并压在原页之上；返回时上层纸张从右侧滑出，露出下方页面
        enterTransition = {
            slideInHorizontally(
                animationSpec = tween(durationMillis = 320),
                initialOffsetX = { fullWidth -> fullWidth },
            )
        },
        exitTransition = {
            ExitTransition.KeepUntilTransitionsFinished
        },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = {
            slideOutHorizontally(
                animationSpec = tween(durationMillis = 300),
                targetOffsetX = { fullWidth -> fullWidth },
            )
        },
    ) {
        composable(AppRoute.HOME) {
            PaperPage(liftOnEnter = false) {
                HomePage(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(AppRoute.SONGS) {
            PaperPage {
                SongsDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(
            route = AppRoute.ALBUM,
            arguments = listOf(navArgument(AppRoute.ARG_ALBUM_ID) { type = NavType.LongType }),
        ) { backStackEntry ->
            val albumId = backStackEntry.arguments?.getLong(AppRoute.ARG_ALBUM_ID) ?: 0L
            PaperPage {
                AlbumDetail(innerPadding = innerPadding, navController = navController, albumId = albumId)
            }
        }
        composable(
            route = AppRoute.ARTIST,
            arguments = listOf(navArgument(AppRoute.ARG_ARTIST_ID) { type = NavType.LongType }),
        ) { backStackEntry ->
            val artistId = backStackEntry.arguments?.getLong(AppRoute.ARG_ARTIST_ID) ?: 0L
            PaperPage {
                ArtistsDetail(innerPadding = innerPadding, navController = navController, artistId = artistId)
            }
        }
        composable(AppRoute.SETTINGS) {
            PaperPage {
                SettingsDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(AppRoute.ABOUT) {
            PaperPage {
                AboutDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(AppRoute.PLAYLISTS) {
            PaperPage {
                PlaylistsDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(AppRoute.FAVORITES) {
            PaperPage {
                FavoritesDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(AppRoute.HISTORY) {
            PaperPage {
                HistoryDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(AppRoute.HOME_MANAGE) {
            PaperPage {
                HomeManageDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(
            route = AppRoute.SIMILAR,
            arguments = listOf(
                navArgument(AppRoute.ARG_SEED_TYPE) { type = NavType.StringType },
                navArgument(AppRoute.ARG_SEED_ID) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { backStackEntry ->
            val args = backStackEntry.arguments
            PaperPage {
                SimilarDetail(
                    innerPadding = innerPadding,
                    navController = navController,
                    seedTypeRaw = args?.getString(AppRoute.ARG_SEED_TYPE).orEmpty(),
                    seedId = args?.getString(AppRoute.ARG_SEED_ID).orEmpty(),
                )
            }
        }
        composable(AppRoute.CAST) {
            PaperPage {
                CastDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(AppRoute.OUTPUT_INFO) {
            PaperPage {
                OutputInfoDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(AppRoute.COVER_GUIDE) {
            PaperPage {
                CoverArtGuideDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(AppRoute.PERMISSIONS) {
            PaperPage {
                PermissionPage(
                    innerPadding = innerPadding,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable(AppRoute.SEARCH) {
            PaperPage {
                SearchDetail(innerPadding = innerPadding, navController = navController)
            }
        }
        composable(
            route = AppRoute.COLLECTION,
            arguments = listOf(
                navArgument(AppRoute.ARG_SOURCE_ID) { type = NavType.StringType },
                navArgument(AppRoute.ARG_COLLECTION_TYPE) { type = NavType.StringType },
                navArgument(AppRoute.ARG_COLLECTION_ID) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { backStackEntry ->
            val args = backStackEntry.arguments
            PaperPage {
                CollectionDetail(
                    innerPadding = innerPadding,
                    navController = navController,
                    sourceId = args?.getString(AppRoute.ARG_SOURCE_ID).orEmpty(),
                    collectionType = args?.getString(AppRoute.ARG_COLLECTION_TYPE).orEmpty(),
                    collectionId = args?.getString(AppRoute.ARG_COLLECTION_ID).orEmpty(),
                )
            }
        }
        composable(
            route = AppRoute.PLAYLIST,
            arguments = listOf(navArgument(AppRoute.ARG_PLAYLIST_ID) { type = NavType.StringType }),
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString(AppRoute.ARG_PLAYLIST_ID).orEmpty()
            PaperPage {
                PlaylistDetail(
                    innerPadding = innerPadding,
                    navController = navController,
                    playlistId = playlistId,
                )
            }
        }
    }
}
