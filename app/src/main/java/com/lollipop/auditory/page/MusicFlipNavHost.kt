package com.lollipop.auditory.page

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.lollipop.auditory.page.detail.AboutDetail
import com.lollipop.auditory.page.detail.AlbumDetail
import com.lollipop.auditory.page.detail.ArtistsDetail
import com.lollipop.auditory.page.detail.SettingsDetail
import com.lollipop.auditory.page.detail.SongsDetail
import com.lollipop.auditory.router.AppRoute

@Composable
fun MusicFlipNavHost(
    navController: NavHostController,
    innerPadding: PaddingValues,
) {
    NavHost(
        navController = navController,
        startDestination = AppRoute.HOME,
    ) {
        composable(AppRoute.HOME) {
            HomePage(innerPadding = innerPadding, navController = navController)
        }
        composable(AppRoute.SONGS) {
            SongsDetail(innerPadding = innerPadding, navController = navController)
        }
        composable(
            route = AppRoute.ALBUM,
            arguments = listOf(navArgument(AppRoute.ARG_ALBUM_ID) { type = NavType.LongType }),
        ) { backStackEntry ->
            val albumId = backStackEntry.arguments?.getLong(AppRoute.ARG_ALBUM_ID) ?: 0L
            AlbumDetail(innerPadding = innerPadding, navController = navController, albumId = albumId)
        }
        composable(
            route = AppRoute.ARTIST,
            arguments = listOf(navArgument(AppRoute.ARG_ARTIST_ID) { type = NavType.LongType }),
        ) { backStackEntry ->
            val artistId = backStackEntry.arguments?.getLong(AppRoute.ARG_ARTIST_ID) ?: 0L
            ArtistsDetail(innerPadding = innerPadding, navController = navController, artistId = artistId)
        }
        composable(AppRoute.SETTINGS) {
            SettingsDetail(innerPadding = innerPadding, navController = navController)
        }
        composable(AppRoute.ABOUT) {
            AboutDetail(innerPadding = innerPadding, navController = navController)
        }
    }
}
