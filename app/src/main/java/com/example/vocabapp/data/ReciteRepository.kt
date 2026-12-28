package com.example.vocabapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * 背诵完成进度持久化：记录每个词在「记住 3 次」巩固阶段已连续记住的次数（1~3）。
 * 与自测熟练度分离保存，按 progressKeyForDeck 隔离小组与自由词库池。
 */
class ReciteRepository(private val context: Context) {
    private val storeFile: File get() = File(context.filesDir, "recite_progress.json")
    private val mutex = Mutex()

    suspend fun load(): Map<String, Int> = withContext(Dispatchers.IO) {
        mutex.withLock { read() }
    }

    /** 更新某词的连续记住次数；0 表示忘记并清除记录，达到 3 次视为背诵完成 */
    suspend fun setCount(key: String, count: Int): Map<String, Int> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = read().toMutableMap()
            val clamped = count.coerceIn(0, ProficiencyCalculator.RECITE_REQUIRED_REMEMBERS)
            if (clamped <= 0) current.remove(key) else current[key] = clamped
            save(current)
            current
        }
    }

    /** 重置指定词库的背诵记录（仅清除该词库包含的词） */
    suspend fun resetKeys(keys: Collection<String>): Map<String, Int> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = read().toMutableMap()
            keys.forEach { current.remove(it) }
            save(current)
            current
        }
    }

    private fun read(): Map<String, Int> {
        if (!storeFile.exists()) return emptyMap()
        return try {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val result = mutableMapOf<String, Int>()
            val iterator = root.keys()
            while (iterator.hasNext()) {
                val key = iterator.next()
                val value = root.optInt(key, 0)
                if (key.isNotBlank() && value > 0) {
                    result[key] = value.coerceIn(1, ProficiencyCalculator.RECITE_REQUIRED_REMEMBERS)
                }
            }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun save(counts: Map<String, Int>) {
        val root = JSONObject()
        counts.forEach { (key, value) -> root.put(key, value) }
        val tmp = File(storeFile.parentFile, "recite_progress.json.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        tmp.renameTo(storeFile)
    }
}
