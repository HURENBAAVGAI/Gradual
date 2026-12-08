package com.gradual.app.model

import android.os.Parcel
import android.os.Parcelable
import kotlinx.serialization.Serializable

@Serializable
data class WordPair(
    val id: Int,
    val english: String,
    val russian: String,
    val phonetic: String,
    val context: String = "general",
    val category: String = "system"
) : Parcelable {
    constructor(parcel: Parcel) : this(
        id = parcel.readInt(),
        english = parcel.readString()!!,
        russian = parcel.readString()!!,
        phonetic = parcel.readString()!!,
        context = parcel.readString()!!,
        category = parcel.readString()!!
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeInt(id)
        parcel.writeString(english)
        parcel.writeString(russian)
        parcel.writeString(phonetic)
        parcel.writeString(context)
        parcel.writeString(category)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<WordPair> = object : Parcelable.Creator<WordPair> {
            override fun createFromParcel(parcel: Parcel): WordPair = WordPair(parcel)
            override fun newArray(size: Int): Array<WordPair?> = arrayOfNulls(size)
        }
    }
}

@Serializable
data class DayProgress(
    val currentDay: Int = 1,
    val unlockedWordIds: List<Int> = emptyList(),
    val lastUnlockTimestamp: Long = System.currentTimeMillis(),
    val debugModeEnabled: Boolean = false
) {
    val totalWordsUnlocked: Int = unlockedWordIds.size
}

@Serializable
data class LearnedWordEntry(
    val wordPair: WordPair,
    val dayUnlocked: Int,
    val timestamp: Long = System.currentTimeMillis(),
    val timesSeen: Int = 0,
    val timesPronounced: Int = 0
)

enum class OverlayMatchContext(val value: String) {
    NAVIGATION("navigation"),
    SETTINGS("settings"),
    MEDIA("media"),
    GENERAL("general"),
    TOOLBAR("toolbar"),
    DIALOG("dialog"),
    NOTIFICATION("notification")
}

data class ScreenMatch(
    val wordPair: WordPair,
    val bounds: android.graphics.Rect,
    val confidence: Float = 1.0f
) {
    val centerX: Int = (bounds.left + bounds.right) / 2
    val centerY: Int = (bounds.top + bounds.bottom) / 2
}