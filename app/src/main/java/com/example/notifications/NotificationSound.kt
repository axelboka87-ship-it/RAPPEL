package com.example.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.annotation.RawRes
import com.example.R

enum class NotificationSound(
    val id: String,
    val label: String,
    val durationLabel: String,
    val channelId: String,
    @RawRes val rawResId: Int
) {
    CHIME_CLAIRE(
        id = "CHIME_CLAIRE",
        label = "Carillon clair",
        durationLabel = "3 s",
        channelId = "rappel_mp3_chime_claire_v2",
        rawResId = R.raw.notif_chime_claire
    ),
    ECLAT_051(
        id = "ECLAT_051",
        label = "Éclat doux",
        durationLabel = "2 s",
        channelId = "rappel_mp3_eclat_051_v2",
        rawResId = R.raw.notif_eclat_051
    ),
    SONNERIE_DOUCE(
        id = "SONNERIE_DOUCE",
        label = "Sonnerie douce",
        durationLabel = "7 s",
        channelId = "rappel_mp3_sonnerie_douce_v2",
        rawResId = R.raw.notif_sonnerie_douce
    ),
    CARILLON_VIF(
        id = "CARILLON_VIF",
        label = "Carillon vif",
        durationLabel = "7 s",
        channelId = "rappel_mp3_carillon_vif_v2",
        rawResId = R.raw.notif_carillon_vif
    ),
    SONNERIE_055(
        id = "SONNERIE_055",
        label = "Tonalité 055",
        durationLabel = "8 s",
        channelId = "rappel_mp3_sonnerie_055_v2",
        rawResId = R.raw.notif_sonnerie_055
    ),
    BULLES(
        id = "BULLES",
        label = "Bulles légères",
        durationLabel = "13 s",
        channelId = "rappel_mp3_bulles_v2",
        rawResId = R.raw.notif_bulles
    ),
    MOBILE_PUR(
        id = "MOBILE_PUR",
        label = "Mobile épuré",
        durationLabel = "15 s",
        channelId = "rappel_mp3_mobile_pur_v2",
        rawResId = R.raw.notif_mobile_pur
    ),
    APPEL_MODERNE(
        id = "APPEL_MODERNE",
        label = "Sonnerie moderne",
        durationLabel = "28 s",
        channelId = "rappel_mp3_appel_moderne_v2",
        rawResId = R.raw.notif_appel_moderne
    ),
    HORIZON_30S(
        id = "HORIZON_30S",
        label = "Horizon 30s",
        durationLabel = "30 s",
        channelId = "rappel_mp3_horizon_30s_v2",
        rawResId = R.raw.notif_horizon_30s
    ),
    TEMPLE(
        id = "TEMPLE",
        label = "Résonance temple",
        durationLabel = "43 s",
        channelId = "rappel_mp3_temple_v2",
        rawResId = R.raw.notif_temple
    ),
    ATMOSPHERE(
        id = "ATMOSPHERE",
        label = "Atmosphère inspirante",
        durationLabel = "43 s",
        channelId = "rappel_mp3_atmosphere_v2",
        rawResId = R.raw.notif_atmosphere
    ),
    ZEN_DRONE(
        id = "ZEN_DRONE",
        label = "Onde apaisante",
        durationLabel = "45 s",
        channelId = "rappel_mp3_zen_drone_v2",
        rawResId = R.raw.notif_zen_drone
    ),
    MESSAGE_CLASSIC(
        id = "MESSAGE_CLASSIC",
        label = "Message classique",
        durationLabel = "51 s",
        channelId = "rappel_mp3_message_classic_v2",
        rawResId = R.raw.notif_message_classic
    ),
    PIANO_AMBIENT(
        id = "PIANO_AMBIENT",
        label = "Piano émotion",
        durationLabel = "57 s",
        channelId = "rappel_mp3_piano_ambient_v2",
        rawResId = R.raw.notif_piano_ambient
    ),
    FUTURISTE(
        id = "FUTURISTE",
        label = "Ventilation futuriste",
        durationLabel = "57 s",
        channelId = "rappel_mp3_futuriste_v2",
        rawResId = R.raw.notif_futuriste
    );

    fun resolveUri(context: Context): Uri {
        return Uri.parse("android.resource://${context.packageName}/$rawResId")
    }

    companion object {
        fun fromId(id: String): NotificationSound =
            entries.firstOrNull { it.id == id } ?: CHIME_CLAIRE
    }
}

class SoundPreviewPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private var currentSoundId: String? = null

    fun isPlaying(soundId: String): Boolean = mediaPlayer != null && currentSoundId == soundId

    fun play(
        context: Context,
        sound: NotificationSound,
        onFinished: () -> Unit = {}
    ) {
        if (isPlaying(sound.id)) {
            stop()
            onFinished()
            return
        }
        stop()
        currentSoundId = sound.id
        try {
            val uri = sound.resolveUri(context)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                setOnCompletionListener { mp ->
                    mp.release()
                    if (mediaPlayer === mp) {
                        mediaPlayer = null
                        currentSoundId = null
                    }
                    onFinished()
                }
                setOnErrorListener { mp, _, _ ->
                    mp.release()
                    if (mediaPlayer === mp) {
                        mediaPlayer = null
                        currentSoundId = null
                    }
                    onFinished()
                    true
                }
                setOnPreparedListener { mp -> mp.start() }
                prepareAsync()
            }
        } catch (_: Exception) {
            stop()
            onFinished()
        }
    }

    fun stop() {
        currentSoundId = null
        mediaPlayer?.let { mp ->
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
        }
        mediaPlayer = null
    }
}
