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

    /** 每天本地日期各模型的用量（所有带 assistant_id 的请求，给 IM 模式首页会话列表用） */
    @Query(
        "SELECT strftime('%Y-%m-%d', created_at / 1000, 'unixepoch', 'localtime') AS day, " +
            "model_id AS modelId, MAX(model_name) AS modelName, " +
            "SUM(prompt_tokens) AS promptTokens, SUM(completion_tokens) AS completionTokens, " +
            "SUM(cached_tokens) AS cachedTokens " +
            "FROM usage_record WHERE assistant_id IS NOT NULL " +
            "GROUP BY day, COALESCE(model_id, model_name)"
    )
    fun getAllAssistantDailyUsageByModel(): Flow<List<DayModelUsage>>

    /** 统计页用：从 [since] 起按时间桶（日或月）、提供商、模型、来源归并全部记录 */
    @Query(
        "SELECT strftime(:format, created_at / 1000, 'unixepoch', 'localtime') AS bucket, " +
            "provider_id AS providerId, model_id AS modelId, MAX(model_name) AS modelName, source, " +
            "SUM(prompt_tokens) AS promptTokens, SUM(completion_tokens) AS completionTokens, " +
            "SUM(cached_tokens) AS cachedTokens " +
            "FROM usage_record WHERE created_at >= :since " +
            "GROUP BY bucket, provider_id, COALESCE(model_id, model_name), source"
    )
    suspend fun getStatsUsage(format: String, since: Long): List<StatsUsageRow>
}

data class DayModelUsage(
    val day: String,
    val modelId: String?,
    val modelName: String?,
    val promptTokens: Long,
    val completionTokens: Long,
    val cachedTokens: Long,
)

data class StatsUsageRow(
    val bucket: String?,
    val providerId: String?,
    val modelId: String?,
    val modelName: String?,
    val source: String,
    val promptTokens: Long,
    val completionTokens: Long,
    val cachedTokens: Long,
)
