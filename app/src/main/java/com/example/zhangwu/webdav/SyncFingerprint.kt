package com.example.zhangwu.webdav

import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem

/**
 * 新增（T14）：同步内容指纹。
 *
 * 自动上传前用它比对"这次要传的数据和上次成功传的是否一样"，一样就跳过上传，
 * 避免切一次后台就白传一遍几十 MB 的备份 zip。
 *
 * 抽成纯 JVM 对象是为了能单测：它只做拼串 + 取 hash，不碰 Context/网络/数据库。
 * 口径：只拼**会影响备份内容**的字段；顺序敏感（数据库里的顺序变了就是变了）。
 */
object SyncFingerprint {

    fun of(assets: List<Asset>, wishes: List<WishItem>, categories: List<String>): String {
        val sb = StringBuilder()
        assets.forEach {
            sb.append(it.id).append('|').append(it.name).append('|').append(it.purchasePrice)
                .append('|').append(it.purchaseDate).append('|').append(it.expectedYears)
                .append('|').append(it.category).append('|').append(it.status)
                .append('|').append(it.sellDate).append('|').append(it.sellPrice)
                .append('|').append(it.remark).append('|').append(it.imageUri)
                .append('|').append(it.tags.joinToString(","))
                .append('|').append(it.includeInSummary)
                .append(';')
        }
        wishes.forEach {
            sb.append(it.id).append('|').append(it.name).append('|').append(it.price)
                .append('|').append(it.targetDate).append('|').append(it.isPurchased)
                .append('|').append(it.icon).append('|').append(it.remark)
                .append('|').append(it.imageUri)
                .append(';')
        }
        sb.append(categories.joinToString(","))
        // 长度一起带上：单纯 hashCode 碰撞概率低，加长度几乎为零
        return "${sb.length}#${sb.toString().hashCode()}"
    }
}
