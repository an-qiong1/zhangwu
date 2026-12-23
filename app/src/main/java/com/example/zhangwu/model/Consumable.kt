package com.example.zhangwu.model

import androidx.compose.runtime.Immutable
import com.example.zhangwu.database.ConsumableEntity

/** 新增：耗材类型 */
enum class ConsumableKind(val code: String, val displayName: String) {
    EXPIRY("EXPIRY", "保质期到期"),
    CYCLE("CYCLE", "周期更换");

    companion object {
        fun fromCode(code: String?): ConsumableKind =
            entries.firstOrNull { it.code == code } ?: EXPIRY

        fun fromDisplay(text: String?): ConsumableKind =
            entries.firstOrNull { it.displayName == text } ?: fromCode(text)
    }
}

/** 新增：耗材状态 */
enum class ConsumableStatus(val code: String, val displayName: String) {
    ACTIVE("ACTIVE", "使用中"),
    FINISHED("FINISHED", "已用完"),
    DISCARDED("DISCARDED", "已丢弃");

    companion object {
        fun fromCode(code: String?): ConsumableStatus =
            entries.firstOrNull { it.code == code } ?: ACTIVE

        fun fromDisplay(text: String?): ConsumableStatus =
            entries.firstOrNull { it.displayName == text } ?: fromCode(text)
    }
}

/** 新增：耗材 UI 模型 */
@Immutable
data class Consumable(
    val id: Long = 0,
    val name: String,
    val kind: ConsumableKind = ConsumableKind.EXPIRY,
    /** 仅 EXPIRY：到期日（当天零点毫秒时间戳） */
    val expireDate: Long? = null,
    /** 仅 CYCLE：每多少天换一次 */
    val cycleDays: Int? = null,
    /** 仅 CYCLE：上次更换/开封日期（当天零点毫秒时间戳） */
    val lastActionDate: Long? = null,
    val remindDaysBefore: Int = 3,
    val note: String = "",
    val status: ConsumableStatus = ConsumableStatus.ACTIVE,
    val createdAt: Long = System.currentTimeMillis()
) {
    /** 下次到期/下次该换的日期；信息不全时返回 null */
    val nextDueDate: Long?
        get() = when (kind) {
            ConsumableKind.EXPIRY -> expireDate
            ConsumableKind.CYCLE -> if (lastActionDate != null && (cycleDays ?: 0) > 0) {
                lastActionDate + (cycleDays ?: 0) * DAY_MILLIS
            } else null
        }

    companion object {
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
    }
}

fun ConsumableEntity.toConsumable(): Consumable = Consumable(
    id = id,
    name = name,
    kind = ConsumableKind.fromCode(kind),
    expireDate = expireDate,
    cycleDays = cycleDays,
    lastActionDate = lastActionDate,
    remindDaysBefore = remindDaysBefore,
    note = note,
    status = ConsumableStatus.fromCode(status),
    createdAt = createdAt
)

fun Consumable.toConsumableEntity(): ConsumableEntity = ConsumableEntity(
    id = id,
    name = name,
    kind = kind.code,
    expireDate = expireDate,
    cycleDays = cycleDays,
    lastActionDate = lastActionDate,
    remindDaysBefore = remindDaysBefore,
    note = note,
    status = status.code,
    createdAt = createdAt
)