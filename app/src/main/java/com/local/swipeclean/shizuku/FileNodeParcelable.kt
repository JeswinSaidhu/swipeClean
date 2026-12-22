package com.local.swipeclean.shizuku

import android.os.Parcel
import android.os.Parcelable
import com.local.swipeclean.domain.model.FileEntry

data class FileNodeParcelable(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isDirectory: Boolean
) : Parcelable {

    constructor(parcel: Parcel) : this(
        name = parcel.readString().orEmpty(),
        path = parcel.readString().orEmpty(),
        sizeBytes = parcel.readLong(),
        lastModified = parcel.readLong(),
        isDirectory = parcel.readInt() != 0
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(name)
        parcel.writeString(path)
        parcel.writeLong(sizeBytes)
        parcel.writeLong(lastModified)
        parcel.writeInt(if (isDirectory) 1 else 0)
    }

    override fun describeContents(): Int = 0

    fun toFileEntry(): FileEntry = FileEntry(
        name = name,
        path = path,
        sizeBytes = sizeBytes,
        lastModified = lastModified,
        isDirectory = isDirectory
    )

    companion object CREATOR : Parcelable.Creator<FileNodeParcelable> {
        override fun createFromParcel(parcel: Parcel): FileNodeParcelable =
            FileNodeParcelable(parcel)

        override fun newArray(size: Int): Array<FileNodeParcelable?> =
            arrayOfNulls(size)
    }
}
