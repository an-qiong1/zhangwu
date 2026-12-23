package com.example.zhangwu.webdav

import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 新增（T14）：自动同步"数据没变就不传"的判据单测。
 * 口径是三件事：内容一样→指纹一样（跳过上传）；任一备份字段变了→指纹变（必须上传）；顺序变了→算变化。
 */
class SyncFingerprintTest {

    private val asset = Asset(
        id = 1, name = "键盘", purchasePrice = 399.0, purchaseDate = 1_700_000_000_000,
        expectedYears = 3, category = "数码", status = "服役中", remark = "青轴",
        imageUri = "/data/files/images/a.jpg", tags = listOf("办公")
    )
    private val wish = WishItem(
        id = 2, name = "云台", price = 2999.0, targetDate = "2027-06-01",
        icon = "📷", remark = "等降价", imageUri = "/data/files/images/b.jpg"
    )
    private val categories = listOf("全部", "数码")

    @Test
    fun `同样的数据指纹稳定 多次调用结果一致`() {
        val a = SyncFingerprint.of(listOf(asset), listOf(wish), categories)
        val b = SyncFingerprint.of(listOf(asset), listOf(wish), categories)
        assertEquals(a, b)
    }

    @Test
    fun `任何会影响备份内容的字段变化都会改变指纹`() {
        val base = SyncFingerprint.of(listOf(asset), listOf(wish), categories)

        assertNotEquals(base, SyncFingerprint.of(listOf(asset.copy(name = "键盘2")), listOf(wish), categories))
        assertNotEquals(base, SyncFingerprint.of(listOf(asset.copy(purchasePrice = 400.0)), listOf(wish), categories))
        assertNotEquals(base, SyncFingerprint.of(listOf(asset.copy(tags = listOf("办公", "游戏"))), listOf(wish), categories))
        assertNotEquals(base, SyncFingerprint.of(listOf(asset.copy(includeInSummary = false)), listOf(wish), categories))
        assertNotEquals(base, SyncFingerprint.of(listOf(asset), listOf(wish.copy(price = 2888.0)), categories))
        assertNotEquals(base, SyncFingerprint.of(listOf(asset), listOf(wish.copy(isPurchased = true)), categories))
        assertNotEquals(base, SyncFingerprint.of(listOf(asset), listOf(wish), categories + "工具"))
    }

    @Test
    fun `顺序变化也算变化 增删条目更不用说`() {
        val other = asset.copy(id = 9, name = "第二个")
        val ordered = SyncFingerprint.of(listOf(asset, other), emptyList(), categories)
        val reversed = SyncFingerprint.of(listOf(other, asset), emptyList(), categories)
        assertNotEquals(ordered, reversed)

        assertEquals(
            SyncFingerprint.of(emptyList(), emptyList(), emptyList()),
            SyncFingerprint.of(emptyList(), emptyList(), emptyList())
        )
        assertNotEquals(
            SyncFingerprint.of(emptyList(), emptyList(), emptyList()),
            SyncFingerprint.of(listOf(asset), emptyList(), emptyList())
        )
    }
}
