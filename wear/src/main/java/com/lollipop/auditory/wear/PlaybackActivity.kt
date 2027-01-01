package com.lollipop.auditory.wear

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** 手表端播放控制页：显示手机端当前曲目与播放状态，并提供播放/暂停与切歌。 */
class PlaybackActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var stateView: TextView
    private var dataClient: DataClient? = null

    private val dataListener = object : DataClient.OnDataChangedListener {
        override fun onDataChanged(events: DataEventBuffer) {
            for (event in events) {
                if (event.type != DataEvent.TYPE_CHANGED) continue
                if (event.dataItem.uri.path != NowPlayingStore.DATA_PATH) continue
                render(NowPlayingStore.parse(DataMapItem.fromDataItem(event.dataItem).dataMap))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_playback)
        titleView = findViewById(R.id.wear_title)
        artistView = findViewById(R.id.wear_artist)
        stateView = findViewById(R.id.wear_state)
        findViewById<Button>(R.id.wear_prev).setOnClickListener { sendCommand(WearCommands.CMD_PREVIOUS) }
        findViewById<Button>(R.id.wear_toggle).setOnClickListener { sendCommand(WearCommands.CMD_TOGGLE) }
        findViewById<Button>(R.id.wear_next).setOnClickListener { sendCommand(WearCommands.CMD_NEXT) }
    }

    override fun onResume() {
        super.onResume()
        dataClient = Wearable.getDataClient(this).also { it.addListener(dataListener) }
        scope.launch {
            val snapshot = NowPlayingStore.current(this@PlaybackActivity)
            render(snapshot)
            if (!snapshot.hasContent) {
                Toast.makeText(this@PlaybackActivity, R.string.wear_connect_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onPause() {
        dataClient?.removeListener(dataListener)
        dataClient = null
        super.onPause()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun render(snapshot: NowPlayingStore.NowPlaying) {
        if (!snapshot.hasContent) {
            titleView.text = getString(R.string.wear_no_playing)
            artistView.text = ""
        } else {
            titleView.text = snapshot.title
            artistView.text = snapshot.artist
        }
        stateView.text = getString(
            if (snapshot.isPlaying) R.string.wear_state_playing else R.string.wear_state_paused,
        )
    }

    private fun sendCommand(command: String) {
        scope.launch {
            val delivered = WearCommands.send(applicationContext, command)
            if (!delivered) {
                Toast.makeText(this@PlaybackActivity, R.string.wear_connect_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

}
