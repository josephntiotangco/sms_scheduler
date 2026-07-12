package com.example.scheduledmessage.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Query("SELECT * FROM contact_groups ORDER BY groupName")
    fun observeGroups(): Flow<List<ContactGroupEntity>>

    @Query("SELECT * FROM group_members WHERE groupId = :groupId ORDER BY contactName")
    fun observeGroupMembers(groupId: Long): Flow<List<GroupMemberEntity>>

    @Insert
    suspend fun insertGroup(group: ContactGroupEntity): Long

    @Insert
    suspend fun insertGroupMembers(members: List<GroupMemberEntity>)

    @Query("DELETE FROM contact_groups WHERE id = :groupId")
    suspend fun deleteGroup(groupId: Long)

    @Query("DELETE FROM group_members WHERE groupId = :groupId")
    suspend fun clearGroupMembers(groupId: Long)

    @Transaction
    suspend fun replaceGroupMembers(groupId: Long, members: List<GroupMemberEntity>) {
        clearGroupMembers(groupId)
        insertGroupMembers(members)
    }

    @Insert
    suspend fun insertScheduledMessage(message: ScheduledMessageEntity): Long

    @Insert
    suspend fun insertScheduledRecipients(recipients: List<ScheduledRecipientEntity>)

    @Transaction
    @Query("SELECT * FROM scheduled_messages ORDER BY createdAt DESC")
    fun observeScheduledMessages(): Flow<List<ScheduledMessageWithRecipients>>

    @Transaction
    @Query("SELECT * FROM scheduled_messages WHERE id = :messageId")
    suspend fun getScheduledMessage(messageId: Long): ScheduledMessageWithRecipients?

    @Transaction
    // @Query("SELECT * FROM scheduled_messages WHERE status = :status AND nextRunAt > :now")
    // suspend fun getPendingScheduledMessages(status: MessageStatus, now: Long): List<ScheduledMessageWithRecipients>
    //JT-2026/07/12 - restore overdue pending messages
    @Query("SELECT * FROM scheduled_messages WHERE status = :status")
    suspend fun getPendingScheduledMessages(status: MessageStatus): List<ScheduledMessageWithRecipients>

    @Update
    suspend fun updateScheduledMessage(message: ScheduledMessageEntity)

    @Update
    suspend fun updateScheduledRecipient(recipient: ScheduledRecipientEntity)

    @Query("UPDATE scheduled_messages SET status = :status, failureReason = :reason WHERE id = :messageId")
    suspend fun updateScheduledStatus(messageId: Long, status: MessageStatus, reason: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessageLog(log: MessageLogEntity): Long

    @Query("SELECT * FROM message_logs ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int = 30): Flow<List<MessageLogEntity>>

    //JT-2026/07/12 - clear message logs
    @Query("DELETE FROM message_logs")
    suspend fun clearMessageLogs()
}
