package com.lollipop.auditory.data

import com.lollipop.common.tools.BasicMetadataLoader

object AudioMetadataLoader : BasicMetadataLoader<AudioInfo, AudioMetadataInfo>() {

    override fun loadMetadata(input: AudioInfo): AudioMetadataInfo {
        TODO("Not yet implemented")
    }

    override fun inputKey(input: AudioInfo): String {
        return input.displayName
    }

    /**
     * @Composablefun
     * ComposeItem(itemId: String) {
     *     // collectAsStateWithLifecycle 会在 Item 离开屏幕或 Activity 不可见时自动断开订阅
     *     // 当所有 Item 都断开时，单例那边的 activeFlows 就会把任务彻底取消并移除
     *     val resourceState by ElegantResourceLoader.getResourceFlow(itemId)
     *         .collectAsStateWithLifecycle(initialValue = null)
     *
     *     ResourceItemUI(resourceState)
     * }
     */

    /**
     * class MyViewHolder(itemView: View, private val lifecycleOwner: LifecycleOwner) :
     *     RecyclerView.ViewHolder(itemView) {
     *
     *     private var collectJob: Job? = null
     *
     *     fun bind(itemId: String) {
     *         // 1. 核心：在复用时，立刻取消上一个 Item 的订阅（对应方案B的精准移除）
     *         collectJob?.cancel()
     *
     *         // 2. 开启新订阅。使用 lifecycleOwner.lifecycleScope 确保整个页面销毁时一起销毁
     *         collectJob = lifecycleOwner.lifecycleScope.launch {
     *             // 当 Activity/Fragment 处于 STOPPED 状态时，也会自动暂停收集，极其安全
     *             lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
     *                 ElegantResourceLoader.getResourceFlow(itemId).collect { resource ->
     *                     renderUI(resource)
     *                 }
     *             }
     *         }
     *     }
     *
     *     // 在 Adapter 的 onViewRecycled 中调用此方法，划出屏幕立刻断开，不浪费 5 秒
     *     fun unbind() {
     *         collectJob?.cancel()
     *     }
     * }
     */


}