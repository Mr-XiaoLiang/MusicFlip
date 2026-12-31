package com.lollipop.auditory.home

import android.content.Context
import com.lollipop.auditory.data.store.HomeSectionId

/** 首页分区组件注册表；首页只通过此表按接口挂载组件，不感知组件的数据来源。 */
class HomeSectionRegistry(context: Context) {

    private val appContext = context.applicationContext

    private val components: Map<HomeSectionId, HomeSectionComponent> = listOf(
        FavoritesHomeComponent(appContext),
        RecentHomeComponent(appContext),
        AlbumsHomeComponent(appContext),
        ArtistsHomeComponent(appContext),
        PlaylistsHomeComponent(appContext),
        FoldersHomeComponent(appContext),
        GenresHomeComponent(appContext),
        YearsHomeComponent(appContext),
        SmartHomeComponent(appContext),
        VideosHomeComponent(appContext),
        TodayDiscoveryHomeComponent(appContext),
        SongsHomeComponent(appContext),
    ).associateBy { it.id }

    fun get(id: HomeSectionId): HomeSectionComponent? = components[id]

    val all: Collection<HomeSectionComponent> get() = components.values

}
