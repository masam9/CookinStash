package com.sabri.recipes.data.backup

import com.sabri.recipes.data.PictureFormat
import com.sabri.recipes.data.PictureStore
import com.sabri.recipes.domain.UrlParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** What checking a backup file found. */
sealed interface BackupCheck {
    /** The file is fine: its content, with odd values fixed and the pictures put aside. */
    data class Ok(val content: BackupContent) : BackupCheck

    /** The file is refused. [reason] is for the log only: a few words, never anything from the file. */
    data class Refused(val problem: BackupProblem, val reason: String) : BackupCheck
}

/**
 * Checks a backup file. Every file is treated as hostile, also my own:
 * - The input is read exactly once, front to back. Adding later uses only what this returns.
 * - Zip entry names are never used as paths. Only `backup.json` (the first entry) and `pictures/` + 1
 *   to 5 digits are read; the rest is skipped but counts toward the limits. A name twice is damaged.
 *   Pictures are put aside under names made up here.
 * - Every limit in [BackupLimits] is measured on the bytes really unpacked, and reading stops the
 *   moment one is crossed.
 * - A picture must pass the first-bytes check, or it's left out (the recipe still comes). A picture
 *   the JSON names but the zip doesn't have means the file was cut off.
 * - Odd values are fixed (see [sanitize]); broken structure is refused.
 * - Nothing in here throws except cancellation: any other failure, even a stack overflow from very
 *   deeply nested JSON, becomes a [BackupCheck.Refused].
 */
object BackupReader {
    private const val YEAR_2000 = 946_684_800_000L
    private const val UNTITLED = "Untitled recipe"

    /**
     * Reads [input] once. Pictures go into [aside] (the caller's empty folder); with a null [aside] they
     * are only checked, which is how an export proves its own file would import. On a refusal or
     * cancellation, the pictures put aside so far are deleted again. [now] replaces odd dates.
     */
    suspend fun check(input: InputStream, aside: File?, now: Long, limits: BackupLimits = BackupLimits()): BackupCheck {
        val reading = Reading(aside, now, limits)
        return try {
            BackupCheck.Ok(reading.read(TailStream(input)))
        } catch (e: CancellationException) {
            reading.deletePutAside()
            throw e
        } catch (e: Throwable) {
            reading.deletePutAside()
            refusal(e, reading.sawBackupJson)
        }
    }

    private fun refusal(e: Throwable, sawBackupJson: Boolean): BackupCheck.Refused = when {
        e is Refusal -> BackupCheck.Refused(e.problem, e.message.orEmpty())
        e.isNoSpace() -> BackupCheck.Refused(BackupProblem.NO_SPACE, "no space")
        // Losing memory to a huge file is "too big", not a crash.
        e is OutOfMemoryError -> BackupCheck.Refused(BackupProblem.TOO_BIG, "out of memory")
        // Damaged zip structure, cut-off data, names Android refuses (`../`), broken or deeply nested
        // JSON, wrong types, missing fields.
        else -> BackupCheck.Refused(
            if (sawBackupJson || e !is EOFException) BackupProblem.DAMAGED else BackupProblem.NOT_A_BACKUP,
            e.javaClass.simpleName,
        )
    }

    private class Refusal(val problem: BackupProblem, reason: String) : Exception(reason)

    private class Reading(private val aside: File?, private val now: Long, private val limits: BackupLimits) {
        var sawBackupJson = false
        private val putAside = mutableListOf<File>()
        private val buffer = ByteArray(64 * 1024)
        private var entries = 0
        private var total = 0L

