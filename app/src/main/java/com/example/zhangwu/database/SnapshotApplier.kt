package com.example.zhangwu.database

import androidx.room.withTransaction
import com.example.zhangwu.SnapshotMergePlan
import com.example.zhangwu.model.toAssetEntity
import com.example.zhangwu.model.toConsumableEntity
import com.example.zhangwu.model.toLoanEntity
import com.example.zhangwu.model.toSubscriptionEntity

/**
 * 新增（P6）：把 Agent 快照的合并计划写进数据库，整份计划在单个事务里执行，中途失败整体回滚。
 * 只做插入和按 id 更新，绝不删任何已有记录、不碰图片。
 */
class SnapshotApplier(private val db: AppDatabase) {

    suspend fun apply(plan: SnapshotMergePlan) {
        db.withTransaction {
            val assetDao = db.assetDao()
            plan.assets.inserts.forEach { assetDao.insertAsset(it.toAssetEntity()) }
            plan.assets.updates.forEach { assetDao.updateAsset(it.toAssetEntity()) }

            val wishDao = db.wishDao()
            plan.wishes.inserts.forEach { wishDao.insertWish(it.toWishEntity()) }
            plan.wishes.updates.forEach { wishDao.updateWish(it.toWishEntity()) }

            // 分类只补缺，不改已有分类的名称和顺序
            val categoryDao = db.categoryDao()
            val existingCats = categoryDao.getAllCategoryNames().toSet()
            plan.categories.forEachIndexed { index, name ->
                if (name !in existingCats && name.isNotBlank()) {
                    categoryDao.insertCategory(CategoryEntity(name = name, sortOrder = index))
                }
            }

            val subDao = db.subscriptionDao()
            plan.subscriptions.inserts.forEach { subDao.insert(it.toSubscriptionEntity()) }
            plan.subscriptions.updates.forEach { subDao.update(it.toSubscriptionEntity()) }

            val conDao = db.consumableDao()
            plan.consumables.inserts.forEach { conDao.insert(it.toConsumableEntity()) }
            plan.consumables.updates.forEach { conDao.update(it.toConsumableEntity()) }

            val loanDao = db.loanDao()
            plan.loans.inserts.forEach { loanDao.insert(it.toLoanEntity()) }
            plan.loans.updates.forEach { loanDao.update(it.toLoanEntity()) }
        }
    }
}