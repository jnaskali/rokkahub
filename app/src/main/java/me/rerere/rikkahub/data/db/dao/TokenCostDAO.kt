package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * 给花费统计用的用量查询，读的是同一张 usage_record 表。
 * 单独放一个 DAO，不改上游的 UsageRecordDAO。
 */
@Dao
interface TokenCostDAO {
    /** 每天本地日期各模型的用量（只要这个助手的请求），按 model_id 归并，缺 model_id 的旧记录按 model_name */
    @Query(
        "SELECT strftime('%Y-%m-%d', created_at / 1000, 'unixepoch', 'localtime') AS day, " +
            "model_id AS modelId, MAX(model_name) AS modelName, " +
            "SUM(prompt_tokens) AS promptTokens, SUM(completion_tokens) AS completionTokens, " +
            "SUM(cached_tokens) AS cachedTokens " +
            "FROM usage_record WHERE assistant_id = :assistantId " +
            "GROUP BY day, COALESCE(model_id, model_name)"
    )
    fun getDailyUsageByModel(assistantId: String): Flow<List<DayModelUsage>>
}

data class DayModelUsage(
    val day: String,
    val modelId: String?,
    val modelName: String?,
    val promptTokens: Long,
    val completionTokens: Long,
    val cachedTokens: Long,
)
