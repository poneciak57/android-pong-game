package com.example.pong.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.pong.R

class AudioController(context: Context) {

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val soundHit = soundPool.load(context, R.raw.hit, 1)
    private val soundWall = soundPool.load(context, R.raw.wall, 1)
    private val soundPoint = soundPool.load(context, R.raw.point, 1)
    private val soundWin = soundPool.load(context, R.raw.win, 1)
    private val soundLose = soundPool.load(context, R.raw.lose, 1)

    fun playHit() = soundPool.play(soundHit, 1f, 1f, 1, 0, 1f)
    fun playWall() = soundPool.play(soundWall, 0.7f, 0.7f, 1, 0, 1f)
    fun playPoint() = soundPool.play(soundPoint, 1f, 1f, 2, 0, 1f)
    fun playWin() = soundPool.play(soundWin, 1f, 1f, 2, 0, 1f)
    fun playLose() = soundPool.play(soundLose, 1f, 1f, 2, 0, 1f)

    fun release() = soundPool.release()
}
