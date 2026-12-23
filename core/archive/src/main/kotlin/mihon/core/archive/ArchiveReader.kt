package mihon.core.archive

import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {
    private val size = pfd.statSize
    private val address = Os.mmap(0, size, OsConstants.PROT_READ, OsConstants.MAP_PRIVATE, pfd.fileDescriptor, 0)

    private val lock = Any()
    private var activeStreams = 0
    private var closeRequested = false
    private var unmapped = false

    private fun newStream(): ArchiveInputStream = synchronized(lock) {
        check(!closeRequested) { "Archive reader is already closed" }
        activeStreams++
        val released = AtomicBoolean(false)
        try {
            ArchiveInputStream(address, size) {
                if (released.compareAndSet(false, true)) releaseStream()
            }
        } catch (error: Throwable) {
            if (released.compareAndSet(false, true)) {
                activeStreams--
                unmapIfUnused()
            }
            throw error
        }
    }

    private fun releaseStream() {
        synchronized(lock) {
            activeStreams--
            unmapIfUnused()
        }
    }

    private fun unmapIfUnused() {
        if (closeRequested && activeStreams == 0 && !unmapped) {
            unmapped = true
            Os.munmap(address, size)
        }
    }

    fun <T> useEntries(block: (Sequence<ArchiveEntry>) -> T): T = newStream().use {
        block(generateSequence { it.getNextEntry() })
    }

    fun getInputStream(entryName: String): InputStream? {
        val archive = newStream()
        try {
            while (true) {
                val entry = archive.getNextEntry() ?: break
                if (entry.name == entryName) {
                    return archive
                }
            }
        } catch (error: Throwable) {
            archive.close()
            throw error
        }
        archive.close()
        return null
    }

    override fun close() {
        synchronized(lock) {
            closeRequested = true
            unmapIfUnused()
        }
    }
}
