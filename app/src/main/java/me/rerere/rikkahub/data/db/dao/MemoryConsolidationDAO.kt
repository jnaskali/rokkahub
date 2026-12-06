package me.rerere.rikkahub.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import me.rerere.rikkahub.data.db.entity.MemoryConsolidationEntity

@Dao
interface MemoryConsolidationDAO {
    @Query("SELECT consolidated_at FROM memory_consolidation WHERE conversation_id = :conversationId")
    suspend fun getConsolidatedAt(conversationId: String): Long?

    @Upsert
    suspend fun upsert(entity: MemoryConsolidationEntity)

    /**
     * 把这些助手的对话的整理进度退回开头（没有记录的也补上一条）：之后的整理从每个对话的第一轮重新读起，
     * 包括通常因为太久没更新而跳过的对话
     */
    @Query(
        "INSERT OR REPLACE INTO memory_consolidation (conversation_id, consolidated_at) " +
            "SELECT id, 0 FROM conversationentity WHERE assistant_id IN (:assistantIds)"
    )
    suspend fun rewindOfAssistants(assistantIds: List<String>)

    /** 上次整理之后又有更新的对话，最近更新的在前；是否真有新的轮次要读出消息才知道 */
    @Query(
        "SELECT c.id FROM conversationentity AS c " +
            "LEFT JOIN memory_consolidation AS m ON m.conversation_id = c.id " +
            "WHERE c.assistant_id IN (:assistantIds) " +
            // 进度退回到开头的对话（记忆库清空过）不受时间窗口限制，否则旧对话永远轮不到重新整理
            "AND (c.update_at >= :since OR m.consolidated_at = 0) " +
            "AND c.update_at > COALESCE(m.consolidated_at, 0) " +
            "ORDER BY c.update_at DESC LIMIT :limit"
    )
    suspend fun getUpdatedConversationIds(assistantIds: List<String>, since: Long, limit: Int): List<String>

    /** [assistantIds] 里有哪些助手存在上次整理之后又有更新的对话 */
    @Query(
        "SELECT DISTINCT c.assistant_id FROM conversationentity AS c " +
            "LEFT JOIN memory_consolidation AS m ON m.conversation_id = c.id " +
            "WHERE c.assistant_id IN (:assistantIds) " +
            "AND (c.update_at >= :since OR m.consolidated_at = 0) " +
            "AND c.update_at > COALESCE(m.consolidated_at, 0)"
    )
    suspend fun getAssistantIdsWithUpdatedConversations(assistantIds: List<String>, since: Long): List<String>
}