        suspend fun read(source: TailStream): BackupContent {
            val zip = ZipInputStream(source)
            val first = zip.nextEntry
            if (first == null || first.name != BackupFormat.JSON_ENTRY) throw Refusal(BackupProblem.NOT_A_BACKUP, "not ours")
            sawBackupJson = true
            entries = 1
            val names = HashSet<String>().apply { add(nameKey(first.name)) }
            val jsonBytes = ByteArrayOutputStream()
            readEntry(zip, limits.jsonBytes, "json", jsonBytes)
            val file = parse(jsonBytes.toString(Charsets.UTF_8.name()))
            val (categories, recipes) = sanitize(file) // every count and text limit, before any picture is read
            val wanted = file.recipes.mapNotNullTo(HashSet()) { it.picture }

            val seenPictures = HashSet<Int>()
            val pictures = HashMap<Int, File?>() // number → put-aside file; null when it isn't a picture or only checked
            val good = HashSet<Int>() // numbers whose picture passed the first-bytes check
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++entries > limits.entries) throw Refusal(BackupProblem.TOO_BIG, "entries")
                val name = entry.name
                if (!names.add(nameKey(name))) throw Refusal(BackupProblem.DAMAGED, "name twice")
                val number = BackupFormat.pictureNumber(name)
                when {
                    number == null -> readEntry(zip, Long.MAX_VALUE, "", null)
                    !seenPictures.add(number) -> throw Refusal(BackupProblem.DAMAGED, "picture twice")
                    number !in wanted -> readEntry(zip, limits.pictureBytes, "picture", null)
                    else -> {
                        val (isPicture, stored) = readPicture(zip)
                        if (isPicture) good += number
                        pictures[number] = stored
                    }
                }
            }
            if (!seenPictures.containsAll(wanted)) throw Refusal(BackupProblem.DAMAGED, "picture missing")
            readToTheEnd(source)
            return BackupContent(
                categories = categories,
                recipes = recipes.mapIndexed { i, r -> r.copy(picture = file.recipes[i].picture?.takeIf { it in good }?.let { pictures[it] }) },
                pictures = wanted.count { it in good },
            )
        }

        /**
         * What a name is remembered by to find one twice: the name itself, or a SHA-256 of a long one,
         * so 10,000 names of up to 64 KB each can't fill the memory.
         */
        private fun nameKey(name: String): String =
            if (name.length <= 200) "=$name" else "#" + MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

        /** Reads backup.json: format and version first, then the rest. */
        private fun parse(text: String): BackupJsonFile {
            val header = BackupFormat.readJson.decodeFromString(BackupJsonHeader.serializer(), text)
            val format = header.format as? JsonPrimitive
            if (format == null || !format.isString || format.content != BackupFormat.FORMAT) {
                throw Refusal(BackupProblem.NOT_A_BACKUP, "format")
            }
            val version = (header.version as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
                ?: throw Refusal(BackupProblem.DAMAGED, "version")
            if (version > BackupFormat.VERSION) throw Refusal(BackupProblem.TOO_NEW, "version $version")
            if (version < 1) throw Refusal(BackupProblem.DAMAGED, "version")
            return BackupFormat.readJson.decodeFromString(BackupJsonFile.serializer(), text)
        }

        /** Puts one picture aside (or only checks it). Returns whether it's a picture, and its file if kept. */
        private suspend fun readPicture(zip: ZipInputStream): Pair<Boolean, File?> {
            val head = ByteArrayOutputStream()
            val headSink = object : OutputStream() {
                override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
                override fun write(b: ByteArray, off: Int, len: Int) {
                    val take = minOf(len, PictureFormat.HEAD_BYTES - head.size())
                    if (take > 0) head.write(b, off, take)
                }
            }
            if (aside == null) {
                readEntry(zip, limits.pictureBytes, "picture", headSink)
                return PictureFormat.isPicture(head.toByteArray()) to null
            }
            val target = File(aside, "p${putAside.size}")
            putAside += target
            FileOutputStream(target).use { out ->
                val both = object : OutputStream() {
                    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
                    override fun write(b: ByteArray, off: Int, len: Int) {
                        headSink.write(b, off, len)
                        out.write(b, off, len)
                    }
                }
                readEntry(zip, limits.pictureBytes, "picture", both)
            }
            if (!PictureFormat.isPicture(head.toByteArray())) {
                target.delete()
                return false to null
            }
            return true to target
        }

        /**
         * Reads the current entry to its end into [sink] (or nowhere), counting every byte toward the
         * total. Stops as soon as the entry passes [max] or everything passes the total limit.
         */
        private suspend fun readEntry(zip: ZipInputStream, max: Long, what: String, sink: OutputStream?) {
            var size = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = zip.read(buffer)
                if (n < 0) break
                size += n
                total += n
                if (size > max) throw Refusal(BackupProblem.TOO_BIG, what)
                if (total > limits.totalBytes) throw Refusal(BackupProblem.TOO_BIG, "total")
                sink?.write(buffer, 0, n)
            }
        }

        /**
         * ZipInputStream stops at the zip's table of contents and never sees the end of the file. Read
         * the rest (it counts toward the total) and make sure the file ends with the zip's end record, so
         * a file cut off after its last entry is damaged too.
         */
        private suspend fun readToTheEnd(source: TailStream) {
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = source.read(buffer)
                if (n < 0) break
                total += n
                if (total > limits.totalBytes) throw Refusal(BackupProblem.TOO_BIG, "total")
            }
            if (!source.endsWithEndRecord()) throw Refusal(BackupProblem.DAMAGED, "cut off")
        }

        fun deletePutAside() {
            putAside.forEach { it.delete() }
        }

        // --- Fixing odd values, refusing what's too big ------------------------------------------

        /** The file's categories and recipes, checked against the limits and with odd values fixed. No pictures yet. */
        private fun sanitize(file: BackupJsonFile): Pair<List<ImportCategory>, List<ImportRecipe>> {
            if (file.recipes.size > limits.recipes) throw Refusal(BackupProblem.TOO_BIG, "recipes")
            if (file.categories.size > limits.categories) throw Refusal(BackupProblem.TOO_BIG, "categories")
            // Each picture belongs to one recipe. Shared, it would be copied once per recipe after the commit.
            val numbers = HashSet<Int>()
            file.recipes.forEach { r -> r.picture?.let { if (!numbers.add(it)) throw Refusal(BackupProblem.DAMAGED, "picture shared") } }

            val categories = LinkedHashMap<String, ImportCategory>() // by the name's key, first one wins
            fun addCategory(name: String, emoji: String) {
                val trimmed = text(name).trim()
                if (trimmed.isNotEmpty()) {
                    categories.getOrPut(key(trimmed)) { ImportCategory(trimmed, text(emoji).trim().takeIf { it.length <= BackupLimits.EMOJI }.orEmpty()) }
                }
            }
            file.categories.forEach { addCategory(it.name, it.emoji) }

            val recipes = file.recipes.map { r ->
                listOf(r.ingredients.size, r.steps.size, r.warnings.size, r.categories.size).forEach {
                    if (it > limits.listItems) throw Refusal(BackupProblem.TOO_BIG, "list")
                }
                val link = optional(r.sourceUrl)?.trim()?.takeIf { PictureStore.isWebLink(it) }
                val names = LinkedHashMap<String, String>()
                r.categories.forEach { name ->
                    val trimmed = text(name).trim()
                    if (trimmed.isNotEmpty()) names.getOrPut(key(trimmed)) { trimmed }
                }
                names.values.forEach { addCategory(it, "") } // a category the file doesn't list still comes along
                ImportRecipe(
                    title = text(r.title).takeIf { it.isNotBlank() } ?: UNTITLED,
                    servings = r.servings?.takeIf { it > 0 },
                    prepMinutes = r.prepMinutes?.takeIf { it >= 0 },
                    cookMinutes = r.cookMinutes?.takeIf { it >= 0 },
                    author = optional(r.author),
                    sourceUrl = link,
                    platform = UrlParser.platformOf(link),
                    notes = optional(r.notes, limits.longText),
                    warnings = r.warnings.map { text(it) },
                    steps = r.steps.map { text(it, limits.longText) },
                    createdAt = r.createdAt.takeIf { it in YEAR_2000..now } ?: now,
                    categories = names.values.toList(),
                    picture = null,
                    ingredients = r.ingredients.map { i ->
                        ImportIngredient(
                            section = optional(i.section),
                            quantity = i.quantity?.takeIf { it.isFinite() && it in 0.0..BackupLimits.MAX_AMOUNT },
                            unit = optional(i.unit),
                            name = text(i.name),
                            note = optional(i.note),
                        )
                    },
                )
            }
            if (categories.size > limits.categories) throw Refusal(BackupProblem.TOO_BIG, "categories")
            return categories.values.toList() to recipes
        }

        private fun text(value: String, max: Int = limits.text): String {
            if (value.length > max) throw Refusal(BackupProblem.TOO_BIG, "text")
            return value
        }

        /** Optional text: blank becomes null, anything else stays exactly as it was. */
        private fun optional(value: String?, max: Int = limits.text): String? =
            value?.let { text(it, max) }?.takeIf { it.isNotBlank() }

        /** The same key CategoryNames uses: case and spaces at the ends don't count. */
        private fun key(name: String) = name.trim().lowercase()
    }
}

