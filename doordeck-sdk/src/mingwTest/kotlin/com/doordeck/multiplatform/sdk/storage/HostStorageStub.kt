package com.doordeck.multiplatform.sdk.storage

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.set
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString

/**
 * A stand-in for the secure storage a host process registers through `sdk_set_secure_storage`: three C callbacks
 * working on [hostStorageEntries]. Tests clear the map themselves, since the callbacks are process-wide.
 */
internal val hostStorageEntries = mutableMapOf<String, String>()

internal val hostSetEntry: setEntryCallback = staticCFunction { key: CPointer<ByteVar>, value: CPointer<ByteVar>? ->
    val name = key.toKString()
    if (value == null) hostStorageEntries.remove(name) else hostStorageEntries[name] = value.toKString()
}

// Writes into the caller's buffer and reports the length, so nothing is allocated that the SDK would have to free.
internal val hostGetEntry: getEntryCallback = staticCFunction { key: CPointer<ByteVar>, buffer: CPointer<ByteVar>?, capacity: Int ->
    val entry = hostStorageEntries[key.toKString()]
    if (entry == null) {
        -1
    } else {
        val bytes = entry.encodeToByteArray()
        if (buffer != null && capacity > bytes.size) {
            bytes.forEachIndexed { index, byte -> buffer[index] = byte }
            buffer[bytes.size] = 0
        }
        bytes.size
    }
}

internal val hostClearEntries: clearEntriesCallback = staticCFunction { ->
    hostStorageEntries.clear()
}