/** Passes [input] through and keeps its last bytes, to check how the file ends. */
private class TailStream(input: InputStream) : FilterInputStream(input) {
    private val tail = ByteArray(END_RECORD + MAX_COMMENT)
    private var size = 0L // bytes read in all

    override fun read(): Int = super.read().also { if (it >= 0) keep(byteArrayOf(it.toByte()), 0, 1) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) keep(b, off, it) }

    override fun skip(n: Long): Long {
        // Skipped bytes must be seen too: read them instead.
        val buffer = ByteArray(minOf(n, 8192L).toInt().coerceAtLeast(1))
        return read(buffer, 0, buffer.size).toLong().coerceAtLeast(0)
    }

    private fun keep(b: ByteArray, off: Int, len: Int) {
        var from = off
        var left = len
        if (left > tail.size) { // only the last tail.size bytes can matter
            from += left - tail.size
            size += left - tail.size
            left = tail.size
        }
        while (left > 0) {
            val at = (size % tail.size).toInt()
            val n = minOf(left, tail.size - at)
            System.arraycopy(b, from, tail, at, n)
            from += n
            left -= n
            size += n
        }
    }

    /** True when the bytes read end with a zip end record (signature, 18 bytes, its comment). */
    fun endsWithEndRecord(): Boolean {
        val have = minOf(size, tail.size.toLong()).toInt()
        val last = ByteArray(have) { tail[((size - have + it) % tail.size).toInt()] }
        for (i in have - END_RECORD downTo 0) {
            if (last[i] == 0x50.toByte() && last[i + 1] == 0x4B.toByte() && last[i + 2] == 0x05.toByte() && last[i + 3] == 0x06.toByte()) {
                val comment = (last[i + 20].toInt() and 0xFF) or ((last[i + 21].toInt() and 0xFF) shl 8)
                if (i + END_RECORD + comment == have) return true
            }
        }
        return false
    }

    private companion object {
        const val END_RECORD = 22
        const val MAX_COMMENT = 0xFFFF
    }
}
